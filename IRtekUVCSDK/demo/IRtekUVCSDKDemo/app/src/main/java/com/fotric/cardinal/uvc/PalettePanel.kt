package com.fotric.cardinal.uvc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fotric.cardinal.uvc.ui.theme.FaintText
import com.fotric.cardinal.uvc.ui.theme.FieldBg
import com.fotric.cardinal.uvc.ui.theme.GreyText

/**
 * 调色板快切条（主屏底部滑出）：
 * 横滑色卡单选 + 反转开关（声像另有混合比例滑杆）+ 应用到设备。
 */
@Composable
internal fun PaletteSheetContent(
    state: UvcUiState,
    strings: AppStrings,
    accent: Color,
    onGetPalette: () -> Unit,
    onSetPalette: () -> Unit
) {
    val paletteOptions = if (state.isAcoustic) state.acousticPaletteOptions else state.paletteOptions
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = strings.palette,
            style = MaterialTheme.typography.titleMedium
        )
        // 横滑色卡
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(paletteOptions, key = { it.first }) { (refNo, label) ->
                PaletteChip(
                    label = label,
                    selected = state.selectedPaletteRefNo == refNo,
                    accent = accent,
                    onClick = { state.selectedPaletteRefNo = refNo }
                )
            }
        }
        // 反转 + 声像混合比例
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.isAcoustic) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${strings.paletteBlend} ${state.paletteAlpha}",
                        style = MaterialTheme.typography.labelMedium,
                        color = GreyText
                    )
                    Slider(
                        value = state.paletteAlpha.toFloat(),
                        onValueChange = { state.paletteAlpha = it.toInt() },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(activeTrackColor = accent, thumbColor = accent),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            } else {
                Text(
                    text = strings.invertPalette,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = state.paletteInverted,
                    onCheckedChange = { state.paletteInverted = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = accent)
                )
            }
        }
        Text(
            text = strings.paletteHint,
            style = MaterialTheme.typography.bodySmall,
            color = FaintText
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostSmallButton(
                label = strings.get,
                accent = accent,
                onClick = onGetPalette,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onSetPalette,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier.weight(1f)
            ) { Text(strings.applyToDevice, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** 横滑色卡。 */
@Composable
private fun PaletteChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .width(88.dp)
            .background(
                if (selected) accent.copy(alpha = 0.12f) else FieldBg,
                shape
            )
            .border(
                BorderStroke(
                    width = if (selected) 2.dp else 1.5.dp,
                    color = if (selected) accent else MaterialTheme.colorScheme.outline
                ),
                shape
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
