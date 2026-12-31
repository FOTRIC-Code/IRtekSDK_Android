package com.fotric.cardinal.uvc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal const val GAIN_FIXED: Byte = 1
internal const val GAIN_AUTO: Byte = 2
internal const val GAIN_TOUCH: Byte = 3

internal const val COLOR_T_TWB: Byte = 1
internal const val COLOR_TEMP_LINEAR: Byte = 2
internal const val COLOR_AD_LINEAR: Byte = 3

internal const val ALARM_NORMAL: Byte = 0
internal const val ALARM_BELOW: Byte = 1
internal const val ALARM_ABOVE: Byte = 2
internal const val ALARM_BETWEEN: Byte = 3
internal const val ALARM_MIX: Byte = 4
internal const val ALARM_OUTSIDE: Byte = 5

internal const val SR_NONE: Short = 0
internal const val SR_ENABLE: Short = 1

/**
 * 成像设置区块（图像卡片内）：温宽 / 颜色分布 / 超分 / 报警。
 * 顶部为 获取全部 / 应用全部。
 */
@Composable
internal fun ThermalImagingPanel(
    language: AppLanguage,
    accent: Color,
    gainMode: Byte,
    onGainModeChange: (Byte) -> Unit,
    gainMinText: String,
    onGainMinTextChange: (String) -> Unit,
    gainMaxText: String,
    onGainMaxTextChange: (String) -> Unit,
    gainFixedSpan: Boolean,
    onGainFixedSpanChange: (Boolean) -> Unit,
    gainSpanText: String,
    onGainSpanTextChange: (String) -> Unit,
    colorDist: Byte,
    onColorDistChange: (Byte) -> Unit,
    srMode: Short,
    onSrModeChange: (Short) -> Unit,
    alarmType: Byte,
    onAlarmTypeChange: (Byte) -> Unit,
    alarmCustom: Boolean,
    onAlarmCustomChange: (Boolean) -> Unit,
    alarmColorText: String,
    onAlarmColorTextChange: (String) -> Unit,
    alarmMinText: String,
    onAlarmMinTextChange: (String) -> Unit,
    alarmMaxText: String,
    onAlarmMaxTextChange: (String) -> Unit,
    onGet: () -> Unit,
    onSet: () -> Unit,
    getLabel: String = "Get",
    setLabel: String = "Set"
) {
    val chinese = language == AppLanguage.Chinese
    fun text(english: String, chineseText: String) = if (chinese) chineseText else english
    val gainModes = listOf(
        GAIN_FIXED to text("Fixed", "固定"),
        GAIN_AUTO to text("Auto", "自动"),
        GAIN_TOUCH to text("Touch", "触摸")
    )
    val colorModes = listOf(
        COLOR_T_TWB to "T_TWB",
        COLOR_TEMP_LINEAR to text("Temp linear", "温度线性"),
        COLOR_AD_LINEAR to text("AD linear", "AD 线性")
    )
    val srModes = listOf(
        SR_NONE to text("Off", "关闭"),
        SR_ENABLE to text("Super resolution", "超分")
    )
    val alarmModes = listOf(
        ALARM_NORMAL to text("Normal", "正常"),
        ALARM_BELOW to text("Below", "低于"),
        ALARM_ABOVE to text("Above", "高于"),
        ALARM_BETWEEN to text("Between", "区间内"),
        ALARM_MIX to text("Mix palette", "混合调色板"),
        ALARM_OUTSIDE to text("Outside", "区间外")
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AcousticNumberField(text("Min (°C)", "下限 (°C)"), gainMinText, onGainMinTextChange)
        AcousticNumberField(text("Max (°C)", "上限 (°C)"), gainMaxText, onGainMaxTextChange)
        AcousticChoiceRow(
            title = text("Gain mode", "温宽模式"),
            options = gainModes,
            selectedValue = gainMode,
            onSelected = onGainModeChange,
            accent = accent
        )
        AcousticSwitchRow(text("Fixed span", "固定温宽"), gainFixedSpan, onGainFixedSpanChange)
        if (gainFixedSpan) {
            AcousticNumberField(text("Span (°C)", "温宽跨度 (°C)"), gainSpanText, onGainSpanTextChange)
        }
        AcousticChoiceRow(
            title = text("Color distribution", "颜色分布"),
            options = colorModes,
            selectedValue = colorDist,
            onSelected = onColorDistChange,
            accent = accent
        )
        AcousticChoiceRow(
            title = text("Super resolution", "超分"),
            options = srModes,
            selectedValue = srMode,
            onSelected = onSrModeChange,
            accent = accent
        )
        AcousticChoiceRow(
            title = text("Alarm type", "报警类型"),
            options = alarmModes,
            selectedValue = alarmType,
            onSelected = onAlarmTypeChange,
            accent = accent
        )
        AcousticSwitchRow(text("Custom color", "自定义颜色"), alarmCustom, onAlarmCustomChange)
        if (alarmCustom) {
            AcousticNumberField(text("Color ARGB", "颜色 ARGB"), alarmColorText, onAlarmColorTextChange)
        }
        AcousticNumberField(text("Alarm min (°C)", "报警下限 (°C)"), alarmMinText, onAlarmMinTextChange)
        AcousticNumberField(text("Alarm max (°C)", "报警上限 (°C)"), alarmMaxText, onAlarmMaxTextChange)
        GetSetButtons(
            onGet = onGet,
            onSet = onSet,
            getLabel = getLabel,
            setLabel = setLabel,
            accent = accent,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
