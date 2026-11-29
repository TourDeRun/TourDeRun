package com.tourderun.feature.run.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tourderun.R
import com.tourderun.core.designsystem.component.TdrButton
import com.tourderun.core.designsystem.component.TdrButtonStyle
import com.tourderun.core.designsystem.component.TdrCard
import com.tourderun.core.designsystem.component.TdrConfirmDialog
import com.tourderun.core.designsystem.component.TdrIcons
import com.tourderun.core.designsystem.theme.TdrShapes
import com.tourderun.core.designsystem.theme.TdrSize
import com.tourderun.core.designsystem.theme.TdrSpacing
import com.tourderun.core.designsystem.theme.TdrTheme
import com.tourderun.core.ui.Format
import com.tourderun.core.ui.model.stageProgressUi
import com.tourderun.domain.route.routeFor
import com.tourderun.feature.run.service.RunTrackingService
import kotlin.math.roundToLong

/**
 * S09 러닝 진입점. 시작 전(권한·시작) → 카운트다운 → 측정 중 → 종료 후 선택지를 한 화면에서 바꿔 그린다.
 *
 * @param onOpenResult 저장할 러닝이 종료됐을 때. 결과는 `RunSessionManager.state.value.result`에 있다(S10·REC-01이 읽는다)
 * @param onClose 카운트다운 취소·버리기 후 이전 화면으로
 */
@Composable
fun RunRoute(
    onOpenResult: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RunViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var askPermission by rememberSaveable { mutableStateOf(false) }
    var startFailed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                // 이 화면이 보이는 동안에만 서비스를 시작한다(Android 12+ 백그라운드 시작 제한).
                RunEvent.StartService -> if (!RunTrackingService.start(context)) {
                    // 시작 요청이 거절되면 onStartCommand까지 가지 않으므로 여기서 러닝을 되돌린다.
                    viewModel.onServiceStartFailed()
                    when (serviceStartFailureNotice(context.hasRunPermissions())) {
                        ServiceStartFailureNotice.Permission -> askPermission = true
                        ServiceStartFailureNotice.Retry -> startFailed = true
                    }
                }
                RunEvent.RequestResume -> if (context.hasRunPermissions()) viewModel.resume() else askPermission = true
                RunEvent.OpenResult -> onOpenResult()
                RunEvent.Close -> onClose()
            }
        }
    }
    RunContent(
        uiState = uiState,
        onStart = viewModel::start,
        onCancelCountdown = viewModel::cancelCountdown,
        onPauseToggle = viewModel::togglePause,
        onStop = viewModel::stop,
        onDismissPrompt = viewModel::dismissStopPrompt,
        onContinue = viewModel::continueRun,
        onConfirmFinish = viewModel::confirmFinish,
        onDiscard = viewModel::discard,
        onOpenResult = viewModel::openResult,
        onClose = onClose,
        modifier = modifier,
    )
    if (askPermission) {
        RunPermissionDialog(
            onReady = {
                askPermission = false
                viewModel.resume()
            },
            onDismiss = { askPermission = false },
        )
    }
    if (startFailed) RunStartFailedDialog(onDismiss = { startFailed = false })
}

/** RUN-04 측정 서비스를 시작하지 못했을 때 보일 안내. */
enum class ServiceStartFailureNotice {
    /** 위치·알림 권한이 없다. 권한 안내를 띄운다. */
    Permission,

    /** 권한은 있는데 시스템이 시작을 거절했다(백그라운드 시작 제한 등). 다시 시도하라고 알린다. */
    Retry,
}

fun serviceStartFailureNotice(hasRunPermissions: Boolean): ServiceStartFailureNotice =
    if (hasRunPermissions) ServiceStartFailureNotice.Retry else ServiceStartFailureNotice.Permission

/** 권한은 있는데 측정 서비스가 시작되지 않았을 때. 러닝은 일시정지(카운트다운이면 취소) 상태라 다시 누르면 된다. S09와 복구 안내가 같이 쓴다. */
@Composable
internal fun RunStartFailedDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.run_start_failed), style = TdrTheme.typography.body, color = TdrTheme.colors.ink) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_confirm), color = TdrTheme.colors.ink, style = TdrTheme.typography.subtitle)
            }
        },
        containerColor = TdrTheme.colors.bgSurface,
        shape = TdrShapes.lg,
    )
}

/**
 * 다시 시작할 때 위치·알림 권한이 꺼져 있으면 띄운다. 권한을 받기 전까지 러닝은 버튼을 누르기 전 상태
 * (일시정지 또는 종료 결과) 그대로다. S09와 복구 안내(RunRecoveryHost)가 같이 쓴다.
 */
