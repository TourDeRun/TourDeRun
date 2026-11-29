package com.tourderun.feature.home.ui

import com.tourderun.core.designsystem.component.TeamColor
import com.tourderun.core.ui.model.MemberUi
import org.junit.Assert.assertEquals
import org.junit.Test

/** S07 팀원 기여 카드 값 (TEAM-04·EXT-03). */
class MembersChartTest {

    @Test fun `1인 팀 84960m → 팀 합계와 기여 거리가 둘 다 84점9`() {
        val members = listOf(MemberUi("u1", "민지", TeamColor.BLUE, 84_960, isLeader = true, percent = 100))

        val chart = membersChart(members, teamDistanceM = 84_960)

        assertEquals("84.9", chart.totalKm)
        assertEquals(listOf("84.9"), chart.bars.map { it.km })
    }

    @Test fun `여러 명이면 팀원 순서대로 각자 내림 → 합계보다 큰 기여 거리가 없다`() {
        val members = listOf(
            MemberUi("u2", "서준", TeamColor.NAVY, 43_970, percent = 52),
            MemberUi("u1", "민지", TeamColor.BLUE, 40_990, percent = 48),
        )

        val chart = membersChart(members, teamDistanceM = 84_960)

        assertEquals("84.9", chart.totalKm)
        assertEquals(listOf("43.9", "40.9"), chart.bars.map { it.km })
    }

    @Test fun `퍼센트는 다시 계산하지 않고 MemberUi percent를 쓴다`() {
        // 반올림하면 33·33·33(합 99)이지만 최대 나머지 방식 값 34·33·33을 그대로
        val members = listOf(
            MemberUi("a", "가", TeamColor.BLUE, 10_000, percent = 34),
            MemberUi("b", "나", TeamColor.NAVY, 10_000, percent = 33),
            MemberUi("c", "다", TeamColor.TEAL, 10_000, percent = 33),
        )

        val chart = membersChart(members, teamDistanceM = 30_000)

        assertEquals(listOf(34, 33, 33), chart.bars.map { it.percent })
    }

    @Test fun `나간 팀원 몫이 있어도 홈에는 이전 팀원 막대가 없다`() {
        val members = listOf(
            MemberUi("u1", "민지", TeamColor.BLUE, 30_800, percent = 46),
            MemberUi("u2", "서준", TeamColor.NAVY, 20_000, percent = 30),
        )

        val chart = membersChart(members, teamDistanceM = 66_800)

        assertEquals(listOf("u1", "u2"), chart.bars.map { it.member.uid })
        assertEquals("66.8", chart.totalKm)
    }

    @Test fun `가장 많이 달린 팀원 막대가 1, 나머지는 거리 비율`() {
        val members = listOf(
            MemberUi("u1", "민지", TeamColor.BLUE, 40_000, percent = 50),
            MemberUi("u2", "서준", TeamColor.NAVY, 20_000, percent = 25),
            MemberUi("u3", "하준", TeamColor.TEAL, 10_000, percent = 25),
        )

        val chart = membersChart(members, teamDistanceM = 80_000)

        assertEquals(listOf(1f, 0.5f, 0.25f), chart.bars.map { it.heightFraction })
    }

    @Test fun `거리가 10배로 늘어도 가장 큰 막대는 1 그대로`() {
        val small = membersChart(listOf(MemberUi("u1", "민지", TeamColor.BLUE, 1_000, percent = 100)), 1_000)
        val big = membersChart(listOf(MemberUi("u1", "민지", TeamColor.BLUE, 300_000, percent = 100)), 300_000)

        assertEquals(1f, small.bars.single().heightFraction)
        assertEquals(1f, big.bars.single().heightFraction)
    }

    @Test fun `모두 0km이면 전부 최소 비율`() {
        val members = listOf(
            MemberUi("u1", "민지", TeamColor.BLUE, 0, percent = 0),
            MemberUi("u2", "서준", TeamColor.NAVY, 0, percent = 0),
        )

        val chart = membersChart(members, teamDistanceM = 0)

        assertEquals(listOf(MIN_BAR_FRACTION, MIN_BAR_FRACTION), chart.bars.map { it.heightFraction })
    }

    @Test fun `아주 짧은 기여도 최소 비율보다 작아지지 않는다`() {
        assertEquals(MIN_BAR_FRACTION, barFraction(distanceM = 10, maxM = 100_000))
        assertEquals(1f, barFraction(distanceM = 100_000, maxM = 100_000))
    }

    @Test fun `팀원이 없으면 합계만`() {
        val chart = membersChart(emptyList(), teamDistanceM = 0)

        assertEquals("0.0", chart.totalKm)
        assertEquals(emptyList<MembersChartBar>(), chart.bars)
    }
}
