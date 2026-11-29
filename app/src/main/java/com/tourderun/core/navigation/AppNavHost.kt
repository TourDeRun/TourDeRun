package com.tourderun.core.navigation

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tourderun.R
import com.tourderun.core.data.session.SessionRepository
import com.tourderun.core.data.session.SessionState
import com.tourderun.core.designsystem.component.TdrTab
import com.tourderun.core.designsystem.component.TdrTabBar
import com.tourderun.core.designsystem.theme.TdrTheme
import com.tourderun.feature.collection.ui.CardDetailScreen
import com.tourderun.feature.collection.ui.CollectionScreen
import com.tourderun.feature.home.ui.HomeScreen
import com.tourderun.feature.journey.ui.RoadViewScreen
import com.tourderun.feature.journey.ui.StageClearHost
import com.tourderun.feature.journey.ui.StageClearViewModel
import com.tourderun.feature.profile.ui.NicknameEditDialog
import com.tourderun.feature.profile.ui.ProfileAction
import com.tourderun.feature.profile.ui.ProfileScreen
import com.tourderun.feature.profile.ui.ProfileUiState
import com.tourderun.feature.profile.ui.ProfileViewModel
import com.tourderun.feature.profile.ui.WithdrawAction
import com.tourderun.feature.profile.ui.WithdrawFlow
import com.tourderun.feature.profile.ui.WithdrawViewModel
import com.tourderun.feature.profile.ui.withdrawErrorRes
import com.tourderun.feature.race.ui.StageRankScreen
import com.tourderun.feature.record.ui.RecordDetailScreen
import com.tourderun.feature.record.ui.RecordsScreen
import com.tourderun.feature.run.ui.RunResultHost
import com.tourderun.feature.run.ui.RunRecoveryHost
import com.tourderun.feature.run.ui.RunRoute
import com.tourderun.feature.stat.ui.WeeklyStatsScreen
import com.tourderun.feature.team.ui.TeamEditScreen
import com.tourderun.feature.team.ui.TeamScreen

/**
 * 앱 화면 연결. 탭 화면(홈·로드뷰·프로필)에서만 하단 탭을 보이고, 나머지는 화면 전체를 쓴다.
 *
 * 시작 화면은 [EntryStage]로 정한다. 로그인·닉네임·팀 여부는 모두 [SessionRepository](Firebase)의 값이다.
 */
