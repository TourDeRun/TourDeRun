package com.tourderun.feature.profile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tourderun.R
import com.tourderun.core.data.Loaded
import com.tourderun.core.data.card.CardRepository
import com.tourderun.core.data.card.OwnedCard
import com.tourderun.core.data.record.RunRepository
import com.tourderun.core.data.run.RunActivity
import com.tourderun.core.data.session.MyStats
import com.tourderun.core.data.session.SessionRepository
import com.tourderun.core.data.session.SessionState
import com.tourderun.core.data.session.teamId
import com.tourderun.core.data.session.uid
import com.tourderun.core.data.team.MyTeamSource
import com.tourderun.core.data.team.TeamRepository
import com.tourderun.core.ui.model.RunRowUi
import com.tourderun.core.ui.team.LeaveUiState
import com.tourderun.core.ui.team.TeamLeaveController
import com.tourderun.core.ui.model.toRowUi
import com.tourderun.domain.journey.arrivals
import com.tourderun.domain.model.Route
import com.tourderun.domain.route.routeFor
import com.tourderun.domain.team.validateNickname
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** S13 위쪽 값. 아직 모르면 null·0. */
data class ProfileHeader(
    val nickname: String?,
    val teamName: String?,
    /** 아직 모르거나 읽기에 실패하면 null → 화면은 "–" (0과 구분). */
    val totalM: Long? = null,
    val runCount: Long? = null,
    /** 내 members 문서의 역할이 팀장인지. 팀이 없거나 아직 모르면 null → 화면은 역할을 숨긴다. */
    val isLeader: Boolean? = null,
    /** 세션에 팀이 있는지. "팀 나가기" 줄을 보일지 정한다. */
    val hasTeam: Boolean = false,
)

/**
 * AUTH-03 닉네임 수정 창 상태. 창이 닫혀 있으면 null.
 *
 * @property errorRes 저장을 시작하지 못했을 때 문구
 */
data class NicknameEditState(
    val value: String,
    val errorRes: Int? = null,
) {
    /** S02와 같은 규칙(2~10자, 한글·영문·숫자). */
    val isValid: Boolean get() = validateNickname(value.trim()) == null
}

sealed interface ProfileAction {
    data object EditNickname : ProfileAction
    /** TEAM-07 팀 나가기 (S14와 같은 [TeamLeaveController]). */
    data object LeaveTeamClick : ProfileAction
    data object LeaveTeamConfirm : ProfileAction
    data object LeaveTeamDismiss : ProfileAction
    data class NicknameChanged(val value: String) : ProfileAction
    data object SaveNickname : ProfileAction
    data object DismissNickname : ProfileAction
}

/**
 * 가진 카드 + 팀 거리 → S13 지역 도감 요약. 경로에 있는 도시 카드만 센다.
 * 다음 카드는 팀이 다음에 도착할 도시. 팀이 없거나 완주했으면 null.
 */
internal fun collectionSummary(route: Route, owned: List<OwnedCard>, teamDistanceM: Long?): CollectionSummaryUi {
    val cityIds = route.cities.map { it.id }.toSet()
    val next = teamDistanceM?.let { route.cities.getOrNull(arrivals(it, route) + 1) }
    return CollectionSummaryUi(
        collected = owned.count { it.cityId in cityIds },
        total = route.cities.size,
        nextCity = next?.nameKo,
    )
}

