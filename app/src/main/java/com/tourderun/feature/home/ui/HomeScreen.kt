package com.tourderun.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tourderun.R
import com.tourderun.core.data.DataError
import com.tourderun.core.designsystem.component.CardHeader
import com.tourderun.core.designsystem.component.MascotFace
import com.tourderun.core.designsystem.component.MemberAvatar
import com.tourderun.core.designsystem.component.Pill
import com.tourderun.core.designsystem.component.TdrCard
import com.tourderun.core.designsystem.component.TdrIcons
import com.tourderun.core.designsystem.component.TdrProgressBar
import com.tourderun.core.designsystem.component.TdrTab
import com.tourderun.core.designsystem.component.TeamColor
import com.tourderun.core.designsystem.component.TeamImage
import com.tourderun.core.designsystem.theme.TdrShapes
import com.tourderun.core.designsystem.theme.TdrSpacing
import com.tourderun.core.designsystem.theme.TdrTheme
import com.tourderun.core.ui.Format
import com.tourderun.core.ui.LoadFailed
import com.tourderun.core.ui.loadFailedMessageRes
import com.tourderun.core.ui.model.MemberUi
import com.tourderun.core.ui.model.RivalTeamUi
import com.tourderun.core.ui.model.StageProgressUi
import com.tourderun.core.ui.model.TeamUi
import com.tourderun.core.ui.model.stageProgressUi
import com.tourderun.core.ui.model.toNextCityText
import com.tourderun.core.ui.preview.PreviewSamples
import com.tourderun.core.ui.preview.TabScreenPreview
import com.tourderun.domain.route.routeFor
import kotlin.math.abs
import com.tourderun.core.designsystem.theme.TdrSize

/** 이번 주 요약 (S16 주간 통계로 들어가는 카드). */
data class WeeklySummaryUi(
    val distanceM: Long,
    val runCount: Int,
    /** 지난주 대비 (음수 가능). 지난주 기록이 없으면 null. */
    val diffFromLastWeekM: Long?,
    /** 상위 %를 보일 때만 값이 있다(오프라인·이번 주 0km면 null). [topPercent]와 함께 채운다. */
    val totalTeams: Int?,
    val topPercent: Int?,
)

/** S07 홈 화면 상태. */
data class HomeUiState(
    val team: TeamUi,
    val stage: StageProgressUi,
    val rank: Int,
    val totalTeams: Int,
    /** 바로 앞 팀. 스테이지 안에 없으면 다음 스테이지에서 가장 가까운 팀. 전체 1위면 null. */
    val ahead: RivalTeamUi?,
    /** 바로 뒤 팀. 스테이지 안에 없으면 이전 스테이지에서 가장 가까운 팀. 전체 꼴찌면 null. */
    val behind: RivalTeamUi?,
    /** 아직 통계를 받지 못했으면 null(카드를 숨긴다). */
    val weekly: WeeklySummaryUi?,
    /** 기여 거리 순. 비어 있으면 팀원 카드를 숨긴다. */
    val members: List<MemberUi>,
    /** [ahead]가 다음 스테이지 팀 (RACE-02). */
    val aheadIsOtherStage: Boolean = false,
    /** [behind]가 이전 스테이지 팀 (RACE-02). */
    val behindIsOtherStage: Boolean = false,
    /** 기기 캐시 값을 보여 주는 중. */
    val isOffline: Boolean = false,
    /** 이번 주 통계를 불러오지 못했다. 이번 주 카드 자리에 실패 + 다시 시도를 보인다. */
    val weeklyError: DataError? = null,
)

/**
 * S07 홈. 하단 탭(홈)은 AppNavHost가 붙인다. 상태를 받기 전과 팀이 없을 때는 바탕만 보인다.
 * 경쟁 상황을 불러오지 못하면 실패 + 다시 시도를 보인다(JRN-03).
 */
@Composable
fun HomeScreen(
    onTeamClick: () -> Unit,
    onStageRankClick: () -> Unit,
    onWeeklyStatsClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val load by viewModel.uiState.collectAsStateWithLifecycle()
    when (val state = load) {
        HomeLoad.Loading -> Box(modifier.fillMaxSize().background(TdrTheme.colors.bgCanvas))
        is HomeLoad.Failed -> HomeFailed(state.error, viewModel::retry, modifier)
        is HomeLoad.Content -> HomeContent(
            uiState = state.ui,
            onTeamClick = onTeamClick,
            onStageRankClick = onStageRankClick,
            onWeeklyStatsClick = onWeeklyStatsClick,
            onRetryWeekly = viewModel::retryWeekly,
            modifier = modifier,
        )
    }
}

