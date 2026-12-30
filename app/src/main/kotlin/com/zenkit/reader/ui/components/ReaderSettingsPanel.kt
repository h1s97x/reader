package com.zenkit.reader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.domain.CustomFont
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
    customFonts: List<CustomFont> = emptyList(),
    importingFont: Boolean = false,
    onImportFont: () -> Unit = {},
    onDeleteFont: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalReaderPalette.current
    var pendingDeleteFont by remember { mutableStateOf<CustomFont?>(null) }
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
                    selected = settings.customFontId == null && settings.fontFamily == family,
                    onClick = { onSettingsChange(settings.copy(fontFamily = family, customFontId = null)) },
                )
            }
        }
        SettingSection("自定义字体") {
            customFonts.forEach { font ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChoiceChip(
                        label = font.name,
                        selected = settings.customFontId == font.id,
                        onClick = { onSettingsChange(settings.copy(customFontId = font.id)) },
                    )
                    IconButton(
                        onClick = { pendingDeleteFont = font },
                        modifier = Modifier.size(32.dp),
                    ) {
                        ReaderIcon(
                            kind = ReaderIconKind.Trash,
                            contentDescription = "删除字体 ${font.name}",
                            tint = palette.muted,
                            size = 16.dp,
                        )
                    }
                }
            }
            TextButton(onClick = onImportFont, enabled = !importingFont) {
                Text(
                    text = if (importingFont) "正在导入字体…" else "导入字体文件",
                    color = if (importingFont) palette.muted else palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (customFonts.isEmpty()) {
                Text(
                    text = "尚未导入字体文件（支持 TTF / OTF，最大 20 MB）",
                    color = palette.muted,
                    fontSize = 12.sp,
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

    pendingDeleteFont?.let { font ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFont = null },
            containerColor = palette.surface,
            titleContentColor = palette.text,
            textContentColor = palette.text,
            title = { Text("删除字体") },
            text = { Text("确定删除字体「${font.name}」吗？字体文件会一并删除；若正在使用，会恢复为内置字体。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteFont = null
                        onDeleteFont(font.id)
                    },
                ) {
                    Text("删除", color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFont = null }) {
                    Text("取消", color = palette.muted)
                }
            },
        )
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
