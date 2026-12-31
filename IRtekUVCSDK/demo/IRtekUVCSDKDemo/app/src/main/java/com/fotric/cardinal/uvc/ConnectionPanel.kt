package com.fotric.cardinal.uvc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fotric.cardinal.uvc.ui.theme.GreyText

/**
 * 设备页（Dock「设备」进入）：设备信息 + 版本信息 两张卡片。
 */
@Composable
internal fun DeviceScreen(
    state: UvcUiState,
    strings: AppStrings,
    accent: Color,
    onRefreshInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connected = state.currentDevice != null
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionCard(
            title = strings.deviceInfo,
            accent = accent,
            headerAction = {
                Text(
                    text = strings.refreshDeviceInfo,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onRefreshInfo() },
                    textAlign = TextAlign.End
                )
            }
        ) {
            Text(
                text = state.deviceInfo
                    ?: if (!connected) strings.deviceNotConnected
                    else strings.deviceConnectedHint,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.deviceInfo != null) MaterialTheme.colorScheme.onSurface else GreyText
            )
            InfoRow(
                label = "VID / PID",
                value = state.currentDevice?.let {
                    "${formatUsbId(it.vid)} / ${formatUsbId(it.pid)}  ${if (state.isAcoustic) strings.deviceModeAcoustic else strings.deviceModeThermal}"
                } ?: "-"
            )
        }

        SectionCard(title = strings.versionInfo, accent = accent) {
            InfoRow(label = "UVC SDK", value = state.uvcSdkVersion ?: "-")
            InfoRow(label = "FileSDK", value = state.fileSdkVersion ?: "-")
        }
    }
}

/** label-value 信息行。 */
@Composable
internal fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = GreyText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End
        )
    }
}

/** 次级小按钮（灰底描边风格）。 */
@Composable
internal fun GhostSmallButton(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) { Text(label, style = MaterialTheme.typography.labelMedium) }
}