@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = backStackEntry?.destination?.tab()
    val back: () -> Unit = { navController.popBackStack() }
    val entryViewModel: EntryViewModel = hiltViewModel()
    val sessionState by entryViewModel.sessionState.collectAsStateWithLifecycle()
    val stage = sessionState.toEntryStage()

    // 시작 화면은 세션 상태의 첫 값으로 한 번만 정한다. 그 전에는 로딩 화면을 보인다.
    var startRoute by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(stage) {
        if (startRoute == null && stage != null) startRoute = stage.startRoute()
    }
    val loadError by entryViewModel.loadError.collectAsStateWithLifecycle()
    val start = startRoute
    if (start == null) {
        EntryLoadingScreen(modifier, loadError = loadError, onRetry = entryViewModel::retry)
        return
    }
    // 그 뒤로는 세션 상태가 바뀌면 진입 화면 사이를 옮긴다 (로그인 성공, 닉네임 저장, 로그아웃).
    // 화면이 바뀔 때도 다시 본다: 측정·결과 화면에서 미룬 S03 이동을 그 화면을 벗어날 때 한다(#143).
    val currentRoute = backStackEntry?.destination?.route
    LaunchedEffect(stage, currentRoute) {
        if (stage != null) navController.followEntryStage(stage)
    }
    // RUN-02: 탈퇴 창이 사라진 뒤(팀을 나가 S03으로 옮겨진 뒤)의 탈퇴 실패도 알린다
    val context = LocalContext.current
    LaunchedEffect(entryViewModel) {
        entryViewModel.withdrawFailures.collect { error ->
            // 프로필에 있으면 탈퇴 창 안 문구로 충분하다. 창이 닫히고 다른 화면(S03 등)으로 옮겨진 뒤에만 띄운다(#132 리뷰)
            if (navController.currentDestination?.hasRoute<ProfileRoute>() != true) {
                Toast.makeText(context, withdrawErrorRes(error), Toast.LENGTH_LONG).show()
            }
        }
    }
    // TEAM-06: 팀장이 나를 내보내 S03으로 옮겨지면 한 번 알린다. 스스로 나가거나 팀이 지워진 경우에는 켜지지 않는다.
    // 측정·결과 화면에서는 S03 이동이 미뤄지므로(#143) S03에 도착했을 때 보인다(11/29 QA)
    val kickedNotice by entryViewModel.kickedNotice.collectAsStateWithLifecycle()
    LaunchedEffect(kickedNotice, currentRoute) {
        if (kickedNotice && navController.currentDestination?.hasRoute<TeamStartRoute>() == true) {
            Toast.makeText(context, R.string.team_kicked_notice, Toast.LENGTH_LONG).show()
            entryViewModel.consumeKickedNotice()
        }
    }
    // 진입 화면이 정해진 뒤에도(예: S01에서 로그인 직후) users를 읽다 실패하면 다시 시도를 보인다.
    // 같은 계정으로 리스너만 다시 붙인다. 성공하면 followEntryStage가 다음 화면으로 옮긴다(#134 리뷰)
    if (sessionState is SessionState.Loading && loadError != null) {
        EntryLoadingScreen(modifier, loadError = loadError, onRetry = entryViewModel::retry)
        return
    }

    // JRN-05: 스테이지 클리어 연출이 떠 있는 화면(백 스택 항목 ID). 그 화면이 보이는 동안 하단 탭을 숨긴다.
    // 화면 전환 중에는 두 화면이 같이 그려지므로 항목 ID로 구분한다(떠나는 화면이 늦게 false를 알려도 덮어쓰지 않게).
    var stageClearEntryId by remember { mutableStateOf<String?>(null) }
    val onStageClearShown: (String, Boolean) -> Unit = { entryId, shown ->
        if (shown) stageClearEntryId = entryId else if (stageClearEntryId == entryId) stageClearEntryId = null
    }
    Column(modifier.fillMaxSize().background(TdrTheme.colors.bgCanvas)) {
        NavHost(
            navController = navController,
            startDestination = start,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            entryGraph(navController, onSignOut = entryViewModel::signOut)

            composable<HomeRoute> { entry ->
                WithStageClear(
                    onViewCard = { navController.navigate(CardDetailRoute(it)) },
                    onShownChange = { onStageClearShown(entry.id, it) },
                ) { screenModifier ->
                    HomeScreen(
                        onTeamClick = { navController.navigate(TeamRoute) },
                        onStageRankClick = { navController.navigate(StageRankRoute) },
                        onWeeklyStatsClick = { navController.navigate(WeeklyStatsRoute) },
                        modifier = screenModifier,
                    )
                }
            }
            composable<RoadViewRoute> {
                RoadViewScreen()
            }
            composable<ProfileRoute> {
                val profileViewModel: ProfileViewModel = hiltViewModel()
                val withdrawViewModel: WithdrawViewModel = hiltViewModel()
                val header by profileViewModel.header.collectAsStateWithLifecycle()
                val nicknameEdit by profileViewModel.nicknameEdit.collectAsStateWithLifecycle()
                val latestRun by profileViewModel.latestRun.collectAsStateWithLifecycle()
                val collection by profileViewModel.collection.collectAsStateWithLifecycle()
                // AUTH-04 확인 창 상태는 ViewModel에 둔다(로그아웃 직전에 러닝 상태를 다시 보려고, RUN-02)
                val showLogoutConfirm by withdrawViewModel.showLogoutConfirm.collectAsStateWithLifecycle()
                val leave by profileViewModel.leave.collectAsStateWithLifecycle()
                LaunchedEffect(profileViewModel) {
                    profileViewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                }
                ProfileScreen(
                    uiState = ProfileUiState(
                        nickname = header.nickname.orEmpty(),
                        teamName = header.teamName,
                        isLeader = header.isLeader,
                        totalDistanceM = header.totalM,
                        runCount = header.runCount?.toInt(),
                        latestRun = latestRun,
                        collection = collection,
                        showLogoutConfirm = showLogoutConfirm,
                        hasTeam = header.hasTeam,
                        leave = leave,
                    ),
                    onEditNickname = { profileViewModel.onAction(ProfileAction.EditNickname) },
                    onRecordsClick = { navController.navigate(RecordsRoute) },
                    onRunClick = { navController.navigate(RecordDetailRoute(it.runId)) },
                    onCollectionClick = { navController.navigate(CollectionRoute) },
                    // RUN-02: 러닝 측정·저장 대기 중이면 막고 안내만. 확인 창에서 실행하기 직전에도 다시 본다
                    onLogout = { withdrawViewModel.onAction(WithdrawAction.LogoutClick) },
                    onLogoutDismiss = { withdrawViewModel.onAction(WithdrawAction.LogoutDismiss) },
                    onLogoutConfirm = { withdrawViewModel.onAction(WithdrawAction.LogoutConfirm) },
                    onWithdraw = { withdrawViewModel.onAction(WithdrawAction.Click) },
                    // TEAM-07: 나가면 세션이 NoTeam → followEntryStage가 S03으로 옮긴다(따로 이동하지 않음)
                    onLeaveTeam = { profileViewModel.onAction(ProfileAction.LeaveTeamClick) },
                    onLeaveConfirm = { profileViewModel.onAction(ProfileAction.LeaveTeamConfirm) },
                    onLeaveDismiss = { profileViewModel.onAction(ProfileAction.LeaveTeamDismiss) },
                )
                WithdrawFlow(withdrawViewModel)
                nicknameEdit?.let { edit ->
                    NicknameEditDialog(
                        state = edit,
                        onValueChange = { profileViewModel.onAction(ProfileAction.NicknameChanged(it)) },
                        onSave = { profileViewModel.onAction(ProfileAction.SaveNickname) },
                        onDismiss = { profileViewModel.onAction(ProfileAction.DismissNickname) },
                    )
                }
            }

            composable<RunningRoute> {
                // 권한·카운트다운·측정·종료는 RunRoute 안에서 바뀐다. 종료 결과는 RunSessionManager.state.value.result.
                RunRoute(
                    onOpenResult = {
                        navController.navigate(RunResultRoute) { popUpTo<RunningRoute> { inclusive = true } }
                    },
                    onClose = back,
                )
            }
            composable<RunResultRoute> { entry ->
                // 종료된 러닝을 저장하고 결과를 보인다(REC-01). 저장할 러닝이 없으면 바로 홈으로 간다.
                WithStageClear(
                    onViewCard = { navController.navigate(CardDetailRoute(it)) },
                    onShownChange = { onStageClearShown(entry.id, it) },
                ) { screenModifier ->
                    RunResultHost(
                        onDone = { navController.popBackStack(HomeRoute, inclusive = false) },
                        modifier = screenModifier,
                    )
                }
            }

            composable<RecordsRoute> {
                RecordsScreen(
                    onBack = back,
                    onRunClick = { navController.navigate(RecordDetailRoute(it.runId)) },
                    onStartRun = { navController.selectTab(TdrTab.Run) },
                )
            }
            composable<RecordDetailRoute> {
                // 삭제로 닫힐 때 사용자가 뒤로 가기를 같이 눌러도 이 화면까지만 닫히게 경로를 지정한다.
                RecordDetailScreen(onBack = { navController.popBackStack<RecordDetailRoute>(inclusive = true) })
            }

            composable<TeamRoute> {
                // 초대 코드 공유는 S06을 다시 쓴다. 내보내기(TEAM-06)는 TeamScreen 안 TODO
                TeamScreen(
                    onBack = back,
                    onEdit = { navController.navigate(TeamEditRoute) },
                    onShowInvite = { navController.navigate(InviteCodeRoute) },
                    // TEAM-07: 나가면 users.teamId가 null → 팀 시작(S03)부터 다시
                    onLeft = { navController.resetTo(TeamStartRoute) },
                )
            }
            composable<TeamEditRoute> {
                TeamEditScreen(onBack = back, onSaved = back)
            }

            composable<StageRankRoute> { StageRankScreen(onBack = back) }
            composable<WeeklyStatsRoute> { WeeklyStatsScreen(onBack = back) }

            composable<CollectionRoute> {
                CollectionScreen(
                    onBack = back,
                    onCardClick = { navController.navigate(CardDetailRoute(it.cityId)) },
                )
            }
            composable<CardDetailRoute> {
                CardDetailScreen(onBack = back)
            }
        }

        val stageClearCoversTab = stageClearEntryId != null && stageClearEntryId == backStackEntry?.id
        if (currentTab != null && !stageClearCoversTab) {
            TdrTabBar(selected = currentTab, onSelect = { navController.selectTab(it) })
        }
    }

    // RUN-07: 앱을 열 때 끝나지 않은 러닝이 있으면 어느 화면 위에서든 복구 안내를 먼저 띄운다.
    RunRecoveryHost(
        onOpenRun = { navController.navigate(RunningRoute) { launchSingleTop = true } },
        onOpenResult = { navController.navigate(RunResultRoute) { launchSingleTop = true } },
    )
}

