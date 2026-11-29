package com.tourderun.core.data.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TEAM-06 "팀에서 내보내졌어요" 안내를 켤지 (11/29 QA). */
class KickedNoticeTest {
    @Test fun `서버의 내 teamId가 아직 보던 팀 → 남이 내보낸 것`() {
        assertTrue(isKickedOnServer(serverTeamId = "t1", watchedTeamId = "t1"))
    }

    @Test fun `서버의 내 teamId가 비었음 → 스스로 나갔거나 마지막 1명이라 팀이 지워짐`() {
        assertFalse(isKickedOnServer(serverTeamId = null, watchedTeamId = "t1"))
    }

    @Test fun `서버의 내 teamId가 다른 팀 → 알리지 않는다`() {
        assertFalse(isKickedOnServer(serverTeamId = "t2", watchedTeamId = "t1"))
    }
}