/** S07 불러오기 실패. 상태 없음(Preview 대상). */
@Composable
fun HomeFailed(error: DataError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(TdrTheme.colors.bgCanvas)
            .statusBarsPadding()
            .padding(horizontal = TdrSpacing.s5),
        contentAlignment = Alignment.Center,
    ) {
        LoadFailed(error.loadFailedMessageRes(), onRetry)
    }
}

/** S07 화면 내용. 상태 없음(Preview 대상). */
@Composable
fun HomeContent(
    uiState: HomeUiState,
    onTeamClick: () -> Unit,
    onStageRankClick: () -> Unit,
    onWeeklyStatsClick: () -> Unit,
    onRetryWeekly: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TdrTheme.colors
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .statusBarsPadding(),
    ) {
    // 내용이 화면보다 짧으면 팀 카드가 남은 높이를 채워 아래 여백이 생기지 않게 한다(길면 그대로 스크롤).
    // 다른 화면으로 넘어갈 때 하단 탭이 먼저 사라져 높이가 커지는데, 그때 카드가 늘어나 아이콘이 밀려 내려가지 않게
    // 채울 높이는 줄어들 때만 따른다.
    var fillHeight by remember { mutableStateOf(maxHeight) }
    if (maxHeight < fillHeight) fillHeight = maxHeight
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .heightIn(min = fillHeight)
            .padding(start = TdrSpacing.s5, end = TdrSpacing.s5, top = TdrSpacing.s3, bottom = TdrSpacing.s5),
        verticalArrangement = Arrangement.spacedBy(TdrSpacing.s3),
    ) {
        if (uiState.isOffline) {
            // 팀 카드가 맨 아래로 내려가 오프라인 표시는 맨 위에 따로 둔다.
            Pill(
                stringResource(R.string.home_offline),
                background = colors.inkMuted,
                contentColor = colors.inkOnBrand,
                modifier = Modifier.align(Alignment.End),
            )
        }
        StageCard(uiState.stage, uiState.rank, uiState.totalTeams)
        RaceCard(uiState, onStageRankClick)
        val weekly = uiState.weekly
        val weeklyError = uiState.weeklyError
        if (weekly != null) {
            WeeklyCard(weekly, onWeeklyStatsClick)
        } else if (weeklyError != null) {
            TdrCard { LoadFailed(weeklyError.loadFailedMessageRes(), onRetryWeekly) }
        }
        TeamCard(uiState.team, uiState.members, onTeamClick, Modifier.weight(1f))
    }
    }
}

/** 남색 스테이지 카드: 스테이지 n/7 · 순위 · 구간 · 진행 바 · 다음 도시까지. */
@Composable
private fun StageCard(stage: StageProgressUi, rank: Int, totalTeams: Int) {
    val colors = TdrTheme.colors
    val type = TdrTheme.typography
    TdrCard(
        color = colors.brandStrong,
        contentPadding = PaddingValues(horizontal = TdrSpacing.s4, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(TdrSpacing.s25),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(
                stringResource(R.string.stage_of, stage.stageNumber, stage.stageCount),
                background = colors.onBrandChip,
                contentColor = colors.inkOnBrand,
            )
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.home_teams_prefix, totalTeams), style = type.caption, color = colors.inkOnBrandMuted)
            Text(
                stringResource(R.string.rank_value, rank),
                style = type.captionBold,
                color = colors.inkOnBrand,
            )
        }
        Text(
            stringResource(R.string.route_format, stage.fromCity, stage.toCity),
            style = type.titleXl.copy(lineHeight = 30.sp),
            color = colors.inkOnBrand,
        )
        TdrProgressBar(
            progress = stage.progress,
            trackColor = colors.onBrandTrack,
            fillColor = colors.inkOnBrand,
            contentDescription = stringResource(R.string.stage_progress_desc),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.home_stage_done, Format.kmDown(stage.doneInStageM), stage.lengthKm),
                style = type.caption,
                color = colors.inkOnBrandMuted,
                modifier = Modifier.weight(1f),
            )
            Text(
                stage.toNextCityText(),
                style = type.bodySm.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = colors.inkOnBrand,
            )
        }
    }
}

/** 앞·뒤 팀과의 거리 차. 0.1km 단위로 같으면 "같은 거리"(0.0km 앞은 어색하다). */
@Composable
private fun raceGap(diffM: Long, labelRes: Int): String {
    val km = Format.km(abs(diffM))
    return if (km == Format.km(0)) stringResource(R.string.home_race_tie) else stringResource(labelRes, km)
}

