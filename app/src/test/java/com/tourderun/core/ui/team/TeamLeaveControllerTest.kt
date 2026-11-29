package com.tourderun.core.ui.team

import com.tourderun.R
import com.tourderun.core.data.DataError
import com.tourderun.core.data.Loaded
import com.tourderun.core.data.firestore.TeamDto
import com.tourderun.core.data.run.RunActivity
import com.tourderun.core.data.run.RunBusyReason
import com.tourderun.core.data.session.FakeSessionRepository
import com.tourderun.core.data.team.FakeTeamRepository
import com.tourderun.core.data.team.TeamRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TEAM-07 팀 나가기 공용 판정·상태 (11/29 QA). S13 프로필(`ProfileViewModel`)과 S14(`TeamViewModel`)가 같은
 * [TeamLeaveController]를 쓰므로 여기서 둘의 동작을 같이 확인한다.
 */
class TeamLeaveControllerTest {

    /** leaveTeam 호출 수를 세고, [gate]가 풀릴 때까지 결과를 늦춘다. 나머지는 [FakeTeamRepository]. */
    private class CountingTeamRepository(
        private val result: Result<Unit> = Result.success(Unit),
        private val memberCount: Int = 2,
    ) : TeamRepository by FakeTeamRepository() {
        var leaveCalls = 0
        /** 풀릴 때까지 leaveTeam 결과를 늦춘다. 기본은 이미 풀림 */
        var hold: CompletableDeferred<Unit> = CompletableDeferred(Unit)

        override suspend fun leaveTeam(uid: String, teamId: String): Result<Unit> {
            leaveCalls++
            hold.await()
            return result
        }

        override fun observeTeam(teamId: String): Flow<Loaded<TeamDto?>> = flowOf(
            Loaded.Ready(TeamDto(teamId, "뛰뛰크루", 0, 0, memberCount = memberCount, distanceM = 0, reachedAtMs = 0), isFromCache = false),
        )
    }

    private class FakeRunActivity(reason: RunBusyReason? = null) : RunActivity {
        override val busyReason = MutableStateFlow(reason)
        override suspend fun clearDeviceData() = Unit
    }

    /** runBlocking 스레드 하나에서 돈다. 상태는 늘 구독해 두어 `state.value`가 최신이다. */
    private class Harness(
        parent: CoroutineScope,
        val repo: CountingTeamRepository = CountingTeamRepository(),
        val run: FakeRunActivity = FakeRunActivity(),
    ) {
        val scope = CoroutineScope(parent.coroutineContext + Job())
        val messages = mutableListOf<Int>()
        var left = 0
        val controller = TeamLeaveController(
            scope = scope,
            session = FakeSessionRepository(),
            teamRepository = repo,
            runActivity = run,
            onMessage = { messages += it },
            onLeft = { left++ },
        )
        init {
            scope.launch { controller.state.collect {} }
        }
        val state: LeaveUiState get() = controller.state.value
    }

    /** 컨트롤러가 띄운 코루틴이 다음 대기 지점까지 가게 한다. */
    private suspend fun settle() = repeat(20) { yield() }

    @Test fun `나가기 → 확인 창 → 확인 → leaveTeam 1번, 창 닫힘`() = runBlocking {
        val h = Harness(this)
        h.controller.click()
        settle()
        assertTrue(h.state.showConfirm)

        h.controller.confirm()
        settle()

        assertEquals(1, h.repo.leaveCalls)
        assertEquals(1, h.left)
        assertFalse(h.state.showConfirm)
        h.scope.cancel()
    }

    @Test fun `나가는 중에 확인을 두 번 눌러도 leaveTeam은 1번, 그동안 버튼 끔`() = runBlocking {
        val h = Harness(this)
        h.repo.hold = CompletableDeferred()
        h.controller.click()
        settle()

        h.controller.confirm()
        h.controller.confirm()
        settle()
        assertTrue(h.state.isLeaving)

        h.repo.hold.complete(Unit)
        settle()
        assertEquals(1, h.repo.leaveCalls)
        assertFalse(h.state.isLeaving)
        h.scope.cancel()
    }

    @Test fun `측정 중이면 leaveTeam 0번, 창 없이 러닝 안내`() = runBlocking {
        val h = Harness(this, run = FakeRunActivity(RunBusyReason.ACTIVE))
        h.controller.click()
        settle()
        h.controller.confirm()
        settle()

        assertEquals(0, h.repo.leaveCalls)
        assertEquals(listOf(R.string.run_busy_active, R.string.run_busy_active), h.messages)
        assertFalse(h.state.showConfirm)
        h.scope.cancel()
    }

    @Test fun `확인 창이 열린 사이 저장 대기가 되면 확인해도 leaveTeam 0번 + 안내`() = runBlocking {
        val h = Harness(this)
        h.controller.click()
        settle()
        h.run.busyReason.value = RunBusyReason.SAVING

        h.controller.confirm()
        settle()

        assertEquals(0, h.repo.leaveCalls)
        assertEquals(listOf(R.string.run_busy_saving), h.messages)
        assertFalse(h.state.showConfirm)
        h.scope.cancel()
    }

    @Test fun `오프라인 실패 → 창 유지 + 연결 문구, 다시 누를 수 있음`() = runBlocking {
        // 저장소의 10초 제한 초과와 같은 예외(오프라인이면 트랜잭션이 여기서 끝난다)
        val timeout = requireNotNull(runCatching { withTimeout(1) { awaitCancellation() } }.exceptionOrNull()) { "시간 초과 예외" }
        val h = Harness(this, repo = CountingTeamRepository(result = Result.failure(timeout)))
        h.controller.click()
        settle()
        h.controller.confirm()
        settle()

        assertTrue(h.state.showConfirm)
        assertFalse(h.state.isLeaving)
        assertEquals(R.string.team_leave_error_network, h.state.errorRes)
        assertEquals(0, h.left)

        h.controller.confirm()
        settle()
        assertEquals(2, h.repo.leaveCalls)
        h.scope.cancel()
    }

    @Test fun `마지막 1명이면 isLast(팀이 없어져요 문구), 아니면 false`() = runBlocking {
        val last = Harness(this, repo = CountingTeamRepository(memberCount = 1))
        settle()
        assertTrue(last.state.isLast)
        last.scope.cancel()

        val two = Harness(this, repo = CountingTeamRepository(memberCount = 2))
        settle()
        assertFalse(two.state.isLast)
        two.scope.cancel()

        assertFalse(isLastMember(Loaded.Ready(null, isFromCache = false)))
        assertFalse(isLastMember(Loaded.Failed(DataError.Unavailable)))
    }

    @Test fun `나가는 중에는 닫기를 눌러도 창이 남는다`() = runBlocking {
        val h = Harness(this)
        h.repo.hold = CompletableDeferred()
        h.controller.click()
        settle()
        h.controller.confirm()
        settle()

        h.controller.dismiss()
        assertTrue(h.state.showConfirm)

        h.repo.hold.complete(Unit)
        settle()
        assertNull(h.state.errorRes)
        assertFalse(h.state.showConfirm)
        h.scope.cancel()
    }
}
