package com.fotric.cardinal.uvc

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fotric.cardinal.uvc.ui.theme.FaintText

/**
 * 日志页（Dock「日志」进入）：
 * 接口一键测试 + 运行结果（暗色控制台风格，等宽字体，支持选择复制）。
 */
@Composable
internal fun LogScreen(
    state: UvcUiState,
    strings: AppStrings,
    accent: Color,
    onRunBatchTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionCard(
            title = strings.apiTest,
            accent = accent,
            tail = strings.runBatchHint
        ) {
            Button(
                onClick = onRunBatchTest,
                enabled = state.currentDevice != null && !state.isBatchTesting,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (state.isBatchTesting) strings.testing else strings.startBatchTest,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
        SectionCard(
            title = strings.runResult,
            accent = accent,
            modifier = Modifier.weight(1f),
            headerAction = {
                TextButton(
                    onClick = { state.apiResultText = "" },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        strings.clear,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                }
            }
        ) {
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .background(Color(0xFF12151F), MaterialTheme.shapes.medium)
                        .padding(13.dp)
                ) {
                    Text(
                        text = state.apiResultText.ifEmpty { strings.resultPlaceholder },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 20.sp
                        ),
                        color = Color(0xFFC7CBD8)
                    )
                }
            }
            Text(
                text = strings.logCopyHint,
                style = MaterialTheme.typography.bodySmall,
                color = FaintText
            )
        }
    }
}