@Composable
private fun RaceCard(uiState: HomeUiState, onClick: () -> Unit) {
    val colors = TdrTheme.colors
    val ourM = uiState.team.distanceM
    TdrCard(onClick = onClick) {
        CardHeader(stringResource(R.string.home_race_title), trailing = stringResource(R.string.home_race_all))
        if (uiState.ahead == null && uiState.behind == null) {
            // 앱 전체에 다른 팀이 없다 (RACE-02)
            Text(stringResource(R.string.home_race_empty), style = TdrTheme.typography.body, color = colors.inkMuted)
            return@TdrCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(TdrSpacing.s2)) {
            RaceCell(
                label = stringResource(
                    if (uiState.aheadIsOtherStage) R.string.home_race_ahead_other else R.string.home_race_ahead,
                    uiState.ahead?.name ?: stringResource(R.string.home_race_none),
                ),
                value = uiState.ahead?.let { raceGap(it.distanceM - ourM, R.string.home_race_gap_ahead) } ?: "-",
                valueColor = uiState.ahead?.appearance?.color?.textColor ?: colors.inkMuted,
                background = colors.bgSubtle,
                labelColor = colors.inkMuted,
                modifier = Modifier.weight(1f),
            )
            RaceCell(
                label = stringResource(R.string.home_race_us),
                value = stringResource(R.string.rank_value, uiState.rank),
                valueColor = colors.brand,
                background = colors.brandSoft,
                labelColor = colors.brand,
                modifier = Modifier.weight(1f),
            )
            RaceCell(
                label = stringResource(
                    if (uiState.behindIsOtherStage) R.string.home_race_behind_other else R.string.home_race_behind,
                    uiState.behind?.name ?: stringResource(R.string.home_race_none),
                ),
                value = uiState.behind?.let { raceGap(it.distanceM - ourM, R.string.home_race_gap_behind) } ?: "-",
                valueColor = uiState.behind?.appearance?.color?.textColor ?: colors.inkMuted,
                background = colors.bgSubtle,
                labelColor = colors.inkMuted,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RaceCell(
    label: String,
    value: String,
    valueColor: Color,
    background: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(TdrShapes.md)
            .background(background)
            .padding(horizontal = TdrSpacing.s1, vertical = TdrSpacing.s25),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TdrSpacing.s05),
    ) {
        Text(label, style = TdrTheme.typography.micro, color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = TdrTheme.typography.subtitle.copy(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold), color = valueColor)
    }
}

@Composable
private fun WeeklyCard(weekly: WeeklySummaryUi, onClick: () -> Unit) {
    val colors = TdrTheme.colors
    val type = TdrTheme.typography
    TdrCard(color = colors.highlightSoft, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TdrSpacing.s35)) {
            Icon(TdrIcons.BarChart, contentDescription = null, tint = colors.highlightInk, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TdrSpacing.s05)) {
                Text(
                    stringResource(R.string.home_weekly_title, Format.km(weekly.distanceM), weekly.runCount),
                    style = type.subtitle.copy(lineHeight = 20.sp),
                    color = colors.highlightInk,
                )
                // listOfNotNull은 inline이라 안에서 stringResource를 부를 수 있다
                val sub = if (weekly.distanceM <= 0L) {
                    stringResource(R.string.home_weekly_first)
                } else {
                    listOfNotNull(
                        weekly.diffFromLastWeekM?.let { stringResource(R.string.home_weekly_diff, Format.signedKm(it)) },
                        if (weekly.totalTeams != null && weekly.topPercent != null) {
                            stringResource(R.string.home_weekly_top, weekly.totalTeams, weekly.topPercent)
                        } else {
                            null
                        },
                    ).joinToString(" · ")
                }
                if (sub.isNotEmpty()) {
                    Text(sub, style = type.caption, color = colors.highlightInk)
                }
            }
            Icon(TdrIcons.ChevronRight, contentDescription = null, tint = colors.highlightInk, modifier = Modifier.size(TdrSize.iconSm))
        }
    }
}

/**
 * 팀원 기여 막대 하나.
 *
 * @property km 기여 거리(km, 단위 없음). 합계와 같은 `Format.teamKm`(소수 한 자리 내림)이라 팀원이 팀보다 많이 달린 것으로 보이지 않는다
 * @property percent 팀 거리 중 몫([MemberUi.percent], S14와 같은 값)
 * @property heightFraction 막대 영역 높이 중 이 막대가 차지하는 비율. 가장 많이 달린 팀원이 1
 */
