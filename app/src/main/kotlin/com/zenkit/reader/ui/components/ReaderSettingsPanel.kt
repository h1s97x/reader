package com.zenkit.reader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.domain.ReaderBackground
import com.zenkit.reader.domain.ReaderFontFamily
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.domain.ReaderLineSpacing
import com.zenkit.reader.domain.ReaderMargin
import com.zenkit.reader.domain.ReaderParagraphSpacing
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.domain.ThemeMode
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes

/** 书架设置弹窗与阅读页排版弹窗共用的设置面板；任何选项变化都通过 [onSettingsChange] 持久化并即时生效。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderSettingsContent(
    settings: ReaderSettings,
    onSettingsChange: (ReaderSettings) -> Unit,
    showShelfSort: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        SettingSection("主题") {
            ThemeMode.entries.forEach { mode ->
                ChoiceChip(
                    label = mode.label,
                    selected = settings.themeMode == mode,
                    onClick = { onSettingsChange(settings.copy(themeMode = mode)) },
                )
            }
        }
        SettingSection("阅读背景") {
            ReaderBackground.entries.forEach { background ->
                ChoiceChip(
                    label = background.label,
                    selected = settings.background == background,
                    onClick = { onSettingsChange(settings.copy(background = background)) },
                )
            }
        }
        SettingSection("正文字号") {
            ReaderFontSize.entries.forEach { size ->
                ChoiceChip(
                    label = size.label,
                    selected = settings.fontSize == size,
                    onClick = { onSettingsChange(settings.copy(fontSize = size)) },
                )
            }
        }
        SettingSection("行距") {
            ReaderLineSpacing.entries.forEach { spacing ->
                ChoiceChip(
                    label = spacing.label,
                    selected = settings.lineSpacing == spacing,
                    onClick = { onSettingsChange(settings.copy(lineSpacing = spacing)) },
                )
            }
        }
        SettingSection("段间距") {
            ReaderParagraphSpacing.entries.forEach { spacing ->
                ChoiceChip(
                    label = spacing.label,
                    selected = settings.paragraphSpacing == spacing,
                    onClick = { onSettingsChange(settings.copy(paragraphSpacing = spacing)) },
                )
            }
        }
        SettingSection("字体") {
            ReaderFontFamily.entries.forEach { family ->
                ChoiceChip(
                    label = family.label,
                    selected = settings.fontFamily == family,
                    onClick = { onSettingsChange(settings.copy(fontFamily = family)) },
                )
            }
        }
        SettingSection("页边距") {
            ReaderMargin.entries.forEach { margin ->
                ChoiceChip(
                    label = margin.label,
                    selected = settings.margin == margin,
                    onClick = { onSettingsChange(settings.copy(margin = margin)) },
                )
            }
        }
        SettingSection("首行缩进") {
            ChoiceChip(
                label = "开启",
                selected = settings.firstLineIndent,
                onClick = { onSettingsChange(settings.copy(firstLineIndent = true)) },
            )
            ChoiceChip(
                label = "关闭",
                selected = !settings.firstLineIndent,
                onClick = { onSettingsChange(settings.copy(firstLineIndent = false)) },
            )
        }
        if (showShelfSort) {
            SettingSection("书架排序", spacingBottom = 0.dp) {
                ShelfSort.entries.forEach { sort ->
                    ChoiceChip(
                        label = sort.label,
                        selected = settings.shelfSort == sort,
                        onClick = { onSettingsChange(settings.copy(shelfSort = sort)) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingSection(
    label: String,
    spacingBottom: Dp = 14.dp,
    content: @Composable () -> Unit,
) {
    val palette = LocalReaderPalette.current
    Text(
        text = label,
        color = palette.muted,
        fontSize = 12.sp,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
    }
    if (spacingBottom > 0.dp) Spacer(Modifier.height(spacingBottom))
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalReaderPalette.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        shape = ReaderShapes.Pill,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = palette.surfaceAlt,
            labelColor = palette.text,
            selectedContainerColor = palette.accentSoft,
            selectedLabelColor = palette.onAccentSoft,
        ),
        border = null,
    )
}
