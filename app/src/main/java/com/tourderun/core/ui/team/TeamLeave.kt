package com.tourderun.core.ui.team

import androidx.annotation.StringRes
import com.tourderun.R
import com.tourderun.core.data.DataError
import com.tourderun.core.data.Loaded
import com.tourderun.core.data.firestore.TeamDto
import com.tourderun.core.data.firestore.toDataError
import com.tourderun.core.data.run.RunActivity
import com.tourderun.core.data.session.SessionRepository
import com.tourderun.core.data.session.teamId
import com.tourderun.core.data.session.uid
import com.tourderun.core.data.team.TeamRepository
import com.tourderun.core.ui.blockedMessageRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * TEAM-07 나가기 확인 창 상태 (S14·S13 공용).
 *
 * @property isLast 내가 마지막 1명이라 나가면 팀이 없어지는지. 창 문구가 바뀐다
 */
data class LeaveUiState(
    val showConfirm: Boolean = false,
    val isLeaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val isLast: Boolean = false,
)

/** 팀 문서 → 마지막 1명인지. 아직 모르거나 읽기 실패면 false(일반 문구). */
fun isLastMember(team: Loaded<TeamDto?>): Boolean =
    ((team as? Loaded.Ready)?.value?.memberCount ?: Int.MAX_VALUE) <= 1

/** 나가기 실패 → 문구. 트랜잭션이라 연결 문제면 다시 시도를 권한다. */
@StringRes
fun leaveErrorRes(error: DataError): Int = when (error) {
    DataError.Unavailable -> R.string.team_leave_error_network
    DataError.PermissionDenied, DataError.Other -> R.string.team_leave_error_failed
}

/**
 * TEAM-07 팀 나가기의 판정·상태 (S14 `TeamViewModel`·S13 `ProfileViewModel` 공용, 11/29 QA).
 * 나가기 자체는 [TeamRepository.leaveTeam] 한 곳(팀원 나가기, 팀장이면 승계, 마지막 1명이면 팀 삭제).
 *
 * RUN-02: 러닝 측정·저장 대기 중이면 막고 [onMessage]로 안내한다. 버튼을 누를 때와 확인 직전에 두 번,
 * 저장소를 **지금 읽은 값**(`busyReason.first()`)으로 본다(#132 리뷰).
 * 화면 이동은 하지 않는다. 나가면 세션이 NoTeam이 되고 `followEntryStage`가 S03으로 옮긴다. [onLeft]는 성공 알림만.
 *
 * @param scope 보통 `viewModelScope`
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TeamLeaveController(
    private val scope: CoroutineScope,
    private val session: SessionRepository,
    private val teamRepository: TeamRepository,
    private val runActivity: RunActivity,
    private val onMessage: suspend (messageRes: Int) -> Unit,
    private val onLeft: () -> Unit = {},
) {
    private val dialog = MutableStateFlow(LeaveUiState())

    private val isLast = session.state
        .map { it.teamId }
        .distinctUntilChanged()
        .flatMapLatest { teamId -> if (teamId == null) flowOf(false) else teamRepository.observeTeam(teamId).map(::isLastMember) }

    /** 확인 창·진행 상태. 마지막 1명인지는 팀 문서로 계속 맞춘다. */
    val state: StateFlow<LeaveUiState> = combine(dialog, isLast) { d, last -> d.copy(isLast = last) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), LeaveUiState())

    /** 나가기 버튼. 러닝 중이면 안내만, 아니면 확인 창. */
    fun click() {
        scope.launch {
            val reason = runActivity.busyReason.first()
            if (reason != null) onMessage(reason.blockedMessageRes())
            else dialog.update { it.copy(showConfirm = true, errorRes = null) }
        }
    }

    /** 확인 창 닫기. 나가는 중에는 닫지 않는다. */
    fun dismiss() {
        dialog.update { if (it.isLeaving) it else LeaveUiState() }
    }

    /** 확인 창의 나가기. 나가는 중에 다시 눌러도 한 번만 부른다. */
    fun confirm() {
        if (dialog.value.isLeaving) return
        val current = session.state.value
        val uid = current.uid ?: return
        val teamId = current.teamId ?: return
        dialog.update { it.copy(isLeaving = true, errorRes = null) }
        scope.launch {
            // 확인 창이 열린 사이 러닝이 시작·저장 대기가 됐을 수 있어 실행 직전에 다시 본다
            val reason = runActivity.busyReason.first()
            if (reason != null) {
                dialog.value = LeaveUiState()
                onMessage(reason.blockedMessageRes())
                return@launch
            }
            teamRepository.leaveTeam(uid, teamId)
                .onSuccess {
                    dialog.value = LeaveUiState()
                    onLeft()
                }
                .onFailure { error ->
                    dialog.update { it.copy(isLeaving = false, errorRes = leaveErrorRes(error.toDataError())) }
                }
        }
    }
}
