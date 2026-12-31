package com.fotric.cardinal.uvc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fotric.holley.uvc.AcousticDbScale
import com.fotric.holley.uvc.AcousticFocusMode
import com.fotric.holley.uvc.DeviceType
import com.fotric.holley.uvc.UVCDeviceInfo
import com.fotric.holley.uvc.UVCManager
import java.util.Locale

internal const val ACOUSTIC_MODE_MONO: Byte = 1
internal const val ACOUSTIC_MODE_MULTI: Byte = 2
internal const val ACOUSTIC_MODE_FIXED: Byte = 3
internal const val ACOUSTIC_MODE_HOLO: Byte = 4

private const val ACOUSTIC_SCALE_MAX = 1000f
private const val ACOUSTIC_SCALE_MIN = -100f

// 设备类型以 SDK 登录时的识别结果为准，不再按 VID/PID 推断。
internal fun UVCDeviceInfo.isAcousticDevice(): Boolean =
    UVCManager.getDeviceType(this).getOrNull() == DeviceType.ACOUSTIC

internal fun normalizedAcousticMode(mode: Byte): Byte = when (mode) {
    ACOUSTIC_MODE_MULTI, ACOUSTIC_MODE_FIXED, ACOUSTIC_MODE_HOLO -> mode
    else -> ACOUSTIC_MODE_MONO
}

internal fun defaultAcousticScale(): AcousticDbScale = AcousticDbScale(
    ACOUSTIC_MODE_MONO,
    ACOUSTIC_SCALE_MAX,
    ACOUSTIC_SCALE_MIN,
    0.toByte(),
    0.1f,
    3.2f,
    3,
    ACOUSTIC_SCALE_MIN
)

internal fun defaultAcousticFocusMode(): AcousticFocusMode = AcousticFocusMode(
    enabled = 0.toByte(),
    scope = 0.5f
)

internal fun acousticScaleFromFields(
    mode: Byte,
    fixedSpan: Boolean,
    spanText: String,
    sensitivityText: String,
    sourceSizeText: String,
    limitText: String,
    maxText: String,
    minText: String
): AcousticDbScale? {
    val span = spanText.toFloatOrNull() ?: return null
    val sensitivity = sensitivityText.toFloatOrNull() ?: return null
    val sourceSize = sourceSizeText.toIntOrNull() ?: return null
    val limit = limitText.toFloatOrNull() ?: return null
    val max = if (mode == ACOUSTIC_MODE_FIXED) maxText.toFloatOrNull() ?: return null else ACOUSTIC_SCALE_MAX
    val min = if (mode == ACOUSTIC_MODE_FIXED) minText.toFloatOrNull() ?: return null else ACOUSTIC_SCALE_MIN
    if (mode == ACOUSTIC_MODE_FIXED &&
        (max !in ACOUSTIC_SCALE_MIN..ACOUSTIC_SCALE_MAX ||
            min !in ACOUSTIC_SCALE_MIN..ACOUSTIC_SCALE_MAX ||
            min >= max)
    ) {
        return null
    }
    return AcousticDbScale(
        mode,
        max,
        min,
        if (mode == ACOUSTIC_MODE_HOLO && fixedSpan) 1.toByte() else 0.toByte(),
        span,
        sensitivity,
        sourceSize,
        limit
    )
}

internal fun acousticFocusModeFromFields(enabled: Boolean, scopeText: String): AcousticFocusMode? {
    val scope = scopeText.toFloatOrNull() ?: return null
    if (scope.isNaN() || scope !in 0.1f..1.0f) return null
    return AcousticFocusMode(
        enabled = if (enabled) 1.toByte() else 0.toByte(),
        scope = scope
    )
}

internal fun formatAcousticFloat(value: Float): String {
    val text = String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    return text.ifEmpty { "0" }
}

internal data class AcousticFreqRange(val minHz: Float, val maxHz: Float)

internal fun acousticFreqFromKhz(minText: String, maxText: String): AcousticFreqRange? {
    val minKhz = minText.toFloatOrNull() ?: return null
    val maxKhz = maxText.toFloatOrNull() ?: return null
    if (minKhz !in 0.001f..1000f || maxKhz !in 0.001f..1000f || minKhz >= maxKhz) return null
    return AcousticFreqRange(minKhz * 1000f, maxKhz * 1000f)
}

internal fun formatAcousticKhz(hz: Float): String = formatAcousticFloat(hz / 1000f)

internal fun describeAcousticFreq(range: AcousticFreqRange): String =
    "min=${formatAcousticKhz(range.minHz)} kHz (${formatAcousticFloat(range.minHz)} Hz), " +
        "max=${formatAcousticKhz(range.maxHz)} kHz (${formatAcousticFloat(range.maxHz)} Hz)"

internal fun describeAcousticScale(scale: AcousticDbScale): String =
    "mode=${scale.mode}, max=${scale.max}, min=${scale.min}, fixedSpan=${scale.fixedSpan}, " +
        "span=${scale.span}, sensitivity=${scale.sensitivity}, sourceSize=${scale.sourceSize}, " +
        "limit=${scale.limit}"

internal fun describeAcousticFocusMode(focusMode: AcousticFocusMode): String =
    "enabled=${focusMode.enabled}, scope=${formatAcousticFloat(focusMode.scope)}"