/**
 * S13 프로필. 닉네임(세션)·팀 이름(내 팀)·팀 역할(members)·누적 거리·러닝 횟수(users)·최근 기록(runs)·
 * 지역 도감 요약(users.cards)은 진짜 값이다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val session: SessionRepository,
    myTeamSource: MyTeamSource,
    teamRepository: TeamRepository,
    runRepository: RunRepository,
    cardRepository: CardRepository,
    runActivity: RunActivity,
) : ViewModel() {

    private val _messages = Channel<Int>(Channel.BUFFERED)
    /** 한 번만 보여 줄 안내(문구 리소스 ID). RUN-02 러닝 중이라 팀 나가기가 막힌 경우 등. */
    val messages: Flow<Int> = _messages.receiveAsFlow()

    /**
     * TEAM-07 팀 나가기. 판정·상태·호출은 S14와 같은 [TeamLeaveController]. 나가면 세션이 NoTeam이 되어
     * `followEntryStage`가 S03으로 옮기므로 여기서는 화면을 옮기지 않는다.
     */
    private val leaveController = TeamLeaveController(
        scope = viewModelScope,
        session = session,
        teamRepository = teamRepository,
        runActivity = runActivity,
        onMessage = { _messages.send(it) },
    )

    /** 나가기 확인 창·진행 상태. */
    val leave: StateFlow<LeaveUiState> = leaveController.state

    private val uid = session.state.map { it.uid }.distinctUntilChanged()

    /** 가장 최근 기록 한 줄. 기록이 없거나 아직 모르거나 읽기 실패면 null(화면은 빈 안내). */
    val latestRun: StateFlow<RunRowUi?> = uid
        .flatMapLatest { uid ->
            if (uid == null) flowOf(null) else runRepository.observeRuns(uid, limit = 1).map { loaded ->
                (loaded as? Loaded.Ready)?.value?.firstOrNull()?.toRowUi()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 지역 도감 요약. 아직 모르거나 읽기 실패면 null(카드를 숨긴다). */
    val collection: StateFlow<CollectionSummaryUi?> =
        combine(uid.flatMapLatest { cardRepository.observeOwned(it) }, myTeamSource.observeMyTeam()) { owned, team ->
            (owned as? Loaded.Ready)?.value?.let { cards ->
                collectionSummary(routeFor(team?.season ?: 1), cards, team?.standing?.distanceM)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 내가 팀장인지. 팀원 목록에서 내 줄을 찾는다(팀장 넘기기·승계로 바뀌면 바로 반영). */
    private val isLeader = session.state
        .map { state -> state.uid?.let { uid -> state.teamId?.let { teamId -> uid to teamId } } }
        .distinctUntilChanged()
        .flatMapLatest<Pair<String, String>?, Boolean?> { key ->
            if (key == null) {
                flowOf(null)
            } else {
                val (uid, teamId) = key
                teamRepository.observeMembers(teamId).map { loaded ->
                    // 읽기 실패면 모름(null)
                    (loaded as? Loaded.Ready)?.value?.firstOrNull { it.uid == uid }?.isLeader
                }
            }
        }

    private val myStats = session.state
        .map { it.uid }
        .distinctUntilChanged()
        .flatMapLatest<String?, MyStats?> { uid ->
            if (uid == null) {
                flowOf(null)
            } else {
                // 읽기 실패면 null → 화면은 0이 아니라 "–"
                session.observeMyStats(uid).map { (it as? Loaded.Ready)?.value }
            }
        }

    val header: StateFlow<ProfileHeader> =
        combine(session.state, myTeamSource.observeMyTeam(), myStats, isLeader) { state, team, stats, leader ->
            ProfileHeader(
                nickname = state.nickname,
                teamName = team?.standing?.name,
                totalM = stats?.totalM,
                runCount = stats?.runCount,
                isLeader = leader,
                hasTeam = state.teamId != null,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileHeader(null, null))

    private val _nicknameEdit = MutableStateFlow<NicknameEditState?>(null)
    val nicknameEdit: StateFlow<NicknameEditState?> = _nicknameEdit.asStateFlow()

    fun onAction(action: ProfileAction) {
        when (action) {
            ProfileAction.EditNickname ->
                _nicknameEdit.value = NicknameEditState(value = session.state.value.nickname.orEmpty())
            is ProfileAction.NicknameChanged ->
                _nicknameEdit.update { it?.copy(value = action.value, errorRes = null) }
            ProfileAction.SaveNickname -> saveNickname()
            ProfileAction.DismissNickname -> _nicknameEdit.value = null
            ProfileAction.LeaveTeamClick -> leaveController.click()
            ProfileAction.LeaveTeamConfirm -> leaveController.confirm()
            ProfileAction.LeaveTeamDismiss -> leaveController.dismiss()
        }
    }

    private fun saveNickname() {
        val edit = _nicknameEdit.value ?: return
        if (!edit.isValid) return
        val state = session.state.value
        val uid = state.uid ?: return
        val nickname = edit.value.trim()
        if (nickname == state.nickname) {
            _nicknameEdit.value = null
            return
        }
        session.updateNickname(uid = uid, teamId = state.teamId, nickname = nickname)
            .onSuccess { _nicknameEdit.value = null }
            .onFailure { _nicknameEdit.update { it?.copy(errorRes = R.string.profile_nickname_error) } }
    }
}

private val SessionState.nickname: String?
    get() = when (this) {
        is SessionState.NoTeam -> user.nickname
        is SessionState.Ready -> user.nickname
        else -> null
    }
