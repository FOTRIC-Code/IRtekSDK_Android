package com.fotric.cardinal.uvc.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val DemoLightColorScheme = lightColorScheme(
    primary = IndigoBlue,
    onPrimary = Color.White,
    primaryContainer = IndigoSoft,
    onPrimaryContainer = IndigoDeep,
    secondary = GreyText,
    background = CloudBg,
    onBackground = InkText,
    surface = CardSurface,
    onSurface = InkText,
    surfaceVariant = Color(0xFFEEF0F6),
    onSurfaceVariant = GreyText,
    outline = LineBorder,
    error = DangerRed,
    onError = Color.White
)

/** 设计稿统一圆角：按钮/输入框 10-12dp，卡片 16dp，大容器 24dp。 */
private val DemoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * 固定浅色主题（浅色现代简洁风）。
 * 不再使用动态取色，保证与设计稿一致；
 * 声像设备的青色点缀不进主题，由界面按设备类型取 [AcousticCyan]。
 */
@Composable
fun UVCAndroidSdkDemoTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DemoLightColorScheme,
        shapes = DemoShapes,
        typography = Typography,
        content = content
    )
}
