package com.tourderun.feature.run.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tourderun.core.data.Clock
import com.tourderun.core.data.record.RunSaver
import com.tourderun.core.data.team.MyTeamSource
import com.tourderun.domain.model.LatLngValue
import com.tourderun.feature.run.session.RunPhase
import com.tourderun.feature.run.session.RunSessionManager
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * S09 러닝 (RUN-02·03·08, EXT-02).
 *
 * 측정 상태는 [RunSessionManager] 하나가 갖고, 이 ViewModel은 사용자 동작을 매니저에 넘기고 화면 상태로 바꾸기만 한다.
 * 위치 수신과 1초 tick은 RunTrackingService가 하므로, 화면을 떠나도 측정은 계속된다.
 */
@HiltViewModel
class RunViewModel @Inject constructor(
    private val manager: RunSessionManager,
    private val clock: Clock,
    // Firestore는 google-services.json이 없으면 만들 수 없어서 필요할 때만 꺼낸다.
    private val runSaver: Lazy<RunSaver>,
    myTeamSource: MyTeamSource,
) : ViewModel() {

    private val events = Channel<RunEvent>(Channel.BUFFERED)
    val eventFlow: Flow<RunEvent> = events.receiveAsFlow()

    /** EXT-02: 미니 지도 선은 5초마다만 갱신한다. */
    private val path: Flow<List<LatLngValue>> = flow {
        while (true) {
            emit(miniMapPath(manager.state.value.acceptedPoints))
            delay(MINI_MAP_REFRESH_MS)
        }
    }

    /** 종료를 눌러 띄운 확인 창(일시정지 중). */
    private val stopPrompt = MutableStateFlow(StopPrompt.NONE)

    /** 종료를 확인해 결과 화면으로 넘어가는 중. 그 사이 "저장하지 않은 러닝" 화면을 그리지 않는다. */
    private val openingResult = MutableStateFlow(false)

    val uiState: StateFlow<RunScreenUiState> = combine(
        manager.state,
        myTeamSource.observeMyTeam(),
        path,
        stopPrompt,
        openingResult,
    ) { state, team, path, prompt, opening ->
        runScreenUiState(state, team, path, prompt, opening)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RunScreenUiState.Loading)

    /** 권한 확인 뒤 시작 버튼. 카운트다운을 시작하고 GPS 준비를 위해 서비스를 바로 띄운다. */
    fun start() {
        if (uiState.value !is RunScreenUiState.Ready) return
        viewModelScope.launch {
            if (manager.beginCountdown(newRunId(), clock.nowMs())) events.send(RunEvent.StartService)
        }
    }

    fun cancelCountdown() {
        viewModelScope.launch {
            if (manager.cancelCountdown()) events.send(RunEvent.Close)
        }
    }

    fun togglePause() {
        viewModelScope.launch {
            when (manager.state.value.phase) {
                RunPhase.RUNNING -> manager.pause(clock.nowMs())
                RunPhase.PAUSED -> events.send(RunEvent.RequestResume)
                else -> Unit
            }
        }
    }

    /**
     * 일시정지 중 종료. 바로 끝내지 않고 확인 창을 띄운다(일시정지 유지).
     * 기준 미달(M-05)이면 "너무 짧아 저장되지 않아요", 넘으면 "러닝을 종료할까요?"([stopPromptOnStop]).
     */
    fun stop() {
        stopPrompt.value = stopPromptOnStop(manager.state.value)
    }

    /** "러닝을 종료할까요?"에서 종료. 종료하고 결과 화면으로 간다. */
    fun confirmFinish() {
        if (stopPrompt.value != StopPrompt.CONFIRM_FINISH) return
        stopPrompt.value = StopPrompt.NONE
        // 종료(FINISHED)가 되는 순간부터 결과 화면으로 넘어갈 때까지 일시정지 화면을 그대로 둔다
        openingResult.value = true
        viewModelScope.launch {
            if (manager.finish(clock.nowMs()) == null) {
                openingResult.value = false
                return@launch
            }
            events.send(RunEvent.OpenResult)
        }
    }

    /**
     * 확인 창에서 "계속 달리기". 창만 닫고 일시정지 상태로 둔다. 사용자가 ▶를 눌러야 이어진다(11/29 QA).
     * 기준 미달인 채 종료돼 있던 러닝(앱 재시작 복구)만 예전처럼 다시 시작한다([continueActionFor]).
     */
    fun continueRun() {
        stopPrompt.value = StopPrompt.NONE
        when (continueActionFor(manager.state.value.phase)) {
            ContinueAction.STAY_PAUSED -> Unit
            ContinueAction.RESUME -> viewModelScope.launch { events.send(RunEvent.RequestResume) }
        }
    }

    /**
     * 화면이 위치 권한을 확인한 뒤에만 부른다. 권한 없이 재개하면 서비스가 시작되지 않아
     * 화면만 측정 중으로 남기 때문이다(PR #87 리뷰).
     */
    fun resume() {
        viewModelScope.launch {
            if (manager.resume(clock.nowMs())) events.send(RunEvent.StartService)
        }
    }

    /** 시스템이 측정 서비스 시작을 거절했을 때. 측정 중이면 일시정지, 카운트다운이면 취소로 되돌린다. */
    fun onServiceStartFailed() {
        viewModelScope.launch { manager.stopForServiceFailure(clock.nowMs()) }
    }

    /** 확인 창 바깥을 누르거나 뒤로 가기: 창만 닫고 일시정지를 유지한다. */
    fun dismissStopPrompt() {
        stopPrompt.value = StopPrompt.NONE
    }

    /** 일시정지·종료된 러닝을 저장하지 않고 버린다. */
    fun discard() {
        stopPrompt.value = StopPrompt.NONE
        val runId = manager.state.value.runId ?: return
        viewModelScope.launch {
            if (manager.discard(runId)) events.send(RunEvent.Close)
        }
    }

    fun openResult() {
        viewModelScope.launch { events.send(RunEvent.OpenResult) }
    }

    /**
     * 러닝 ID는 Firestore 문서 ID와 같게 [RunSaver.newRunId]로 만든다.
     * Firebase 설정 파일이 없는 빌드(google-services.json 없음)에서는 같은 길이의 임의 ID로 대신해 측정만은 되게 한다.
     */
    private fun newRunId(): String = runCatching { runSaver.get().newRunId() }.getOrElse { error ->
        Log.w(TAG, "Firestore 없이 임시 러닝 ID 사용", error)
        UUID.randomUUID().toString().replace("-", "").take(RUN_ID_LENGTH)
    }

    private companion object {
        const val TAG = "TDR/run"
        const val MINI_MAP_REFRESH_MS = 5_000L
        const val RUN_ID_LENGTH = 20
    }
}
