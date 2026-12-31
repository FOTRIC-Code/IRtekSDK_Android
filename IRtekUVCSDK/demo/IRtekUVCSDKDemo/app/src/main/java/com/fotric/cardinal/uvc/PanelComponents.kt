package com.fotric.cardinal.uvc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fotric.cardinal.uvc.ui.theme.FaintText
import com.fotric.cardinal.uvc.ui.theme.FieldBg
import com.fotric.cardinal.uvc.ui.theme.LineBorder

/**
 * 统一的功能卡片：白底 + 细描边 + 16dp 圆角。
 * 标题行 = 强调色小竖条 + 标题 + 右侧 tail 文字或自定义动作。
 */
@Composable
internal fun SectionCard(
    title: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    tail: String? = null,
    modifier: Modifier = Modifier,
    headerAction: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, LineBorder),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeader(title = title, accent = accent, tail = tail, headerAction = headerAction)
            content()
        }
    }
}

/** 卡片标题行：强调色竖条 + 标题 + 右侧辅助文字或动作。 */
@Composable
internal fun SectionHeader(
    title: String,
    accent: Color,
    tail: String? = null,
    headerAction: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 15.dp)
                .background(accent, RoundedCornerShape(2.dp))
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (headerAction != null) {
            headerAction(this)
        } else if (tail != null) {
            Text(
                text = tail,
                style = MaterialTheme.typography.bodySmall,
                color = FaintText,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
                maxLines = 1
            )
        }
    }
}

/** 卡片内的小节标签（如「成像 · IMAGE」）。 */
@Composable
internal fun SubSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = FaintText,
        modifier = modifier
    )
}

/** 「获取 / 设置」紧凑按钮组。 */
@Composable
internal fun GetSetButtons(
    onGet: () -> Unit,
    onSet: () -> Unit,
    getLabel: String,
    setLabel: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            onClick = onGet,
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = getLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 13.dp)
                    .padding(vertical = 8.dp)
            )
        }
        Surface(
            onClick = onSet,
            shape = MaterialTheme.shapes.small,
            color = accent
        ) {
            Text(
                text = setLabel,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier
                    .padding(horizontal = 13.dp)
                    .padding(vertical = 8.dp)
            )
        }
    }
}

/** 输入框风格的下拉选择（取值展示 + 展开菜单）。 */
@Composable
internal fun <T> FieldDropdown(
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedText = options.firstOrNull { it.first == selectedValue }?.second
        ?: selectedValue.toString()
    Box(modifier = modifier) {
        Surface(
            onClick = { if (enabled) expanded = true },
            enabled = enabled,
            shape = RoundedCornerShape(11.dp),
            color = FieldBg,
            border = BorderStroke(1.5.dp, LineBorder.copy(alpha = if (enabled) 1f else 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else FaintText,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = FaintText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        onSelected(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * 「获取 / 选择 / 设置」三合一的设备设置行。
 * 名称一行，下方为 下拉选择 + 获取/设置 紧凑按钮。
 */
@Composable
internal fun <T> DeviceSettingRow(
    title: String,
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelected: (T) -> Unit,
    onGet: () -> Unit,
    onSet: () -> Unit,
    getLabel: String,
    setLabel: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FieldDropdown(
                options = options,
                selectedValue = selectedValue,
                onSelected = onSelected,
                modifier = Modifier.weight(1f)
            )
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

/** 主屏底部 Dock 的圆形按钮（main 为主预览钮，尺寸更大并填充强调色）。 */
@Composable
internal fun DockButton(
    label: String,
    iconResId: Int,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    main: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    val container = when {
        main -> accent
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = container.copy(alpha = if (enabled || main) 1f else 0.45f),
            modifier = Modifier.size(if (main) 54.dp else 42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(iconResId),
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(if (main) 24.dp else 20.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (main) accent else FaintText
        )
    }
}
