package com.zenkit.reader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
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
import com.zenkit.reader.ui.theme.readerPaperColors

/** 书架设置页与阅读页排版抽屉共用的设置卡片；任何选项变化都通过 [onSettingsChange] 持久化并即时生效。 */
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
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ReaderCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
            SectionHeader(title = "主题与背景", subtitle = "浅色与深色使用同一套层次与对比规则")
            Spacer(Modifier.height(12.dp))
            FieldLabel("主题")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    ReaderOptionChip(
                        label = mode.label,
                        selected = settings.themeMode == mode,
                        onClick = { onSettingsChange(settings.copy(themeMode = mode)) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("阅读背景")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReaderBackground.entries.forEach { background ->
                    val selected = settings.background == background
                    ReaderOptionChip(
                        label = background.label,
                        selected = selected,
                        onClick = { onSettingsChange(settings.copy(background = background)) },
                        leading = {
                            val preview = readerPaperColors(background, palette.isDark)
                            Spacer(
                                Modifier
                                    .size(12.dp)
                                    .clip(ReaderShapes.Pill)
                                    .background(preview.background)
                                    .border(1.dp, palette.outline, ReaderShapes.Pill),
                            )
                        },
                    )
                }
            }
        }

        ReaderCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
            SectionHeader(title = "文字排版", subtitle = "调整后立即重新分页，阅读页实时生效")
            Spacer(Modifier.height(12.dp))
            TypographyPreview(settings = settings)
            Spacer(Modifier.height(14.dp))
            FieldLabel("正文字号")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReaderFontSize.entries.forEach { size ->
                    ReaderOptionChip(
                        label = size.label,
                        selected = settings.fontSize == size,
                        onClick = { onSettingsChange(settings.copy(fontSize = size)) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("行距")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReaderLineSpacing.entries.forEach { spacing ->
                    ReaderOptionChip(
                        label = spacing.label,
                        selected = settings.lineSpacing == spacing,
                        onClick = { onSettingsChange(settings.copy(lineSpacing = spacing)) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("段间距")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReaderParagraphSpacing.entries.forEach { spacing ->
                    ReaderOptionChip(
                        label = spacing.label,
                        selected = settings.paragraphSpacing == spacing,
                        onClick = { onSettingsChange(settings.copy(paragraphSpacing = spacing)) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("页边距")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReaderMargin.entries.forEach { margin ->
                    ReaderOptionChip(
                        label = margin.label,
                        selected = settings.margin == margin,
                        onClick = { onSettingsChange(settings.copy(margin = margin)) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "首行缩进",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "居中对齐、标题与 EPUB 显式缩进不受此开关影响",
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                ReaderSwitch(
                    checked = settings.firstLineIndent,
                    onCheckedChange = { enabled ->
                        onSettingsChange(settings.copy(firstLineIndent = enabled))
                    },
                )
            }
        }

        ReaderCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
            SectionHeader(title = "字体", subtitle = "内置通用字体，也可导入本机 TTF / OTF 字体")
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReaderFontFamily.entries.forEach { family ->
                    ReaderOptionChip(
                        label = family.label,
                        selected = settings.customFontId == null && settings.fontFamily == family,
                        onClick = { onSettingsChange(settings.copy(fontFamily = family, customFontId = null)) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            customFonts.forEach { font ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReaderOptionChip(
                        label = font.name,
                        selected = settings.customFontId == font.id,
                        onClick = { onSettingsChange(settings.copy(customFontId = font.id)) },
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { pendingDeleteFont = font },
                        modifier = Modifier.size(36.dp),
                    ) {
                        ReaderIcon(
                            kind = ReaderIconKind.Trash,
                            contentDescription = "删除字体 ${font.name}",
                            tint = palette.muted,
                            size = 17.dp,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onImportFont,
                    enabled = !importingFont,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                ) {
                    ReaderIcon(
                        kind = ReaderIconKind.Plus,
                        contentDescription = null,
                        tint = if (importingFont) palette.muted else palette.accent,
                        size = 16.dp,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (importingFont) "正在导入字体…" else "导入字体文件",
                        color = if (importingFont) palette.muted else palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (customFonts.isEmpty()) {
                Text(
                    text = "尚未导入字体文件（支持 TTF / OTF，最大 20 MB）",
                    color = palette.muted,
                    fontSize = 12.sp,
                )
            }
        }

        if (showShelfSort) {
            ReaderCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                SectionHeader(title = "书架排序", subtitle = "仅影响书架上书籍的排列顺序")
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShelfSort.entries.forEach { sort ->
                        ReaderOptionChip(
                            label = sort.label,
                            selected = settings.shelfSort == sort,
                            onClick = { onSettingsChange(settings.copy(shelfSort = sort)) },
                        )
                    }
                }
            }
        }
    }

    pendingDeleteFont?.let { font ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFont = null },
            containerColor = palette.surface,
            shape = ReaderShapes.Panel,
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

@Composable
private fun FieldLabel(text: String) {
    val palette = LocalReaderPalette.current
    Text(
        text = text,
        color = palette.muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/** 排版预览：使用当前字号、行距、字体与纸张配色渲染示例段落。 */
@Composable
private fun TypographyPreview(settings: ReaderSettings) {
    val palette = LocalReaderPalette.current
    val paper = readerPaperColors(settings.background, palette.isDark)
    val bodySp = settings.fontSize.bodySp
    val fontFamily = when (settings.fontFamily) {
        ReaderFontFamily.DEFAULT -> FontFamily.Default
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.SANS -> FontFamily.SansSerif
        ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val previewStyle = TextStyle(
        color = paper.text,
        fontSize = bodySp.sp,
        lineHeight = (bodySp * settings.lineSpacing.multiplier).sp,
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        textIndent = if (settings.firstLineIndent) TextIndent(firstLine = (bodySp * 2).sp) else null,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ReaderShapes.Control)
            .background(paper.background)
            .border(1.dp, palette.hairline, ReaderShapes.Control)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = "阅读，是在别人的故事里，看见自己的影子。",
            style = previewStyle,
            maxLines = 3,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${settings.fontSize.label} ${bodySp}sp · 行距 ${settings.lineSpacing.label} · 段距 ${settings.paragraphSpacing.label}",
            color = paper.muted,
            fontSize = 11.sp,
        )
    }
}
