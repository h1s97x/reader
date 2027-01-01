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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import com.zenkit.reader.data.SourceIssue
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookGroup
import com.zenkit.reader.domain.ProgressCalculator
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ShelfBook
import com.zenkit.reader.domain.ShelfPaging
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.domain.online.BookSource
import com.zenkit.reader.domain.tts.TtsUiState
import com.zenkit.reader.ui.components.ReaderCard
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconButton
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.components.ReaderOptionChip
import com.zenkit.reader.ui.components.ReaderPrimaryButton
import com.zenkit.reader.ui.components.ReaderSearchField
import com.zenkit.reader.ui.components.SkeletonBox
import com.zenkit.reader.ui.components.TagPill
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes
import com.zenkit.reader.ui.theme.ReaderSpacing

private val coverPalettes = listOf(
    Color(0xFF2E7D6B) to Color(0xFF3F937F),
    Color(0xFF3A5E8C) to Color(0xFF4F79AA),
    Color(0xFF8A5A3C) to Color(0xFFAA7653),
    Color(0xFF6B4C8A) to Color(0xFF8463A6),
    Color(0xFF9A4A55) to Color(0xFFB5606B),
    Color(0xFF4A6B3C) to Color(0xFF5F8650),
)

/** 书籍占位封面：按书名哈希取渐变、左侧书脊暗线与居中首字。 */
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
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(6.dp)
                .align(Alignment.CenterStart)
                .background(Color.Black.copy(alpha = 0.14f)),
        )
        Text(
            text = initial,
            color = Color.White,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun BookshelfScreen(
    state: ShelfUiState,
    sources: List<BookSource>,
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
    ttsState: TtsUiState = TtsUiState(),
    onPrepareTts: () -> Unit = {},
    onRetryTts: () -> Unit = {},
    importProgress: Float? = null,
    onImportSample: () -> Unit = {},
    sourceIssues: List<SourceIssue> = emptyList(),
    onRestoreDemoSource: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
) {
    val palette = LocalReaderPalette.current
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showGroupManage by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ShelfBook?>(null) }
    var assignTarget by remember { mutableStateOf<ShelfBook?>(null) }

    if (showSettings) {
        SettingsScreen(
            state = state,
            sources = sources,
            snackbarHostState = snackbarHostState,
            onBack = { showSettings = false },
            onOpenOnlineSearch = {
                showSettings = false
                onOpenOnlineSearch()
            },
            onSettingsChange = onSettingsChange,
            onImportFont = onImportFont,
            onDeleteFont = onDeleteFont,
            ttsState = ttsState,
            onPrepareTts = onPrepareTts,
            onRetryTts = onRetryTts,
            sourceIssues = sourceIssues,
            onRestoreDemoSource = onRestoreDemoSource,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
        )
        return
    }

    Scaffold(
        containerColor = palette.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            ShelfHeader(
                state = state,
                sortMenuOpen = sortMenuOpen,
                onSortMenuChange = { sortMenuOpen = it },
                onOpenOnlineSearch = onOpenOnlineSearch,
                onOpenSettings = { showSettings = true },
                onImport = onImport,
                onSelectSort = { sort ->
                    sortMenuOpen = false
                    onSettingsChange(state.settings.copy(shelfSort = sort))
                },
            )
            if (state.importing) {
                val progress = importProgress
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ReaderSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = palette.accent,
                            trackColor = palette.surfaceAlt,
                        )
                        Text(
                            text = "正在导入… ${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                            color = palette.muted,
                            fontSize = 11.sp,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = palette.accent,
                            trackColor = palette.surfaceAlt,
                        )
                        Text(
                            text = "正在导入…",
                            color = palette.muted,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
            when {
                state.loading -> ShelfSkeleton()
                state.books.isEmpty() && !state.filtering -> EmptyShelf(
                    onImport = onImport,
                    importing = state.importing,
                    onOnlineSearch = onOpenOnlineSearch,
                    onImportSample = onImportSample,
                )
                else -> {
                    ReaderSearchField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = "搜索书名或作者",
                        onClear = { onQueryChange("") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ReaderSpacing.screen, vertical = 6.dp),
                    )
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
                        ShelfGrid(
                            state = state,
                            sources = sources,
                            onOpenBook = onOpenBook,
                            onAssign = { assignTarget = it },
                            onDelete = { pendingDelete = it },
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
            shape = ReaderShapes.Panel,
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
}

@Composable
private fun ShelfHeader(
    state: ShelfUiState,
    sortMenuOpen: Boolean,
    onSortMenuChange: (Boolean) -> Unit,
    onOpenOnlineSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onImport: () -> Unit,
    onSelectSort: (ShelfSort) -> Unit,
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ReaderSpacing.screen, end = ReaderSpacing.lg, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "书架",
                style = MaterialTheme.typography.headlineLarge,
                color = palette.text,
            )
            val subtitle = when {
                state.loading -> "正在整理书架…"
                state.filtering -> "筛选结果 · ${state.books.size} 本"
                else -> "本地 ${state.localBooks} 本 · 在线 ${state.onlineBooks} 本"
            }
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReaderIconButton(
                kind = ReaderIconKind.Globe,
                contentDescription = "在线搜索",
                onClick = onOpenOnlineSearch,
                size = 38.dp,
                iconSize = 19.dp,
            )
            Box {
                ReaderIconButton(
                    kind = ReaderIconKind.Sort,
                    contentDescription = "排序",
                    onClick = { onSortMenuChange(true) },
                    size = 38.dp,
                    iconSize = 19.dp,
                )
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { onSortMenuChange(false) },
                    containerColor = palette.surface,
                    shape = ReaderShapes.Control,
                ) {
                    ShelfSort.entries.forEach { sort ->
                        DropdownMenuItem(
                            text = { Text(sort.label, color = palette.text, fontSize = 14.sp) },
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
                            onClick = { onSelectSort(sort) },
                        )
                    }
                }
            }
            ReaderIconButton(
                kind = ReaderIconKind.Settings,
                contentDescription = "设置",
                onClick = onOpenSettings,
                size = 38.dp,
                iconSize = 19.dp,
            )
            ReaderIconButton(
                kind = ReaderIconKind.Plus,
                contentDescription = "导入书籍",
                onClick = onImport,
                enabled = !state.importing,
                filled = true,
                size = 38.dp,
                iconSize = 19.dp,
            )
        }
    }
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
            .padding(horizontal = ReaderSpacing.screen, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReaderOptionChip(
            label = "全部",
            selected = selectedGroupId == null,
            onClick = { onSelectGroup(null) },
        )
        groups.forEach { group ->
            ReaderOptionChip(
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
private fun ShelfGrid(
    state: ShelfUiState,
    sources: List<BookSource>,
    onOpenBook: (Long) -> Unit,
    onAssign: (ShelfBook) -> Unit,
    onDelete: (ShelfBook) -> Unit,
) {
    val palette = LocalReaderPalette.current
    val gridState = rememberLazyGridState()
    // 书架分页：只渲染前 visibleLimit 本，滚动接近底部时按页追加，避免大书架一次性组合全部卡片。
    var visibleLimit by remember { mutableStateOf(ShelfPaging.initialLimit(state.books.size)) }
    val headerCount = (if (!state.filtering && state.recentBook != null) 1 else 0) + 1
    LaunchedEffect(state.query, state.selectedGroupId, state.settings.shelfSort) {
        visibleLimit = ShelfPaging.initialLimit(state.books.size)
        gridState.scrollToItem(0)
    }
    val displayedBooks = remember(state.books, visibleLimit) { state.books.take(visibleLimit.coerceAtLeast(0)) }
    val nearEnd by remember(displayedBooks.size, state.books.size, headerCount) {
        derivedStateOf {
            if (displayedBooks.size >= state.books.size) return@derivedStateOf false
            val lastVisibleIndex = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            val lastBookOrdinal = lastVisibleIndex - headerCount
            lastBookOrdinal >= displayedBooks.size - ShelfPaging.PREFETCH_THRESHOLD
        }
    }
    LaunchedEffect(nearEnd) {
        if (nearEnd) {
            visibleLimit = ShelfPaging.nextLimit(visibleLimit, state.books.size)
        }
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = ReaderSpacing.screen, end = ReaderSpacing.screen, top = 6.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(ReaderSpacing.md),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (!state.filtering) {
            state.recentBook?.let { recent ->
                item(key = "recent_card", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(
                            text = "继续阅读",
                            color = palette.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                        RecentCard(book = recent, onClick = { onOpenBook(recent.book.id) })
                    }
                }
            }
        }
        item(key = "all_header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (state.filtering) "筛选结果" else "全部书籍",
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${state.books.size} 本 · 按${state.settings.shelfSort.label}",
                    color = palette.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        items(displayedBooks, key = { it.book.id }) { book ->
            BookCoverCard(
                book = book,
                groupCount = state.groupMemberships[book.book.id].orEmpty().size,
                sourceName = book.book.sourceId?.let { id -> sources.firstOrNull { it.id == id }?.definition?.name },
                onClick = { onOpenBook(book.book.id) },
                onAssign = { onAssign(book) },
                onDelete = { onDelete(book) },
            )
        }
        if (displayedBooks.size < state.books.size) {
            item(key = "load_more_footer", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "已显示 ${displayedBooks.size} / ${state.books.size} 本，继续下滑自动加载",
                        color = palette.muted,
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = { visibleLimit = ShelfPaging.nextLimit(visibleLimit, state.books.size) },
                    ) {
                        Text(
                            text = "加载更多",
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookCoverCard(
    book: ShelfBook,
    groupCount: Int,
    sourceName: String?,
    onClick: () -> Unit,
    onAssign: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    var menuOpen by remember { mutableStateOf(false) }
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(ReaderShapes.Cover)
                .background(Color.Transparent)
                .clickable(onClick = onClick),
        ) {
            val index = ((book.book.title.hashCode() % coverPalettes.size) + coverPalettes.size) % coverPalettes.size
            val (start, end) = coverPalettes[index]
            val initial = book.book.title.trim().firstOrNull()?.toString() ?: "书"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(ReaderShapes.Cover)
                    .background(Brush.linearGradient(listOf(start, end))),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(7.dp)
                        .align(Alignment.CenterStart)
                        .background(Color.Black.copy(alpha = 0.14f)),
                )
                Text(
                    text = initial,
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            val online = book.book.format == BookFormat.ONLINE
            TagPill(
                text = if (online) {
                    if (sourceName.isNullOrBlank()) "在线" else "在线 · $sourceName"
                } else {
                    book.book.format.label
                },
                container = if (online) palette.onlineSoft else Color(0xE6FFFFFF),
                content = if (online) palette.onOnlineSoft else Color(0xFF1A1A1C),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
            )
            if (groupCount > 0) {
                TagPill(
                    text = "分组 $groupCount",
                    container = Color(0x99000000),
                    content = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = book.book.title,
            color = palette.text,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = metaLine(book.book.author, if (book.book.format == BookFormat.ONLINE) "在线" else book.book.format.label),
            color = palette.muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator(
                progress = { book.percent.coerceIn(0f, 1f) },
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(ReaderShapes.Pill),
                color = if (book.book.format == BookFormat.ONLINE) palette.online else palette.accent,
                trackColor = palette.surfaceAlt,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = ProgressCalculator.percentLabel(book.percent),
                color = palette.muted,
                fontSize = 10.sp,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "第 ${book.chapterIndex + 1} / ${book.book.chapterCount} 章",
                color = palette.muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box {
                ReaderIconButton(
                    kind = ReaderIconKind.More,
                    contentDescription = "更多操作《${book.book.title}》",
                    onClick = { menuOpen = true },
                    tint = palette.muted,
                    size = 26.dp,
                    iconSize = 15.dp,
                )
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = palette.surface,
                    shape = ReaderShapes.Control,
                ) {
                    DropdownMenuItem(
                        text = { Text("归类分组", color = palette.text, fontSize = 14.sp) },
                        leadingIcon = {
                            ReaderIcon(ReaderIconKind.Folder, contentDescription = null, tint = palette.text, size = 17.dp)
                        },
                        onClick = {
                            menuOpen = false
                            onAssign()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("删除", color = palette.danger, fontSize = 14.sp) },
                        leadingIcon = {
                            ReaderIcon(ReaderIconKind.Trash, contentDescription = null, tint = palette.danger, size = 17.dp)
                        },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfSkeleton() {
    val palette = LocalReaderPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ReaderSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = ReaderShapes.Pill,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(ReaderSpacing.md)) {
            repeat(3) {
                Column(modifier = Modifier.weight(1f)) {
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f),
                        shape = ReaderShapes.Cover,
                    )
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(12.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(10.dp),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(ReaderSpacing.md)) {
            repeat(3) {
                Column(modifier = Modifier.weight(1f)) {
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f),
                        shape = ReaderShapes.Cover,
                    )
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(12.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(10.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "正在加载书架与阅读设置…",
            color = palette.muted,
            fontSize = 12.sp,
        )
    }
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
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(ReaderShapes.Panel)
                .background(palette.surfaceAlt),
            contentAlignment = Alignment.Center,
        ) {
            ReaderIcon(ReaderIconKind.Search, contentDescription = null, tint = palette.muted, size = 30.dp)
        }
        Spacer(Modifier.height(14.dp))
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
        shape = ReaderShapes.Panel,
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
                                .clip(ReaderShapes.Control)
                                .clickable { onToggleGroup(group.id, !checked) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                modifier = Modifier.padding(8.dp),
                                colors = readerCheckboxColors(),
                            )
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
                    shape = ReaderShapes.Field,
                    colors = readerDialogFieldColors(),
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
        shape = ReaderShapes.Panel,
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
                                ReaderIconButton(
                                    kind = ReaderIconKind.Trash,
                                    contentDescription = "删除分组 ${group.name}",
                                    onClick = { pendingDeleteId = group.id },
                                    tint = palette.muted,
                                    size = 34.dp,
                                    iconSize = 17.dp,
                                )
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
                    shape = ReaderShapes.Field,
                    colors = readerDialogFieldColors(),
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
private fun readerCheckboxColors() = CheckboxDefaults.colors(
    checkedColor = LocalReaderPalette.current.accent,
    checkmarkColor = LocalReaderPalette.current.onAccent,
    uncheckedColor = LocalReaderPalette.current.muted,
)

@Composable
private fun readerDialogFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = LocalReaderPalette.current.surfaceAlt,
    unfocusedContainerColor = LocalReaderPalette.current.surfaceAlt,
    focusedBorderColor = LocalReaderPalette.current.accent,
    unfocusedBorderColor = LocalReaderPalette.current.outline,
    cursorColor = LocalReaderPalette.current.accent,
    focusedTextColor = LocalReaderPalette.current.text,
    unfocusedTextColor = LocalReaderPalette.current.text,
    focusedLabelColor = LocalReaderPalette.current.accent,
    unfocusedLabelColor = LocalReaderPalette.current.muted,
)

@Composable
private fun EmptyShelf(
    onImport: () -> Unit,
    importing: Boolean,
    onOnlineSearch: () -> Unit,
    onImportSample: () -> Unit,
) {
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
                .size(96.dp)
                .clip(ReaderShapes.Panel)
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            ReaderIcon(ReaderIconKind.Book, contentDescription = null, tint = palette.onAccentSoft, size = 42.dp)
        }
        Spacer(Modifier.height(20.dp))
        Text(text = "书架还是空的", color = palette.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "从本机选择 TXT 或 EPUB 小说导入即可离线阅读，\nTXT 支持 UTF-8 / GBK 等编码，EPUB 支持 2 / 3；\n也可以添加在线书源搜索，或先导入一本示例书体验。",
            color = palette.muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(24.dp))
        ReaderPrimaryButton(
            text = if (importing) "正在导入…" else "导入本地书籍",
            onClick = onImport,
            enabled = !importing,
            icon = ReaderIconKind.Plus,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .clip(ReaderShapes.Pill)
                    .background(palette.surface)
                    .clickable(onClick = onOnlineSearch)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderIcon(ReaderIconKind.Globe, contentDescription = null, tint = palette.text, size = 17.dp)
                Spacer(Modifier.width(6.dp))
                Text("添加书源", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Row(
                modifier = Modifier
                    .clip(ReaderShapes.Pill)
                    .background(palette.surface)
                    .clickable(enabled = !importing, onClick = onImportSample)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderIcon(ReaderIconKind.Book, contentDescription = null, tint = palette.text, size = 17.dp)
                Spacer(Modifier.width(6.dp))
                Text("看示例", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun RecentCard(book: ShelfBook, onClick: () -> Unit) {
    val palette = LocalReaderPalette.current
    ReaderCard(
        onClick = onClick,
        shape = ReaderShapes.Panel,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverPlaceholder(title = book.book.title, width = 62.dp, height = 84.dp, fontSize = 24)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TagPill(
                        text = if (book.book.format == BookFormat.ONLINE) "继续阅读 · 在线" else "继续阅读",
                        container = palette.accentSoft,
                        content = palette.onAccentSoft,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = ProgressCalculator.percentLabel(book.percent),
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = book.book.title,
                    color = palette.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = book.progress?.locator?.excerpt?.takeIf { it.isNotBlank() }
                        ?: metaLine(book.book.author, book.book.format.label),
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { book.percent.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(ReaderShapes.Pill),
                    color = if (book.book.format == BookFormat.ONLINE) palette.online else palette.accent,
                    trackColor = palette.surfaceAlt,
                )
                Spacer(Modifier.height(7.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "上次读到第 ${book.chapterIndex + 1} / ${book.book.chapterCount} 章 · ${ProgressCalculator.percentLabel(book.percent)}",
                        color = palette.muted,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "继续",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    ReaderIcon(
                        kind = ReaderIconKind.ArrowRight,
                        contentDescription = null,
                        tint = palette.accent,
                        size = 15.dp,
                    )
                }
            }
        }
    }
}

private fun metaLine(vararg parts: String?): String =
    parts.filterNot { it.isNullOrBlank() }.joinToString(" · ").ifEmpty { "未知作者" }
