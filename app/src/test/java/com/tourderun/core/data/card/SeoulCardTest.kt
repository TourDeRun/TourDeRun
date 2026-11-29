package com.tourderun.core.data.card

import com.tourderun.core.data.DataError
import com.tourderun.core.data.Loaded
import com.tourderun.core.data.firestore.FieldOp
import com.tourderun.core.data.firestore.UserFields
import com.tourderun.core.data.firestore.WriteMode
import com.tourderun.core.data.team.teamCreatePlan
import com.tourderun.core.data.team.teamJoinPlan
import com.tourderun.domain.route.routeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #111 처음 팀에 소속될 때 서울 카드. 팀 만들기·참여 배치와 기존 계정 채우기. */
class SeoulCardTest {
    private val route = routeFor(1)
    private val seoulOnly = mapOf(
        UserFields.CARDS to mapOf("seoul" to mapOf(UserFields.CARD_AT to FieldOp.ServerTime, UserFields.CARD_TEAM_NAME to "뛰뛰크루")),
    )

    @Test fun `서울 카드가 없으면 서울 하나`() {
        assertEquals(listOf("seoul"), seoulCardIds(emptySet(), route))
        assertEquals(listOf("seoul"), seoulCardIds(setOf("anyang", "osan"), route))
    }

    @Test fun `이미 서울 카드가 있으면 빈 목록 → 첫 획득 기록을 덮어쓰지 않는다`() {
        assertEquals(emptyList<String>(), seoulCardIds(setOf("seoul"), route))
    }

    @Test fun `팀 만들기, 서울 카드 없음 → users 수정 뒤에 users set merge 한 줄 더`() {
        val plan = teamCreatePlan("u1", "민찬", "t1", "뛰뛰크루", 0, 0, "ABC234", cardCityIds = listOf("seoul"))

        assertEquals(listOf("teams/t1", "teams/t1/members/u1", "inviteCodes/ABC234", "users/u1", "users/u1"), plan.map { it.path })
        // 소속 팀 update에는 카드를 섞지 않는다(섞으면 cards 맵 전체가 바뀌어 가진 카드가 지워진다)
        assertEquals(mapOf(UserFields.TEAM_ID to "t1"), plan[3].fields)
        assertEquals(WriteMode.UPDATE, plan[3].mode)
        assertEquals(WriteMode.SET_MERGE, plan[4].mode)
        assertEquals(seoulOnly, plan[4].fields)
    }

    @Test fun `팀 만들기, 서울 카드 있음 → 카드 쓰기 없이 4개`() {
        val plan = teamCreatePlan("u1", "민찬", "t1", "뛰뛰크루", 0, 0, "ABC234", cardCityIds = emptyList())

        assertEquals(4, plan.size)
    }

    @Test fun `팀 참여 → 팀 이름으로 서울 카드, users 수정과 따로`() {
        val plan = teamJoinPlan("u2", "영훈", "t1", "ABC234", newMemberCount = 2, seenArrivals = 3, teamName = "뛰뛰크루", cardCityIds = listOf("seoul"))

        assertEquals(listOf("teams/t1/members/u2", "teams/t1", "users/u2", "users/u2"), plan.map { it.path })
        assertEquals(mapOf(UserFields.TEAM_ID to "t1"), plan[2].fields)
        assertEquals(WriteMode.SET_MERGE, plan[3].mode)
        assertEquals(seoulOnly, plan[3].fields)
    }

    @Test fun `팀 참여, 서울 카드 있음 → 3개`() {
        val plan = teamJoinPlan("u2", "영훈", "t1", "ABC234", newMemberCount = 2, seenArrivals = 3, teamName = "뛰뛰크루")

        assertEquals(3, plan.size)
    }

    @Test fun `기존 계정 채우기, 서울 카드 없음 → set merge cards seoul 하나`() {
        val write = requireNotNull(seoulCardBackfillWrite("u1", setOf("anyang"), "뛰뛰크루", route)) { "써야 함" }

        assertEquals("users/u1", write.path)
        assertEquals(WriteMode.SET_MERGE, write.mode)
        assertEquals(seoulOnly, write.fields)
    }

    @Test fun `기존 계정 채우기, 서울 카드 있음 → 쓰지 않는다`() {
        assertNull(seoulCardBackfillWrite("u1", setOf("seoul", "anyang"), "뛰뛰크루", route))
    }

    @Test fun `채우기 판단은 서버가 확인한 가진 카드로만`() {
        val cards = listOf(OwnedCard("anyang", 1L, "뛰뛰크루"))
        assertEquals(setOf("anyang"), ownedIdsForBackfill(Loaded.Ready(cards, isFromCache = false)))
        // 캐시 값은 다른 기기에서 받은 서울 카드가 빠져 있을 수 있다
        assertNull(ownedIdsForBackfill(Loaded.Ready(cards, isFromCache = true)))
        assertNull(ownedIdsForBackfill(Loaded.Failed(DataError.Unavailable)))
        assertNull(ownedIdsForBackfill(null))
    }
}
