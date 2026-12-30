package com.zenkit.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.domain.ProgressCalculator
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.domain.ShelfBook
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.domain.ThemeMode
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes

private val coverPalettes = listOf(
    Color(0xFF2E7D6B) to Color(0xFF3F937F),
    Color(0xFF3A5E8C) to Color(0xFF4F79AA),
    Color(0xFF8A5A3C) to Color(0xFFAA7653),
    Color(0xFF6B4C8A) to Color(0xFF8463A6),
    Color(0xFF9A4A55) to Color(0xFFB5606B),
    Color(0xFF4A6B3C) to Color(0xFF5F8650),
)

@Composable
fun CoverPlaceholder(
    title: String,
    modifier: Modifier = Modifier,
    width: Dp = 56.dp,
    height: Dp = 76.dp,
    fontSize: Int = 22,
) {
    val index = ((title.hashCode() % coverPalettes.size) + coverPalettes.size) % coverPalettes.size
    val (start, end) = coverPalettes[index]
    val initial = title.trim().firstOrNull()?.toString() ?: "书"
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(ReaderShapes.Cover)
            .background(Brush.linearGradient(listOf(start, end))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
    state: ShelfUiState,
    snackbarHostState: SnackbarHostState,
    onImport: () -> Unit,
    onOpenBook: (Long) -> Unit,
    onDeleteBook: (Long) -> Unit,
    onSort: (ShelfSort) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onFontSize: (ReaderFontSize) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ShelfBook?>(null) }

    Scaffold(
        containerColor = palette.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.background,
                    titleContentColor = palette.text,
                    actionIconContentColor = palette.text,
                ),
                title = {
                    Column {
                        Text(
                            text = "书架",
                            style = androidx.compose.material3.MaterialTheme.typography.headlineLarge,
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            ReaderIcon(ReaderIconKind.Sort, contentDescription = "排序")
                        }
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                        ) {
                            ShelfSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(sort.label) },
                                    trailingIcon = if (sort == state.settings.shelfSort) {
                                        {
                                            ReaderIcon(
                                                ReaderIconKind.Check,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                size = 18.dp,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        sortMenuOpen = false
                                        onSort(sort)
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showSettings = true }) {
                        ReaderIcon(ReaderIconKind.Settings, contentDescription = "设置")
                    }
                    IconButton(onClick = onImport, enabled = !state.importing) {
                        ReaderIcon(ReaderIconKind.Plus, contentDescription = "导入 TXT")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.importing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    color = palette.accent,
                    trackColor = palette.surfaceAlt,
                )
            }
            if (state.books.isEmpty()) {
                EmptyShelf(onImport = onImport, importing = state.importing)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    state.recentBook?.let { recent ->
                        item(key = "recent_header") {
                            SectionLabel("继续阅读")
                        }
                        item(key = "recent_card") {
                            RecentCard(book = recent, onClick = { onOpenBook(recent.book.id) })
                        }
                    }
                    item(key = "all_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SectionLabel("全部书籍")
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${state.books.size} 本 · 按${state.settings.shelfSort.label}",
                                color = palette.muted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    items(state.books, key = { it.book.id }) { book ->
                        BookRow(
                            book = book,
                            onClick = { onOpenBook(book.book.id) },
                            onDelete = { pendingDelete = book },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = palette.surface,
            titleContentColor = palette.text,
            textContentColor = palette.text,
            title = { Text("删除书籍") },
            text = {
                Text("确定删除《${target.book.title}》吗？阅读进度和书签会一并移除，本机正文文件也会被删除。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDeleteBook(target.book.id)
                    },
                ) {
                    Text("删除", color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = palette.muted)
                }
            },
        )
    }

    if (showSettings) {
        SettingsDialog(
            state = state,
            onThemeMode = onThemeMode,
            onFontSize = onFontSize,
            onSort = onSort,
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val palette = LocalReaderPalette.current
    Text(
        text = text,
        color = palette.text,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun EmptyShelf(onImport: () -> Unit, importing: Boolean) {
    val palette = LocalReaderPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(palette.surface),
            contentAlignment = Alignment.Center,
        ) {
            ReaderIcon(ReaderIconKind.Book, contentDescription = null, tint = palette.accent, size = 38.dp)
        }
        Spacer(Modifier.height(18.dp))
        Text(text = "书架还是空的", color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "从本机选择 TXT 小说导入即可离线阅读，\n支持 UTF-8 / GBK / GB18030 等常见编码。",
            color = palette.muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onImport,
            enabled = !importing,
            shape = ReaderShapes.Pill,
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
        ) {
            Text(if (importing) "正在导入…" else "导入 TXT", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RecentCard(book: ShelfBook, onClick: () -> Unit) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ReaderShapes.Panel)
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverPlaceholder(title = book.book.title, width = 52.dp, height = 70.dp, fontSize = 20)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.book.title,
                color = palette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = book.progress?.locator?.excerpt?.takeIf { it.isNotBlank() } ?: book.book.let { metaLine(it.author, it.format.label) },
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { book.percent.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(ReaderShapes.Pill),
                color = palette.accent,
                trackColor = palette.surfaceAlt,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "上次读到第 ${book.chapterIndex + 1} / ${book.book.chapterCount} 章 · ${ProgressCalculator.percentLabel(book.percent)}",
                color = palette.muted,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.width(8.dp))
        ReaderIcon(ReaderIconKind.ChevronRight, contentDescription = null, tint = palette.muted, size = 20.dp)
    }
}

@Composable
private fun BookRow(book: ShelfBook, onClick: () -> Unit, onDelete: () -> Unit) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ReaderShapes.Control)
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverPlaceholder(title = book.book.title)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.book.title,
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = metaLine(book.book.author, book.book.format.label, book.book.encoding),
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { book.percent.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(ReaderShapes.Pill),
                color = palette.accent,
                trackColor = palette.surfaceAlt,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = "第 ${book.chapterIndex + 1} / ${book.book.chapterCount} 章 · ${ProgressCalculator.percentLabel(book.percent)}",
                color = palette.muted,
                fontSize = 11.sp,
            )
        }
        IconButton(onClick = onDelete) {
            ReaderIcon(ReaderIconKind.Trash, contentDescription = "删除《${book.book.title}》", tint = palette.muted, size = 19.dp)
        }
    }
}

private fun metaLine(vararg parts: String?): String =
    parts.filterNot { it.isNullOrBlank() }.joinToString(" · ").ifEmpty { "未知作者" }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsDialog(
    state: ShelfUiState,
    onThemeMode: (ThemeMode) -> Unit,
    onFontSize: (ReaderFontSize) -> Unit,
    onSort: (ShelfSort) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("阅读设置") },
        text = {
            Column(modifier = Modifier.heightIn(max = 460.dp)) {
                SettingLabel("主题")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        ChoiceChip(
                            label = mode.label,
                            selected = state.settings.themeMode == mode,
                            onClick = { onThemeMode(mode) },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                SettingLabel("正文字号")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderFontSize.entries.forEach { size ->
                        ChoiceChip(
                            label = size.label,
                            selected = state.settings.fontSize == size,
                            onClick = { onFontSize(size) },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                SettingLabel("书架排序")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShelfSort.entries.forEach { sort ->
                        ChoiceChip(
                            label = sort.label,
                            selected = state.settings.shelfSort == sort,
                            onClick = { onSort(sort) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun SettingLabel(text: String) {
    val palette = LocalReaderPalette.current
    Text(
        text = text,
        color = palette.muted,
        fontSize = 12.sp,
        modifier = Modifier.padding(bottom = 6.dp),
    )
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
