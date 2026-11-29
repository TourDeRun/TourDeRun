package com.tourderun.feature.team.ui

import com.tourderun.core.data.session.SessionState
import com.tourderun.core.data.session.SessionUser
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AwaitSessionTeamTest {

    private val user = SessionUser("u1", "민찬")

    @Test fun `세션이 새 팀의 Ready가 되면 기다림이 끝난다`() = runBlocking {
        val state = MutableStateFlow<SessionState>(SessionState.NoTeam(user))
        val waiting = async { awaitSessionTeam(state, teamId = "t1", timeoutMs = 5_000) }
        yield()
        state.value = SessionState.Ready(user, teamId = "t1")
        assertTrue(waiting.await())
    }

    @Test fun `이미 Ready면 바로 끝난다`() = runBlocking {
        val state = MutableStateFlow<SessionState>(SessionState.Ready(user, teamId = "t1"))
        assertTrue(awaitSessionTeam(state, teamId = "t1", timeoutMs = 5_000))
    }

    @Test fun `NoTeam이 계속되면 제한 시간 뒤 false`() = runBlocking {
        val state = MutableStateFlow<SessionState>(SessionState.NoTeam(user))
        assertFalse(awaitSessionTeam(state, teamId = "t1", timeoutMs = 50))
    }

    @Test fun `다른 팀의 Ready는 기다림을 끝내지 않는다`() = runBlocking {
        val state = MutableStateFlow<SessionState>(SessionState.Ready(user, teamId = "other"))
        assertFalse(awaitSessionTeam(state, teamId = "t1", timeoutMs = 50))
    }
}
