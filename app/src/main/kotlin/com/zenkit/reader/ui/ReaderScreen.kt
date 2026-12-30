package com.zenkit.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.domain.Bookmark
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.theme.LocalReaderPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: ReaderUiState.Open,
    fontSize: ReaderFontSize,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onVisibleParagraphChanged: (Int) -> Unit,
    onToggleBookmark: () -> Unit,
    onRemoveBookmark: (Long) -> Unit,
    onJumpToBookmark: (Bookmark) -> Unit,
    onJumpToChapter: (Int) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var showToc by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }

    val currentOffset = state.paragraphs.getOrNull(state.currentParagraphIndex)?.startOffset ?: 0
    val bookmarked = state.bookmarks.any {
        it.locator.chapterIndex == state.chapterIndex && it.locator.charOffset == currentOffset
    }

    Scaffold(
        containerColor = palette.paper,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.paper,
                    titleContentColor = palette.text,
                    navigationIconContentColor = palette.text,
                    actionIconContentColor = palette.text,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        ReaderIcon(ReaderIconKind.Back, contentDescription = "返回书架")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.chapterTitle,
                            color = palette.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = state.book.title,
                            color = palette.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onToggleBookmark) {
                        ReaderIcon(
                            kind = ReaderIconKind.Bookmark,
                            contentDescription = if (bookmarked) "移除书签" else "添加书签",
                            tint = if (bookmarked) palette.accent else palette.text,
                        )
                    }
                },
            )
        },
        bottomBar = {
            ReaderBottomBar(
                chapterIndex = state.chapterIndex,
                chapterCount = state.chapters.size,
                onPrevChapter = onPrevChapter,
                onNextChapter = onNextChapter,
                onToc = { showToc = true },
                onBookmarks = { showBookmarks = true },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.paper),
        ) {
            if (state.paragraphs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "（本章暂无正文）", color = palette.muted, fontSize = 14.sp)
                }
            } else {
                ReaderContent(
                    state = state,
                    fontSize = fontSize,
                    onVisibleParagraphChanged = onVisibleParagraphChanged,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showToc) {
        TocDialog(
            state = state,
            onDismiss = { showToc = false },
            onSelect = { index ->
                showToc = false
                onJumpToChapter(index)
            },
        )
    }

    if (showBookmarks) {
        BookmarksDialog(
            state = state,
            onDismiss = { showBookmarks = false },
            onJump = { bookmark ->
                showBookmarks = false
                onJumpToBookmark(bookmark)
            },
            onRemove = onRemoveBookmark,
        )
    }
}

@Composable
private fun ReaderContent(
    state: ReaderUiState.Open,
    fontSize: ReaderFontSize,
    onVisibleParagraphChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalReaderPalette.current
    val listState = rememberLazyListState()
    val bodySize = fontSize.bodySp.sp
    val lineHeight = bodySize * 1.8f

    LaunchedEffect(state.scrollKey, listState) {
        val index = state.scrollTarget.coerceIn(0, (state.paragraphs.size - 1).coerceAtLeast(0))
        listState.scrollToItem(index)
        snapshotFlow { listState.firstVisibleItemIndex }.collect { visible ->
            onVisibleParagraphChanged(visible)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
    ) {
        items(state.paragraphs, key = { it.index }) { paragraph ->
            Text(
                text = paragraph.text,
                color = palette.text,
                fontSize = bodySize,
                lineHeight = lineHeight,
                textAlign = TextAlign.Justify,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
            )
        }
    }
}

@Composable
private fun ReaderBottomBar(
    chapterIndex: Int,
    chapterCount: Int,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToc: () -> Unit,
    onBookmarks: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    Surface(color = palette.surface, contentColor = palette.text) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.hairline),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevChapter, enabled = chapterIndex > 0) {
                    ReaderIcon(
                        kind = ReaderIconKind.ChevronLeft,
                        contentDescription = "上一章",
                        tint = if (chapterIndex > 0) palette.text else palette.muted.copy(alpha = 0.35f),
                    )
                }
                TextButton(onClick = onToc) {
                    Text(text = "目录", color = palette.text, fontSize = 13.sp)
                }
                Text(
                    text = "${chapterIndex + 1} / $chapterCount",
                    color = palette.muted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onBookmarks) {
                    Text(text = "书签", color = palette.text, fontSize = 13.sp)
                }
                IconButton(onClick = onNextChapter, enabled = chapterIndex < chapterCount - 1) {
                    ReaderIcon(
                        kind = ReaderIconKind.ChevronRight,
                        contentDescription = "下一章",
                        tint = if (chapterIndex < chapterCount - 1) palette.text else palette.muted.copy(alpha = 0.35f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TocDialog(
    state: ReaderUiState.Open,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val palette = LocalReaderPalette.current
    val tocState = rememberLazyListState(
        initialFirstVisibleItemIndex = state.chapterIndex.coerceIn(0, (state.chapters.size - 1).coerceAtLeast(0)),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("目录 · 共 ${state.chapters.size} 章") },
        text = {
            LazyColumn(
                state = tocState,
                modifier = Modifier.heightIn(max = 440.dp),
            ) {
                items(state.chapters, key = { it.index }) { chapter ->
                    val current = chapter.index == state.chapterIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(chapter.index) }
                            .padding(horizontal = 8.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = chapter.title,
                            color = if (current) palette.accent else palette.text,
                            fontSize = 14.sp,
                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (current) {
                            Spacer(Modifier.width(8.dp))
                            Text(text = "当前", color = palette.accent, fontSize = 11.sp)
                        }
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
private fun BookmarksDialog(
    state: ReaderUiState.Open,
    onDismiss: () -> Unit,
    onJump: (Bookmark) -> Unit,
    onRemove: (Long) -> Unit,
) {
    val palette = LocalReaderPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("书签 · ${state.bookmarks.size} 条") },
        text = {
            if (state.bookmarks.isEmpty()) {
                Text(
                    text = "还没有书签。阅读时点击右上角书签按钮，即可在当前段落添加书签。",
                    color = palette.muted,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 440.dp)) {
                    items(state.bookmarks, key = { it.id }) { bookmark ->
                        val chapterTitle = state.chapters.getOrNull(bookmark.locator.chapterIndex)?.title
                            ?: "第 ${bookmark.locator.chapterIndex + 1} 章"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onJump(bookmark) }
                                .padding(start = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chapterTitle,
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = bookmark.locator.excerpt.ifBlank { "（无摘录）" },
                                    color = palette.text,
                                    fontSize = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = formatBookmarkTime(bookmark.createdAt),
                                    color = palette.muted,
                                    fontSize = 11.sp,
                                )
                            }
                            IconButton(onClick = { onRemove(bookmark.id) }) {
                                ReaderIcon(
                                    kind = ReaderIconKind.Trash,
                                    contentDescription = "删除书签",
                                    tint = palette.muted,
                                    size = 18.dp,
                                )
                            }
                        }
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

private val bookmarkTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

internal fun formatBookmarkTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(bookmarkTimeFormatter)

/** 阅读页打开失败时的占位页。 */
@Composable
fun ReaderFailedScreen(message: String, onBack: () -> Unit) {
    val palette = LocalReaderPalette.current
    Scaffold(containerColor = palette.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(text = "无法打开这本书", color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(text = message, color = palette.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            TextButton(onClick = onBack) {
                Text("返回书架", color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** 打开书籍时的加载占位页。 */
@Composable
fun ReaderLoadingScreen() {
    val palette = LocalReaderPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.paper),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "正在打开…", color = palette.muted, fontSize = 14.sp)
    }
}
