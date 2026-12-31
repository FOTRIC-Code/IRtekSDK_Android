package com.fotric.cardinal.uvc

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fotric.cardinal.uvc.ui.theme.FaintText

/**
 * Home 预览层（全屏沉浸，对齐设计稿）：
 * 黑底铺满，预览位图撑满；未连接 / 未授权时由 Home 叠加引导空状态。
 */
@Composable
internal fun PreviewLayer(
    bitmap: Bitmap?,
    isAcoustic: Boolean,
    centerTemp: Float?,
    isStreaming: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            UVCPreviewSurface(
                modifier = Modifier.fillMaxSize(),
                bitmap = bitmap,
                centerTemp = if (isAcoustic) null else centerTemp,
                applyThermalOrientation = !isAcoustic
            )
        } else if (isStreaming) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.White.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = rememberVectorPainter(Icons.Filled.PlayArrow),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = appStringsOf(AppLanguage.English).previewWaiting,
                    style = MaterialTheme.typography.bodySmall,
                    color = FaintText,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }
}

/**
 * 预览空状态（未连接）：图标 + 引导按钮，悬浮在黑色预览区上。
 */
@Composable
internal fun PreviewEmptyConnect(
    strings: AppStrings,
    accent: Color,
    onConnect: () -> Unit,
    onOpenDevicePage: () -> Unit,
    modifier: Modifier = Modifier
) {
    PreviewEmptyLayout(
        iconResId = R.drawable.ic_link,
        title = strings.previewNeedConnect,
        hint = strings.emptyConnectHint,
        accent = accent,
        primaryLabel = strings.connect,
        onPrimary = onConnect,
        secondaryLabel = strings.viewDevicePage,
        onSecondary = onOpenDevicePage,
        modifier = modifier
    )
}

/**
 * 预览空状态（未授权 USB）：说明 + 请求权限按钮。
 */
@Composable
internal fun PreviewEmptyUnauthorized(
    strings: AppStrings,
    accent: Color,
    permissionDeniedHint: Boolean,
    onRequestPermission: () -> Unit,
    onEnterDevicePage: () -> Unit,
    modifier: Modifier = Modifier
) {
    PreviewEmptyLayout(
        iconResId = R.drawable.ic_link,
        title = strings.requestUsbPermissionTitle,
        hint = strings.requestUsbPermissionHint,
        extraHint = if (permissionDeniedHint) strings.requestUsbPermissionDeniedHint else null,
        accent = accent,
        primaryLabel = strings.requestUsbPermissionButton,
        onPrimary = onRequestPermission,
        secondaryLabel = strings.useDevice,
        onSecondary = onEnterDevicePage,
        modifier = modifier
    )
}

@Composable
private fun PreviewEmptyLayout(
    iconResId: Int,
    title: String,
    hint: String,
    accent: Color,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
    extraHint: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconResId),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(34.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.padding(top = 18.dp)
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.padding(top = 8.dp)
        )
        if (extraHint != null) {
            Text(
                text = extraHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Button(
            onClick = onPrimary,
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp)
        ) { Text(primaryLabel, style = MaterialTheme.typography.labelLarge) }
        OutlinedButton(
            onClick = onSecondary,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = accent,
                containerColor = Color.Transparent
            ),
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.5f)),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        ) { Text(secondaryLabel, style = MaterialTheme.typography.labelLarge) }
    }
}

/**
 * 帧信息条（预览底部悬浮玻璃条）：错误行 + 帧文本。
 */
@Composable
internal fun FrameInfoBar(
    streamError: String?,
    frameText: String,
    modifier: Modifier = Modifier
) {
    if (streamError == null && frameText.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        if (streamError != null) {
            Text(
                text = streamError,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFF8A80),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        if (frameText.isNotEmpty()) {
            Text(
                text = frameText,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 2,
                modifier = Modifier.padding(top = if (streamError != null) 2.dp else 0.dp)
            )
        }
    }
}
