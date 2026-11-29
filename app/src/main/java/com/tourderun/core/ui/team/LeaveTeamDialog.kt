package com.tourderun.core.ui.team

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.tourderun.R
import com.tourderun.core.designsystem.theme.TdrShapes
import com.tourderun.core.designsystem.theme.TdrSpacing
import com.tourderun.core.designsystem.theme.TdrTheme

/** TEAM-07 나가기 확인 창 (S14·S13 공용). 마지막 1명이면 팀이 없어진다고 알린다. 나가는 중에는 버튼을 끈다. */
@Composable
fun LeaveTeamDialog(leave: LeaveUiState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = TdrTheme.colors
    val type = TdrTheme.typography
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.team_leave_confirm_title), style = type.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(TdrSpacing.s2)) {
                Text(
                    stringResource(if (leave.isLast) R.string.team_leave_confirm_last else R.string.team_leave_confirm_body),
                    style = type.body,
                    color = colors.inkMuted,
                )
                leave.errorRes?.let { Text(stringResource(it), style = type.caption, color = colors.danger) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !leave.isLeaving) {
                Text(
                    stringResource(R.string.team_leave),
                    color = if (leave.isLeaving) colors.inkMuted else colors.danger,
                    style = type.subtitle,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !leave.isLeaving) {
                Text(stringResource(R.string.action_cancel), color = colors.ink, style = type.subtitle)
            }
        },
        containerColor = colors.bgSurface,
        shape = TdrShapes.lg,
    )
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun LeaveTeamDialogPreview() {
    TdrTheme { LeaveTeamDialog(LeaveUiState(showConfirm = true), onConfirm = {}, onDismiss = {}) }
}

@Preview(widthDp = 390, heightDp = 844, name = "마지막 1명 · 실패")
@Composable
private fun LeaveTeamDialogLastPreview() {
    TdrTheme {
        LeaveTeamDialog(
            LeaveUiState(showConfirm = true, isLast = true, errorRes = R.string.team_leave_error_network),
            onConfirm = {},
            onDismiss = {},
        )
    }
}
