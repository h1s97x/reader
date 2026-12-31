package com.zenkit.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.zenkit.reader.data.GroupCreateOutcome
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookGroup
import com.zenkit.reader.domain.ProgressCalculator
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ShelfBook
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.components.ReaderSettingsContent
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
    onOpenOnlineSearch: () -> Unit,
    onOpenBook: (Long) -> Unit,
    onDeleteBook: (Long) -> Unit,
    onSettingsChange: (ReaderSettings) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectGroup: (Long?) -> Unit,
    onCreateGroup: (String, Long?, (GroupCreateOutcome) -> Unit) -> Unit,
    onDeleteGroup: (Long) -> Unit,
    onSetBookGroup: (Long, Long, Boolean) -> Unit,
    onImportFont: () -> Unit,
    onDeleteFont: (Long) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showGroupManage by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ShelfBook?>(null) }
    var assignTarget by remember { mutableStateOf<ShelfBook?>(null) }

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
                    IconButton(onClick = onOpenOnlineSearch) {
                        ReaderIcon(ReaderIconKind.Globe, contentDescription = "在线搜索")
                    }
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
                                        onSettingsChange(state.settings.copy(shelfSort = sort))
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showSettings = true }) {
                        ReaderIcon(ReaderIconKind.Settings, contentDescription = "设置")
                    }
                    IconButton(onClick = onImport, enabled = !state.importing) {
                        ReaderIcon(ReaderIconKind.Plus, contentDescription = "导入书籍")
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
            if (state.books.isEmpty() && !state.filtering) {
                EmptyShelf(onImport = onImport, importing = state.importing, onOnlineSearch = onOpenOnlineSearch)
            } else {
                ShelfSearchField(query = state.query, onQueryChange = onQueryChange)
                GroupFilterRow(
                    groups = state.groups,
                    selectedGroupId = state.selectedGroupId,
                    onSelectGroup = onSelectGroup,
                    onManageGroups = { showGroupManage = true },
                )
                if (state.books.isEmpty()) {
                    FilteredEmpty(
                        onClear = {
                            onQueryChange("")
                            onSelectGroup(null)
                        },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!state.filtering) {
                            state.recentBook?.let { recent ->
                                item(key = "recent_header") {
                                    SectionLabel("继续阅读")
                                }
                                item(key = "recent_card") {
                                    RecentCard(book = recent, onClick = { onOpenBook(recent.book.id) })
                                }
                            }
                        }
                        item(key = "all_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SectionLabel(if (state.filtering) "筛选结果" else "全部书籍")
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
                                groupCount = state.groupMemberships[book.book.id].orEmpty().size,
                                onClick = { onOpenBook(book.book.id) },
                                onAssign = { assignTarget = book },
                                onDelete = { pendingDelete = book },
                            )
                        }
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
                val online = target.book.format == BookFormat.ONLINE
                Text(
                    if (online) {
                        "确定删除《${target.book.title}》吗？阅读进度、书签和已缓存章节会一并移除。"
                    } else {
                        "确定删除《${target.book.title}》吗？阅读进度和书签会一并移除，本机正文文件也会被删除。"
                    },
                )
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

    assignTarget?.let { target ->
        AssignGroupsDialog(
            book = target,
            groups = state.groups,
            memberships = state.groupMemberships[target.book.id].orEmpty(),
            onDismiss = { assignTarget = null },
            onToggleGroup = { groupId, member -> onSetBookGroup(target.book.id, groupId, member) },
            onCreateGroup = onCreateGroup,
        )
    }

    if (showGroupManage) {
        GroupManageDialog(
            groups = state.groups,
            memberships = state.groupMemberships,
            onDismiss = { showGroupManage = false },
            onCreateGroup = onCreateGroup,
            onDeleteGroup = onDeleteGroup,
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = palette.surface,
            titleContentColor = palette.text,
            textContentColor = palette.text,
            title = { Text("阅读设置") },
            text = {
                ReaderSettingsContent(
                    settings = state.settings,
                    onSettingsChange = onSettingsChange,
                    showShelfSort = true,
                    customFonts = state.customFonts,
                    importingFont = state.importingFont,
                    onImportFont = onImportFont,
                    onDeleteFont = onDeleteFont,
                )
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("完成", color = palette.accent, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun ShelfSearchField(query: String, onQueryChange: (String) -> Unit) {
    val palette = LocalReaderPalette.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        singleLine = true,
        placeholder = { Text("搜索书名或作者", color = palette.muted, fontSize = 14.sp) },
        leadingIcon = {
            ReaderIcon(ReaderIconKind.Search, contentDescription = null, tint = palette.muted, size = 19.dp)
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    ReaderIcon(ReaderIconKind.Close, contentDescription = "清空搜索", tint = palette.muted, size = 18.dp)
                }
            }
        } else {
            null
        },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = palette.surface,
            unfocusedContainerColor = palette.surface,
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.hairline,
            cursorColor = palette.accent,
            focusedTextColor = palette.text,
            unfocusedTextColor = palette.text,
        ),
    )
}

@Composable
private fun GroupFilterRow(
    groups: List<BookGroup>,
    selectedGroupId: Long?,
    onSelectGroup: (Long?) -> Unit,
    onManageGroups: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShelfChip(
            label = "全部",
            selected = selectedGroupId == null,
            onClick = { onSelectGroup(null) },
        )
        groups.forEach { group ->
            ShelfChip(
                label = group.name,
                selected = selectedGroupId == group.id,
                onClick = { onSelectGroup(group.id) },
            )
        }
        TextButton(onClick = onManageGroups) {
            ReaderIcon(ReaderIconKind.Folder, contentDescription = null, tint = palette.muted, size = 16.dp)
            Spacer(Modifier.width(4.dp))
            Text("管理分组", color = palette.muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ShelfChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalReaderPalette.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        shape = ReaderShapes.Pill,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = palette.surface,
            labelColor = palette.text,
            selectedContainerColor = palette.accentSoft,
            selectedLabelColor = palette.onAccentSoft,
        ),
        border = null,
    )
}

@Composable
private fun FilteredEmpty(onClear: () -> Unit) {
    val palette = LocalReaderPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ReaderIcon(ReaderIconKind.Search, contentDescription = null, tint = palette.muted, size = 34.dp)
        Spacer(Modifier.height(12.dp))
        Text(text = "没有符合条件的书籍", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "换个关键词，或切换到其他分组试试。",
            color = palette.muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        TextButton(onClick = onClear) {
            Text("清除筛选", color = palette.accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AssignGroupsDialog(
    book: ShelfBook,
    groups: List<BookGroup>,
    memberships: Set<Long>,
    onDismiss: () -> Unit,
    onToggleGroup: (Long, Boolean) -> Unit,
    onCreateGroup: (String, Long?, (GroupCreateOutcome) -> Unit) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = {
            Text(
                text = "归类《${book.book.title}》",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (groups.isEmpty()) {
                    Text(
                        text = "还没有分组，在下方输入名称即可创建并归类。",
                        color = palette.muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                } else {
                    groups.forEach { group ->
                        val checked = group.id in memberships
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleGroup(group.id, !checked) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                            Text(
                                text = group.name,
                                color = palette.text,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = {
                        newName = it
                        error = null
                    },
                    singleLine = true,
                    label = { Text("新建分组并归类") },
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message, color = palette.danger) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = {
                            onCreateGroup(newName, book.book.id) { outcome ->
                                when (outcome) {
                                    is GroupCreateOutcome.Created -> {
                                        newName = ""
                                        error = null
                                    }
                                    is GroupCreateOutcome.Rejected -> error = outcome.message
                                }
                            }
                        },
                        enabled = newName.isNotBlank(),
                    ) {
                        Text("创建并归类", color = palette.accent)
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
private fun GroupManageDialog(
    groups: List<BookGroup>,
    memberships: Map<Long, Set<Long>>,
    onDismiss: () -> Unit,
    onCreateGroup: (String, Long?, (GroupCreateOutcome) -> Unit) -> Unit,
    onDeleteGroup: (Long) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("管理分组 · ${groups.size} 个") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (groups.isEmpty()) {
                    Text(
                        text = "还没有分组。创建分组后可以为书籍归类，并在书架上按分组筛选。",
                        color = palette.muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                } else {
                    groups.forEach { group ->
                        val count = memberships.values.count { group.id in it }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.name,
                                    color = palette.text,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "$count 本书",
                                    color = palette.muted,
                                    fontSize = 11.sp,
                                )
                            }
                            if (pendingDeleteId == group.id) {
                                TextButton(
                                    onClick = {
                                        pendingDeleteId = null
                                        onDeleteGroup(group.id)
                                    },
                                ) {
                                    Text("确认删除", color = palette.danger, fontSize = 12.sp)
                                }
                                TextButton(onClick = { pendingDeleteId = null }) {
                                    Text("取消", color = palette.muted, fontSize = 12.sp)
                                }
                            } else {
                                IconButton(onClick = { pendingDeleteId = group.id }) {
                                    ReaderIcon(
                                        kind = ReaderIconKind.Trash,
                                        contentDescription = "删除分组 ${group.name}",
                                        tint = palette.muted,
                                        size = 18.dp,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = {
                        newName = it
                        error = null
                    },
                    singleLine = true,
                    label = { Text("新建分组（最多 20 字）") },
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message, color = palette.danger) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = {
                            onCreateGroup(newName, null) { outcome ->
                                when (outcome) {
                                    is GroupCreateOutcome.Created -> {
                                        newName = ""
                                        error = null
                                    }
                                    is GroupCreateOutcome.Rejected -> error = outcome.message
                                }
                            }
                        },
                        enabled = newName.isNotBlank(),
                    ) {
                        Text("创建", color = palette.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = palette.muted)
            }
        },
    )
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
private fun EmptyShelf(onImport: () -> Unit, importing: Boolean, onOnlineSearch: () -> Unit) {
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
            text = "从本机选择 TXT 或 EPUB 小说导入即可离线阅读，\nTXT 支持 UTF-8 / GBK 等编码，EPUB 支持 2 / 3；\n也可以通过在线书源搜索并加入书架。",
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
            Text(if (importing) "正在导入…" else "导入书籍", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onOnlineSearch) {
            Text("在线搜索", color = palette.accent)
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
private fun BookRow(
    book: ShelfBook,
    groupCount: Int,
    onClick: () -> Unit,
    onAssign: () -> Unit,
    onDelete: () -> Unit,
) {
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
            val formatInfo = if (book.book.format == BookFormat.EPUB) {
                listOfNotNull(book.book.encoding.takeIf { it.isNotBlank() }, "EPUB").joinToString(" ")
            } else {
                listOfNotNull(book.book.format.label, book.book.encoding.takeIf { it.isNotBlank() }).joinToString(" · ")
            }
            Text(
                text = metaLine(book.book.author, formatInfo),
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
        IconButton(onClick = onAssign) {
            ReaderIcon(
                kind = ReaderIconKind.Folder,
                contentDescription = if (groupCount > 0) "归类分组（已归入 $groupCount 个）" else "归类分组",
                tint = if (groupCount > 0) palette.accent else palette.muted,
                size = 19.dp,
            )
        }
        IconButton(onClick = onDelete) {
            ReaderIcon(ReaderIconKind.Trash, contentDescription = "删除《${book.book.title}》", tint = palette.muted, size = 19.dp)
        }
    }
}

private fun metaLine(vararg parts: String?): String =
    parts.filterNot { it.isNullOrBlank() }.joinToString(" · ").ifEmpty { "未知作者" }