internal data class MembersChartBar(
    val member: MemberUi,
    val distanceM: Long,
    val km: String,
    val percent: Int,
    val heightFraction: Float,
)

/** 팀원 기여 카드 값. [bars]는 팀원 기여 순. */
internal data class MembersChart(val totalKm: String, val bars: List<MembersChartBar>)

/** 0km여도 막대 자리가 보이게 하는 최소 비율. */
internal const val MIN_BAR_FRACTION = 0.04f

/**
 * 막대 높이 비율. 가장 큰 값([maxM])이 막대 영역을 꽉 채우고(1) 나머지는 거리 비율로 줄인다.
 * 모두 0km이면 [maxM]이 0이라 전부 최소 비율이다. 결과는 [MIN_BAR_FRACTION]~1.
 */
internal fun barFraction(distanceM: Long, maxM: Long): Float {
    if (maxM <= 0L) return MIN_BAR_FRACTION
    return (distanceM.coerceAtLeast(0L).toFloat() / maxM).coerceIn(MIN_BAR_FRACTION, 1f)
}

/**
 * 팀원 목록 → 기여 카드 값 (TEAM-04·EXT-03).
 *
 * - 퍼센트는 다시 계산하지 않고 [MemberUi.percent](`contributionShares`, 최대 나머지 방식)를 쓴다.
 * - 나간 팀원 몫("이전 팀원")은 홈에서는 막대로 그리지 않는다(11/29 QA). S14의 "이전 팀원" 줄은 그대로다.
 * - 막대 높이는 [barFraction]: 막대 영역 높이는 고정이고 가장 많이 달린 팀원이 그 높이를 채운다.
 */
internal fun membersChart(members: List<MemberUi>, teamDistanceM: Long): MembersChart {
    val maxM = members.maxOfOrNull { it.contributionM } ?: 0L
    val bars = members.map {
        MembersChartBar(it, it.contributionM, Format.teamKm(it.contributionM), it.percent, barFraction(it.contributionM, maxM))
    }
    return MembersChart(totalKm = Format.teamKm(teamDistanceM), bars = bars)
}

/**
 * 팀원 누적 기록 세로 막대 + 아바타. 막대 영역(왕관·거리 글자·막대) 높이는 [TdrSize.memberChartArea]로 고정해서
 * 기여 거리가 늘어도 아래 아바타가 밀려나지 않는다(11/29 QA).
 */
@Composable
private fun TeamCard(team: TeamUi, members: List<MemberUi>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = TdrTheme.colors
    val type = TdrTheme.typography
    TdrCard(modifier, onClick = onClick, verticalArrangement = Arrangement.spacedBy(TdrSpacing.s35)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TdrSpacing.s3)) {
            TeamImage(team.appearance, size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TdrSpacing.s05)) {
                Text(team.name, style = type.title.copy(fontWeight = FontWeight.ExtraBold, lineHeight = 24.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(R.string.home_team_summary, team.season, team.memberCount, Format.teamKm(team.distanceM)),
                    style = type.caption,
                    color = colors.inkMuted,
                )
            }
            Row(Modifier.align(Alignment.Top), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_team_detail), style = type.captionBold, color = colors.inkMuted)
                Icon(TdrIcons.ChevronRight, contentDescription = null, tint = colors.inkSubtle, modifier = Modifier.size(TdrSize.iconSm))
            }
        }
        // 카드가 늘어나도 팀원 아이콘은 바닥에 두고 막대가 위로 자라게 한다.
        Spacer(Modifier.weight(1f))
        // 팀원 목록을 받기 전에는 막대만 숨긴다.
        if (members.isNotEmpty()) MembersChart(members, team.distanceM)
    }
}