@Composable
internal fun RunPermissionDialog(
    onReady: () -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.run_permission_resume_title),
    continueLabel: String = stringResource(R.string.run_resume),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = TdrTheme.typography.title) },
        text = { RunPermissionGate(onReady = onReady, continueLabel = continueLabel) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TdrTheme.colors.ink, style = TdrTheme.typography.subtitle)
            }
        },
        containerColor = TdrTheme.colors.bgSurface,
        shape = TdrShapes.lg,
    )
}

@Composable
fun RunContent(
    uiState: RunScreenUiState,
    onStart: () -> Unit,
    onCancelCountdown: () -> Unit,
    onPauseToggle: () -> Unit,
    onStop: () -> Unit,
    onDismissPrompt: () -> Unit,
    onContinue: () -> Unit,
    onDiscard: () -> Unit,
    onOpenResult: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onConfirmFinish: () -> Unit = {},
) {
    when (uiState) {
        is RunScreenUiState.Running -> {
            RunningScreen(uiState.running, onPauseToggle, onStop, modifier)
            if (uiState.tooShortPrompt) TooShortDialog(uiState.running, onContinue, onDiscard, onDismissPrompt)
            if (uiState.finishPrompt) FinishConfirmDialog(uiState.running, onContinue, onConfirmFinish, onDismissPrompt)
        }
        else -> TdrTheme(darkTheme = true) {
            RunFrame(modifier) {
                when (uiState) {
                    RunScreenUiState.Loading -> Unit
                    RunScreenUiState.NoTeam -> NoTeamContent(onClose)
                    is RunScreenUiState.Ready -> ReadyContent(uiState, onStart, onClose)
                    is RunScreenUiState.Countdown -> CountdownContent(uiState.sec, onCancelCountdown)
                    is RunScreenUiState.Finished -> FinishedContent(uiState, onDiscard, onOpenResult)
                    is RunScreenUiState.Running -> Unit
                }
            }
        }
    }
}

@Composable
private fun RunFrame(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .background(TdrTheme.colors.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = TdrSpacing.screenHorizontal, vertical = TdrSpacing.s6),
        verticalArrangement = Arrangement.spacedBy(TdrSpacing.s4),
        content = content,
    )
}

@Composable
private fun ColumnScope.NoTeamContent(onClose: () -> Unit) {
    Text(stringResource(R.string.run_no_team_title), style = TdrTheme.typography.titleLg)
    Text(stringResource(R.string.run_no_team_body), style = TdrTheme.typography.body, color = TdrTheme.colors.inkMuted)
    Spacer(Modifier.weight(1f))
    TdrButton(stringResource(R.string.run_close), onClose, style = TdrButtonStyle.Outline)
}

@Composable
private fun ColumnScope.ReadyContent(uiState: RunScreenUiState.Ready, onStart: () -> Unit, onClose: () -> Unit) {
    val colors = TdrTheme.colors
    val type = TdrTheme.typography
    val stage = uiState.stage
    val context = LocalContext.current
    // 권한이 있으면 ▶가 바로 시작하고, 없을 때만 권한 안내 창을 띄운다.
    var askPermission by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.run_ready_title), style = type.titleLg, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose) {
            Icon(TdrIcons.Close, contentDescription = stringResource(R.string.run_close), tint = colors.inkMuted)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(TdrSpacing.s1)) {
        Text(stringResource(R.string.run_ready_stage, stage.stageNumber, stage.fromCity, stage.toCity), style = type.subtitle)
        Text(
            if (stage.finished) {
                stringResource(R.string.stage_finished, stage.toCity)
            } else {
                stringResource(R.string.run_to_next, stage.toCity, Format.kmUp(stage.toNextM, decimals = 2))
            },
            style = type.caption,
            color = colors.inkMuted,
        )
    }
    RouteJourneyAnimation(
        route = routeFor(uiState.season),
        teamDistanceM = stage.teamDistanceM,
        contentDescription = stringResource(R.string.run_ready_route_desc, stage.fromCity, stage.toCity),
        modifier = Modifier.weight(1f).fillMaxWidth(),
    )
    Surface(
        onClick = { if (context.hasRunPermissions()) onStart() else askPermission = true },
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .size(TdrSize.runButton)
            .shadow(TdrSpacing.s3, CircleShape, ambientColor = colors.brand, spotColor = colors.brand),
        shape = CircleShape,
        color = colors.brand,
        contentColor = colors.inkOnBrand,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(TdrIcons.Play, contentDescription = stringResource(R.string.run_start), modifier = Modifier.size(TdrSize.runButtonIcon))
        }
    }
    BatteryOptimizationTip(Modifier.fillMaxWidth())
    if (askPermission) {
        RunPermissionDialog(
            title = stringResource(R.string.run_permission_start_title),
            continueLabel = stringResource(R.string.run_start),
            onReady = {
                askPermission = false
                onStart()
            },
            onDismiss = { askPermission = false },
        )
    }
}