/** 频率范围区块（声像卡内）。 */
@Composable
internal fun AcousticFreqPanel(
    strings: AppStrings,
    accent: Color,
    minText: String,
    onMinTextChange: (String) -> Unit,
    maxText: String,
    onMaxTextChange: (String) -> Unit,
    onGet: () -> Unit,
    onSet: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.acousticFreq,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            GetSetButtons(
                onGet = onGet,
                onSet = onSet,
                getLabel = strings.get,
                setLabel = strings.set,
                accent = accent
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AcousticNumberField(
                title = strings.acousticFreqMin,
                value = minText,
                onValueChange = onMinTextChange,
                accent = accent,
                modifier = Modifier.weight(1f)
            )
            AcousticNumberField(
                title = strings.acousticFreqMax,
                value = maxText,
                onValueChange = onMaxTextChange,
                accent = accent,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** 声像模式区块（含声源/声宽/成像字段 + 获取全部/应用全部 + 恢复默认）。 */
@Composable
internal fun AcousticScalePanel(
    strings: AppStrings,
    accent: Color,
    mode: Byte,
    onModeChange: (Byte) -> Unit,
    fixedSpan: Boolean,
    onFixedSpanChange: (Boolean) -> Unit,
    spanText: String,
    onSpanTextChange: (String) -> Unit,
    sensitivityText: String,
    onSensitivityTextChange: (String) -> Unit,
    sourceSizeText: String,
    onSourceSizeTextChange: (String) -> Unit,
    limitText: String,
    onLimitTextChange: (String) -> Unit,
    maxText: String,
    onMaxTextChange: (String) -> Unit,
    minText: String,
    onMinTextChange: (String) -> Unit,
    focusEnabled: Boolean,
    onFocusEnabledChange: (Boolean) -> Unit,
    focusScopeText: String,
    onFocusScopeTextChange: (String) -> Unit,
    splOnly: Boolean,
    onSplOnlyChange: (Boolean) -> Unit,
    onGet: () -> Unit,
    onSet: () -> Unit,
    onRestore: () -> Unit,
    getLabel: String = "Get",
    setLabel: String = "Set"
) {
    val holo = mode == ACOUSTIC_MODE_HOLO
    val fixed = mode == ACOUSTIC_MODE_FIXED
    val source = mode == ACOUSTIC_MODE_MONO || mode == ACOUSTIC_MODE_MULTI
    val modeOptions = listOf(
        ACOUSTIC_MODE_MONO to strings.acousticModeMono,
        ACOUSTIC_MODE_MULTI to strings.acousticModeMulti,
        ACOUSTIC_MODE_FIXED to strings.acousticModeFixed,
        ACOUSTIC_MODE_HOLO to strings.acousticModeHolo
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AcousticChoiceRow(
            title = strings.acousticScale,
            options = modeOptions,
            selectedValue = mode,
            onSelected = onModeChange,
            accent = accent
        )
        if (source) {
            SubSectionLabel(strings.acousticSourceSection)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AcousticNumberField(strings.acousticSensitivity, sensitivityText, onSensitivityTextChange, accent, Modifier.weight(1f))
                AcousticNumberField(strings.acousticSourceSize, sourceSizeText, onSourceSizeTextChange, accent, Modifier.weight(1f))
            }
        }
        if (fixed) {
            SubSectionLabel(strings.acousticDbSection)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AcousticNumberField(strings.acousticDbMax, maxText, onMaxTextChange, accent, Modifier.weight(1f))
                AcousticNumberField(strings.acousticDbMin, minText, onMinTextChange, accent, Modifier.weight(1f))
            }
        }
        if (holo) {
            AcousticSwitchRow(strings.acousticFixedSpan, fixedSpan, onFixedSpanChange)
            if (fixedSpan) {
                AcousticNumberField(strings.acousticSpan, spanText, onSpanTextChange, accent)
            }
        }
        SubSectionLabel(strings.acousticImaging)
        AcousticNumberField(strings.acousticLimit, limitText, onLimitTextChange, accent)
        AcousticSwitchRow(strings.acousticFocus, focusEnabled, onFocusEnabledChange, accent)
        if (focusEnabled) {
            AcousticNumberField(strings.acousticFocusScope, focusScopeText, onFocusScopeTextChange, accent)
        }
        AcousticSwitchRow(strings.acousticSplOnly, splOnly, onSplOnlyChange, accent)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onRestore,
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = strings.acousticRestore,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
            GetSetButtons(
                onGet = onGet,
                onSet = onSet,
                getLabel = getLabel,
                setLabel = setLabel,
                accent = accent
            )
        }
    }
}

/** 下拉选择行（标题 + 输入框风格下拉）。 */
@Composable
internal fun <T> AcousticChoiceRow(
    title: String,
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelected: (T) -> Unit,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        FieldDropdown(
            options = options,
            selectedValue = selectedValue,
            onSelected = onSelected
        )
    }
}

/** 数值输入框：细描边 + 顶部小标签 + 等宽字体数值。 */
@Composable
internal fun AcousticNumberField(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(title) },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedLabelColor = accent,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun AcousticSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent)
        )
    }
}