/**
 * 화면 위에 스테이지 클리어 연출([StageClearHost], JRN-05)을 덮는다.
 * 연출이 떠 있는 동안은 아래 화면을 낭독기에서 숨기고([screen]에 넘기는 Modifier), [onShownChange]로 하단 탭을 숨기게 한다.
 * 화면을 떠나면 false를 알린다.
 */
@Composable
private fun WithStageClear(
    onViewCard: (cityId: String) -> Unit,
    onShownChange: (Boolean) -> Unit,
    screen: @Composable (Modifier) -> Unit,
) {
    val clearViewModel: StageClearViewModel = hiltViewModel()
    val clear by clearViewModel.uiState.collectAsStateWithLifecycle()
    val shown = clear != null
    DisposableEffect(shown) {
        onShownChange(shown)
        onDispose { onShownChange(false) }
    }
    screen(if (shown) Modifier.clearAndSetSemantics {} else Modifier)
    StageClearHost(onViewCard = onViewCard, viewModel = clearViewModel)
}

/** 이 화면이 탭 화면이면 그 탭, 아니면 null(하단 탭을 숨긴다). */
private fun NavDestination.tab(): TdrTab? = when {
    hasRoute<HomeRoute>() -> TdrTab.Home
    hasRoute<RoadViewRoute>() -> TdrTab.Road
    hasRoute<ProfileRoute>() -> TdrTab.Profile
    else -> null
}

/** 탭 전환. 탭을 오가도 스크롤 위치 같은 화면 상태가 남고, 뒤로 가기는 항상 홈을 거쳐 앱을 나간다. */
private fun NavController.selectTab(tab: TdrTab) {
    val route: Any = when (tab) {
        TdrTab.Home -> HomeRoute
        TdrTab.Road -> RoadViewRoute
        TdrTab.Profile -> ProfileRoute
        TdrTab.Run -> {
            // 러닝은 탭이 아니라 화면 전체를 덮는 화면이라 그냥 위에 쌓는다.
            // 팀 확인·권한 요청·카운트다운은 RunRoute(S09) 안에서 한다.
            navigate(RunningRoute) { launchSingleTop = true }
            return
        }
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