@Composable
private fun ColumnScope.CountdownContent(sec: Int, onCancel: () -> Unit) {
    val type = TdrTheme.typography
    Spacer(Modifier.weight(1f))
    // 숫자가 바뀔 때마다 크게 나타났다가 작아지며 사라진다.
    AnimatedContent(
        targetState = sec.coerceAtLeast(1),
        transitionSpec = {
            (scaleIn(initialScale = 1.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut())
        },
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
        label = "countdown",
    ) { n ->
        Text(
            n.toString(),
            style = type.runHero,
            color = TdrTheme.colors.brandBright,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Text(
        stringResource(R.string.run_countdown_gps),
        style = type.body,
        color = TdrTheme.colors.inkMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.weight(1f))
    TdrButton(stringResource(R.string.run_countdown_cancel), onCancel, style = TdrButtonStyle.Outline)
}

@Composable
private fun ColumnScope.FinishedContent(
    uiState: RunScreenUiState.Finished,
    onDiscard: () -> Unit,
    onOpenResult: () -> Unit,
) {
    val colors = TdrTheme.colors
    val type = TdrTheme.typography
    // 종료 후 결과 화면을 닫았거나 앱을 다시 연 경우. 저장(REC-01)은 결과 화면에서 한다.
    Spacer(Modifier.weight(1f))
    Text(stringResource(R.string.run_finished_title), style = type.titleLg, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    TdrCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(TdrSpacing.s1)) {
                Text(Format.km(uiState.distanceM.roundToLong(), decimals = 2), style = type.statLg)
                Text(stringResource(R.string.unit_km), style = type.subtitle, color = colors.inkMuted)
            }
            Text(Format.duration(uiState.movingSec), style = type.subtitle, color = colors.inkMuted)
        }
    }
    Text(
        stringResource(R.string.run_finished_hint),
        style = type.caption,
        color = colors.inkMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.weight(1f))
    TdrButton(stringResource(R.string.run_finished_open), onOpenResult, Modifier.fillMaxWidth())
    TdrButton(stringResource(R.string.run_too_short_discard), onDiscard, Modifier.fillMaxWidth(), style = TdrButtonStyle.OutlineDanger)
}

/** M-05 기준 미달로 종료를 누른 경우. 바깥을 누르면 창만 닫히고 일시정지가 유지된다. */
@Composable
private fun TooShortDialog(run: RunningUiState, onContinue: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) {
    TdrTheme(darkTheme = true) {
        TdrConfirmDialog(
            title = stringResource(R.string.run_too_short_title),
            body = stringResource(
                R.string.run_too_short_body,
                Format.km(run.distanceM.roundToLong(), decimals = 2),
                Format.duration(run.movingSec),
            ),
            confirmText = stringResource(R.string.run_too_short_discard),
            onConfirm = onDiscard,
            onDismiss = onDismiss,
            danger = true,
            dismissText = stringResource(R.string.run_too_short_continue),
            onDismissClick = onContinue,
        )
    }
}

/** 기준을 넘긴 러닝의 종료 확인(11/29 QA). 계속 달리기·바깥 누르기는 창만 닫고 일시정지를 유지한다. */
@Composable
private fun FinishConfirmDialog(run: RunningUiState, onContinue: () -> Unit, onFinish: () -> Unit, onDismiss: () -> Unit) {
    TdrTheme(darkTheme = true) {
        TdrConfirmDialog(
            title = stringResource(R.string.run_finish_confirm_title),
            body = stringResource(
                R.string.run_finish_confirm_body,
                Format.km(run.distanceM.roundToLong(), decimals = 2),
                Format.duration(run.movingSec),
            ),
            confirmText = stringResource(R.string.run_finish_confirm),
            onConfirm = onFinish,
            onDismiss = onDismiss,
            danger = true,
            dismissText = stringResource(R.string.run_too_short_continue),
            onDismissClick = onContinue,
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RunReadyPreview() {
    RunContent(RunScreenUiState.Ready(stageProgressUi(66_800, routeFor(1))), {}, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RunCountdownPreview() {
    RunContent(RunScreenUiState.Countdown(3), {}, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RunFinishConfirmPreview() {
    RunContent(
        RunScreenUiState.Running(
            RunningUiState(5_230.0, 1_800, 344, 0, isPaused = true, stageWithRun = stageProgressUi(66_800, routeFor(1))),
            finishPrompt = true,
        ), {}, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RunTooShortPreview() {
    RunContent(
        RunScreenUiState.Running(
            RunningUiState(42.0, 35, 0, 0, isPaused = true, stageWithRun = stageProgressUi(66_800, routeFor(1))),
            tooShortPrompt = true,
        ), {}, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun RunNoTeamPreview() {
    RunContent(RunScreenUiState.NoTeam, {}, {}, {}, {}, {}, {}, {}, {}, {})
}