@Composable
private fun MembersChart(members: List<MemberUi>, teamDistanceM: Long) {
    val colors = TdrTheme.colors
    val type = TdrTheme.typography
    val chart = membersChart(members, teamDistanceM)
    val chartDesc = stringResource(
        R.string.home_members_chart_desc,
        // map은 inline이라 안에서 stringResource를 부를 수 있다 (joinToString 람다는 안 된다)
        chart.bars.map { bar ->
            stringResource(R.string.home_members_chart_item, bar.member.nickname, bar.km, bar.percent)
        }.joinToString(", "),
    )
    Column(verticalArrangement = Arrangement.spacedBy(TdrSpacing.s35)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = TdrSpacing.s2)
                .clearAndSetSemantics { contentDescription = chartDesc },
            horizontalArrangement = Arrangement.spacedBy(TdrSpacing.s2),
            verticalAlignment = Alignment.Bottom,
        ) {
            chart.bars.forEach { bar ->
                val m = bar.member
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    // 막대 영역: 높이 고정. 왕관 자리는 늘 비워 둬서 팀원끼리 막대 비율이 맞는다
                    Column(Modifier.height(TdrSize.memberChartArea), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.padding(bottom = TdrSpacing.s05).size(TdrSize.iconSm)) {
                            if (m.isMvp) Icon(TdrIcons.Crown, contentDescription = null, tint = colors.mvp, modifier = Modifier.size(TdrSize.iconSm))
                        }
                        Text(
                            bar.km + stringResource(R.string.unit_km),
                            style = type.label.copy(fontWeight = FontWeight.ExtraBold),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(bottom = TdrSpacing.s1),
                        )
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                            Box(
                                Modifier
                                    .width(40.dp)
                                    .fillMaxHeight(bar.heightFraction)
                                    .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                    .background(m.color.color),
                            )
                        }
                    }
                    MemberAvatar(
                        m.color,
                        size = 52.dp,
                        face = MascotFace.Smile,
                        modifier = Modifier.padding(top = TdrSpacing.s15),
                    )
                    Text(
                        m.nickname,
                        style = type.label.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        modifier = Modifier.padding(top = TdrSpacing.s1),
                    )
                }
            }
        }
        if (members.any { it.isMvp }) {
            Text(stringResource(R.string.home_mvp_hint), style = type.micro, color = colors.inkMuted)
        }
    }
}

@Preview(name = "팀 카드 · 이전 팀원 몫은 막대 없음", widthDp = 390)
@Composable
private fun TeamCardFormerPreview() {
    TdrTheme {
        // 팀 거리 66.8km 중 두 명이 50.8km, 나간 팀원 16.0km는 홈에 막대로 그리지 않는다
        TeamCard(
            team = PreviewSamples.team.copy(memberCount = 2, distanceM = 66_800),
            members = listOf(
                MemberUi("u1", "민지", TeamColor.BLUE, 30_800, isLeader = true, isMvp = true, percent = 46),
                MemberUi("u2", "서준", TeamColor.NAVY, 20_000, percent = 30),
            ),
            onClick = {},
        )
    }
}

@Preview(widthDp = 390, heightDp = 1080)
@Composable
private fun HomeScreenPreview() {
    TabScreenPreview(TdrTab.Home) {
        HomeContent(
            HomeUiState(
                team = PreviewSamples.team,
                stage = PreviewSamples.stage,
                rank = 2,
                totalTeams = 5,
                ahead = PreviewSamples.rivals[0],
                behind = PreviewSamples.rivals[1],
                weekly = WeeklySummaryUi(42_500, 9, 6_100, 38, 11),
                members = PreviewSamples.members,
            ),
            {}, {}, {}, {},
        )
    }
}

/** 빈 상태: 막 만든 1인 팀. 경쟁 팀·팀원 카드 없음, 이번 주 첫 러닝 전. */
@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenEmptyPreview() {
    TabScreenPreview(TdrTab.Home) {
        HomeContent(
            HomeUiState(
                team = PreviewSamples.team.copy(memberCount = 1, distanceM = 0),
                stage = stageProgressUi(0, routeFor(1)),
                rank = 1,
                totalTeams = 1,
                ahead = null,
                behind = null,
                weekly = WeeklySummaryUi(0, 0, null, null, null),
                members = emptyList(),
            ),
            {}, {}, {}, {},
        )
    }
}

@Preview(name = "이번 주 통계 실패", widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenWeeklyFailedPreview() {
    TabScreenPreview(TdrTab.Home) {
        HomeContent(
            HomeUiState(
                team = PreviewSamples.team,
                stage = PreviewSamples.stage,
                rank = 2,
                totalTeams = 5,
                ahead = PreviewSamples.rivals[0],
                behind = PreviewSamples.rivals[1],
                weekly = null,
                members = emptyList(),
                weeklyError = DataError.Unavailable,
            ),
            {}, {}, {}, {},
        )
    }
}

@Preview(name = "불러오기 실패", widthDp = 390, heightDp = 844)
@Composable
private fun HomeFailedPreview() {
    TabScreenPreview(TdrTab.Home) {
        HomeFailed(DataError.PermissionDenied, onRetry = {})
    }
}
