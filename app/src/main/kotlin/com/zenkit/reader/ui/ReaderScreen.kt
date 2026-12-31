package com.zenkit.reader.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.Bookmark
import com.zenkit.reader.domain.BookmarkNotes
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.CustomFont
import com.zenkit.reader.domain.ReaderFontFamily
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.content.BlockAlign
import com.zenkit.reader.domain.content.ContentBlock
import com.zenkit.reader.domain.pagination.LayoutSpec
import com.zenkit.reader.domain.pagination.LineBreaker
import com.zenkit.reader.domain.pagination.LineSpec
import com.zenkit.reader.domain.pagination.MeasuredLine
import com.zenkit.reader.domain.pagination.Page
import com.zenkit.reader.domain.pagination.PageElement
import com.zenkit.reader.domain.pagination.Paginator
import com.zenkit.reader.domain.pagination.lineSpec
import com.zenkit.reader.domain.search.BookSearchResult
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.components.ReaderSettingsContent
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderPaperColors
import com.zenkit.reader.ui.theme.ReaderShapes
import com.zenkit.reader.ui.theme.readerPaperColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: ReaderUiState.Open,
    settings: ReaderSettings,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onToggleBookmark: () -> Unit,
    onRemoveBookmark: (Long) -> Unit,
    onJumpToBookmark: (Bookmark) -> Unit,
    onJumpToChapter: (Int) -> Unit,
    onSettingsChange: (ReaderSettings) -> Unit,
    customFonts: List<CustomFont> = emptyList(),
    importingFont: Boolean = false,
    onImportFont: () -> Unit = {},
    onDeleteFont: (Long) -> Unit = {},
    fontPathResolver: (CustomFont) -> String = { "" },
    searchState: BookSearchUiState = BookSearchUiState(),
    onOpenSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onJumpToSearchResult: (BookSearchResult) -> Unit = {},
    onUpdateBookmarkNote: (Long, String) -> Unit = { _, _ -> },
    cacheState: CacheUiState = CacheUiState(),
    onCacheBook: () -> Unit = {},
) {
    val palette = LocalReaderPalette.current
    val paper = readerPaperColors(settings.background, palette.isDark)
    var showToc by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val bookmarked = state.pageBookmark() != null

    Scaffold(
        containerColor = paper.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = paper.background,
                    titleContentColor = paper.text,
                    navigationIconContentColor = paper.text,
                    actionIconContentColor = paper.text,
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
                            color = paper.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = state.book.title,
                            color = paper.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    if (state.book.format == BookFormat.ONLINE) {
                        val caching = cacheState.bookId == state.book.id && cacheState.running
                        IconButton(onClick = onCacheBook, enabled = !caching) {
                            ReaderIcon(
                                kind = ReaderIconKind.Download,
                                contentDescription = if (caching) "正在缓存整本" else "缓存整本",
                                tint = if (caching) paper.muted else paper.text,
                            )
                        }
                    }
                    IconButton(onClick = onOpenSearch) {
                        ReaderIcon(
                            kind = ReaderIconKind.Search,
                            contentDescription = "搜索正文",
                            tint = paper.text,
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        ReaderIcon(
                            kind = ReaderIconKind.Tune,
                            contentDescription = "排版设置",
                            tint = paper.text,
                        )
                    }
                    IconButton(onClick = onToggleBookmark) {
                        ReaderIcon(
                            kind = ReaderIconKind.Bookmark,
                            contentDescription = if (bookmarked) "移除书签" else "添加书签",
                            tint = if (bookmarked) palette.accent else paper.text,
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
                .background(paper.background),
        ) {
            if (state.book.format == BookFormat.ONLINE) {
                OnlineReaderBanner(state = cacheState, bookId = state.book.id, paper = paper)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (state.content.blocks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "（本章暂无正文）", color = paper.muted, fontSize = 14.sp)
                    }
                } else {
                    ReaderContent(
                        state = state,
                        settings = settings,
                        paper = paper,
                        customFonts = customFonts,
                        fontPathResolver = fontPathResolver,
                        onPageChanged = onPageChanged,
                        onPrevChapter = onPrevChapter,
                        onNextChapter = onNextChapter,
                    )
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = palette.surface,
            titleContentColor = palette.text,
            textContentColor = palette.text,
            title = { Text("排版设置") },
            text = {
                ReaderSettingsContent(
                    settings = settings,
                    onSettingsChange = onSettingsChange,
                    showShelfSort = false,
                    customFonts = customFonts,
                    importingFont = importingFont,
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
            onUpdateNote = onUpdateBookmarkNote,
        )
    }

    if (searchState.visible) {
        SearchDialog(
            state = searchState,
            chapters = state.chapters,
            onQueryChange = onSearchQueryChange,
            onDismiss = onCloseSearch,
            onSelect = onJumpToSearchResult,
        )
    }
}

private data class MeasuredParagraph(val layout: TextLayoutResult, val lines: List<MeasuredLine>)

private data class MeasureKey(val text: String, val spec: LineSpec)

private data class ChapterLayout(
    val pages: List<Page>,
    val paragraphLayouts: Map<Int, TextLayoutResult>,
)

private fun BlockAlign.toTextAlign(): TextAlign = when (this) {
    BlockAlign.START -> TextAlign.Start
    BlockAlign.CENTER -> TextAlign.Center
    BlockAlign.END -> TextAlign.End
    BlockAlign.JUSTIFY -> TextAlign.Justify
}

private fun readerFontFamily(family: ReaderFontFamily): FontFamily = when (family) {
    ReaderFontFamily.DEFAULT -> FontFamily.Default
    ReaderFontFamily.SERIF -> FontFamily.Serif
    ReaderFontFamily.SANS -> FontFamily.SansSerif
    ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
}

@Composable
private fun ReaderContent(
    state: ReaderUiState.Open,
    settings: ReaderSettings,
    paper: ReaderPaperColors,
    customFonts: List<CustomFont>,
    fontPathResolver: (CustomFont) -> String,
    onPageChanged: (Int, Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val selectedCustomFont = settings.customFontId?.let { id -> customFonts.firstOrNull { it.id == id } }
    val customFontFamily = remember(selectedCustomFont?.id, selectedCustomFont?.fileName) {
        selectedCustomFont?.let { font ->
            runCatching {
                val file = File(fontPathResolver(font))
                if (file.isFile) FontFamily(Font(file)) else null
            }.getOrNull()
        }
    }
    val fontFamily = customFontFamily ?: remember(settings.fontFamily) { readerFontFamily(settings.fontFamily) }
    val bodyFontSizePx = with(density) { settings.fontSize.bodySp.sp.toPx() }
    val paragraphSpacingPx = with(density) { settings.paragraphSpacing.dp.dp.toPx() }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(paper.background)
            .padding(horizontal = settings.margin.horizontalDp.dp, vertical = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { pageSize = it },
        ) {
            if (pageSize.width > 0 && pageSize.height > 0) {
                val chapterLayout = remember(
                    state.contentKey,
                    pageSize,
                    bodyFontSizePx,
                    settings.lineSpacing,
                    paragraphSpacingPx,
                    settings.firstLineIndent,
                    fontFamily,
                    paper.text,
                ) {
                    buildChapterLayout(
                        state = state,
                        settings = settings,
                        paper = paper,
                        density = density,
                        textMeasurer = textMeasurer,
                        fontFamily = fontFamily,
                        bodyFontSizePx = bodyFontSizePx,
                        paragraphSpacingPx = paragraphSpacingPx,
                        pageWidthPx = pageSize.width.toFloat(),
                        pageHeightPx = pageSize.height.toFloat(),
                    )
                }
                val pages = chapterLayout.pages
                if (pages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = "（本章暂无正文）", color = paper.muted, fontSize = 14.sp)
                    }
                } else {
                    key(
                        state.contentKey,
                        pageSize,
                        bodyFontSizePx,
                        settings.lineSpacing,
                        paragraphSpacingPx,
                        settings.firstLineIndent,
                        fontFamily,
                        paper.text,
                    ) {
                        PagedReader(
                            state = state,
                            pages = pages,
                            paragraphLayouts = chapterLayout.paragraphLayouts,
                            paper = paper,
                            pageWidthPx = pageSize.width.toFloat(),
                            onPageChanged = onPageChanged,
                            onPrevChapter = onPrevChapter,
                            onNextChapter = onNextChapter,
                        )
                    }
                }
            }
        }
    }
}

private fun buildChapterLayout(
    state: ReaderUiState.Open,
    settings: ReaderSettings,
    paper: ReaderPaperColors,
    density: androidx.compose.ui.unit.Density,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    fontFamily: FontFamily,
    bodyFontSizePx: Float,
    paragraphSpacingPx: Float,
    pageWidthPx: Float,
    pageHeightPx: Float,
): ChapterLayout {
    val spec = LayoutSpec(
        pageWidthPx = pageWidthPx,
        pageHeightPx = pageHeightPx,
        bodyFontSizePx = bodyFontSizePx,
        lineHeightMultiplier = settings.lineSpacing.multiplier,
        paragraphSpacingPx = paragraphSpacingPx,
        firstLineIndent = settings.firstLineIndent,
    )
    val measured = HashMap<MeasureKey, MeasuredParagraph>()
    fun measure(text: String, lineSpec: LineSpec, maxWidth: Float): MeasuredParagraph {
        val cacheKey = MeasureKey(text, lineSpec)
        measured[cacheKey]?.let { return it }
        val style = TextStyle(
            color = paper.text,
            fontFamily = fontFamily,
            fontWeight = if (lineSpec.bold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (lineSpec.italic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = if (lineSpec.underline) TextDecoration.Underline else null,
            fontSize = with(density) { lineSpec.fontSizePx.toSp() },
            lineHeight = with(density) { lineSpec.lineHeightPx.toSp() },
            textAlign = lineSpec.align.toTextAlign(),
            textIndent = TextIndent(firstLine = with(density) { lineSpec.firstLineIndentPx.toSp() }),
        )
        val result = textMeasurer.measure(
            text = AnnotatedString(text),
            style = style,
            constraints = Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(1)),
        )
        val lines = (0 until result.lineCount).mapNotNull { i ->
            val start = result.getLineStart(i).coerceIn(0, text.length)
            val end = result.getLineEnd(i).coerceIn(start, text.length)
            if (end > start) MeasuredLine(start = start, end = end, lineIndex = i) else null
        }
        val paragraph = MeasuredParagraph(result, lines)
        measured[cacheKey] = paragraph
        return paragraph
    }
    val breaker = LineBreaker { text, lineSpec, maxWidthPx -> measure(text, lineSpec, maxWidthPx).lines }
    val pages = Paginator(breaker).paginate(state.content.blocks, spec)
    val paragraphLayouts = HashMap<Int, TextLayoutResult>()
    state.content.blocks.forEach { block ->
        if (block is ContentBlock.Text) {
            val lineSpec = spec.lineSpec(block.style)
            measured[MeasureKey(block.text, lineSpec)]?.let { paragraphLayouts[block.index] = it.layout }
        }
    }
    return ChapterLayout(pages = pages, paragraphLayouts = paragraphLayouts)
}

@Composable
private fun PagedReader(
    state: ReaderUiState.Open,
    pages: List<Page>,
    paragraphLayouts: Map<Int, TextLayoutResult>,
    paper: ReaderPaperColors,
    pageWidthPx: Float,
    onPageChanged: (Int, Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val initialPage = Paginator.pageForOffset(pages, state.currentCharOffset).coerceIn(0, pages.lastIndex)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pages.size })

    LaunchedEffect(pagerState, pages) {
        snapshotFlow { pagerState.currentPage }.collect { index ->
            pages.getOrNull(index)?.let { page -> onPageChanged(page.startOffset, page.endOffset) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pagerState, pages.size, onPrevChapter, onNextChapter) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat()
                    when {
                        offset.x < width * 0.3f -> {
                            val index = pagerState.currentPage
                            if (index > 0) {
                                scope.launch { pagerState.animateScrollToPage(index - 1) }
                            } else {
                                onPrevChapter()
                            }
                        }
                        offset.x > width * 0.7f -> {
                            val index = pagerState.currentPage
                            if (index < pages.lastIndex) {
                                scope.launch { pagerState.animateScrollToPage(index + 1) }
                            } else {
                                onNextChapter()
                            }
                        }
                    }
                }
            },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { it },
        ) { pageIndex ->
            ReaderPage(
                page = pages[pageIndex],
                state = state,
                paragraphLayouts = paragraphLayouts,
                paper = paper,
                pageWidthPx = pageWidthPx,
            )
        }
        Text(
            text = "${pagerState.currentPage + 1} / ${pages.size}",
            color = paper.muted,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp),
        )
    }
}

@Composable
private fun ReaderPage(
    page: Page,
    state: ReaderUiState.Open,
    paragraphLayouts: Map<Int, TextLayoutResult>,
    paper: ReaderPaperColors,
    pageWidthPx: Float,
) {
    val density = LocalDensity.current
    Column(modifier = Modifier.fillMaxSize()) {
        page.elements.forEach { element ->
            when (element) {
                is PageElement.TextSegment -> {
                    val layout = paragraphLayouts[element.blockIndex]
                    val spacingDp = with(density) { element.spacingBeforePx.toDp() }
                    val heightDp = with(density) { element.heightPx.toDp() }
                    if (layout == null) {
                        Spacer(modifier = Modifier.height(spacingDp + heightDp))
                    } else {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = spacingDp)
                                .height(heightDp),
                        ) {
                            val firstLine = element.startLine.coerceIn(0, (layout.lineCount - 1).coerceAtLeast(0))
                            val top = layout.getLineTop(firstLine)
                            clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height) {
                                translate(top = -top) {
                                    drawText(textLayoutResult = layout, topLeft = Offset.Zero)
                                }
                            }
                        }
                    }
                }

                is PageElement.Image -> {
                    val block = state.content.blocks.getOrNull(element.blockIndex) as? ContentBlock.Image
                    val spacingDp = with(density) { element.spacingBeforePx.toDp() }
                    val heightDp = with(density) { element.heightPx.toDp() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = spacingDp)
                            .height(heightDp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ReaderImage(
                            block = block,
                            resource = element.resource,
                            bytes = state.resources[element.resource],
                            heightPx = element.heightPx,
                            pageWidthPx = pageWidthPx,
                            mutedColor = paper.muted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderImage(
    block: ContentBlock.Image?,
    resource: String,
    bytes: ByteArray?,
    heightPx: Float,
    pageWidthPx: Float,
    mutedColor: Color,
) {
    val density = LocalDensity.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, resource, bytes) {
        value = if (bytes == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
            }
        }
    }
    val ratio = block?.takeIf { it.width > 0 && it.height > 0 }
        ?.let { it.height.toFloat() / it.width.toFloat() }
        ?: 1.4f
    val widthPx = (heightPx / ratio).coerceAtMost(pageWidthPx).coerceAtLeast(1f)
    val imageBitmap = bitmap
    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = block?.alt?.ifBlank { "插图" } ?: "插图",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(with(density) { widthPx.toDp() })
                .height(with(density) { heightPx.toDp() })
                .clip(RoundedCornerShape(4.dp)),
        )
    } else {
        Text(text = "［图片无法显示］", color = mutedColor, fontSize = 12.sp)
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
    onUpdateNote: (Long, String) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("书签 · ${state.bookmarks.size} 条") },
        text = {
            if (state.bookmarks.isEmpty()) {
                Text(
                    text = "还没有书签。阅读时点击右上角书签按钮，即可在当前页添加书签。",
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
                                if (bookmark.note.isNotBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "备注：${bookmark.note}",
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = formatBookmarkTime(bookmark.createdAt),
                                    color = palette.muted,
                                    fontSize = 11.sp,
                                )
                            }
                            IconButton(onClick = { editingBookmark = bookmark }) {
                                ReaderIcon(
                                    kind = ReaderIconKind.Edit,
                                    contentDescription = "编辑书签备注",
                                    tint = palette.muted,
                                    size = 17.dp,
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

    editingBookmark?.let { bookmark ->
        BookmarkNoteDialog(
            bookmark = bookmark,
            onDismiss = { editingBookmark = null },
            onSave = { note ->
                editingBookmark = null
                onUpdateNote(bookmark.id, note)
            },
        )
    }
}

@Composable
private fun BookmarkNoteDialog(
    bookmark: Bookmark,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var text by remember(bookmark.id) { mutableStateOf(bookmark.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("编辑书签备注") },
        text = {
            Column {
                Text(
                    text = bookmark.locator.excerpt.ifBlank { "（无摘录）" },
                    color = palette.muted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(BookmarkNotes.MAX_LENGTH) },
                    placeholder = { Text("写点备注，留空可清除", color = palette.muted, fontSize = 13.sp) },
                    supportingText = {
                        Text(
                            text = "${text.length} / ${BookmarkNotes.MAX_LENGTH}",
                            color = palette.muted,
                            fontSize = 11.sp,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.surfaceAlt,
                        unfocusedContainerColor = palette.surfaceAlt,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        cursorColor = palette.accent,
                        focusedTextColor = palette.text,
                        unfocusedTextColor = palette.text,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) {
                Text("保存", color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = palette.muted)
            }
        },
    )
}

@Composable
private fun SearchDialog(
    state: BookSearchUiState,
    chapters: List<Chapter>,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (BookSearchResult) -> Unit,
) {
    val palette = LocalReaderPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("搜索正文") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = { Text("输入关键词搜索全书正文", color = palette.muted, fontSize = 14.sp) },
                    leadingIcon = {
                        ReaderIcon(ReaderIconKind.Search, contentDescription = null, tint = palette.muted, size = 19.dp)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.surfaceAlt,
                        unfocusedContainerColor = palette.surfaceAlt,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        cursorColor = palette.accent,
                        focusedTextColor = palette.text,
                        unfocusedTextColor = palette.text,
                    ),
                )
                Spacer(Modifier.height(10.dp))
                when {
                    state.searching -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = palette.accent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(text = "正在搜索…", color = palette.muted, fontSize = 13.sp)
                        }
                    }

                    state.error != null -> {
                        Text(text = state.error, color = palette.danger, fontSize = 13.sp)
                    }

                    state.completed && state.results.isEmpty() && state.query.isNotBlank() -> {
                        Text(
                            text = "未找到「${state.query.trim()}」",
                            color = palette.muted,
                            fontSize = 13.sp,
                        )
                    }

                    state.results.isNotEmpty() -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "共 ${state.results.size} 处匹配",
                                color = palette.muted,
                                fontSize = 12.sp,
                            )
                            if (state.truncated) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "仅显示前 ${state.results.size} 处",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                            itemsIndexed(
                                items = state.results,
                                key = { index, item -> "${item.chapterIndex}:${item.charOffset}:$index" },
                            ) { _, result ->
                                SearchResultRow(
                                    result = result,
                                    chapters = chapters,
                                    onClick = { onSelect(result) },
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = "在当前书籍的全部章节中查找关键词，点击结果即可跳转到对应位置。",
                            color = palette.muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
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
private fun SearchResultRow(
    result: BookSearchResult,
    chapters: List<Chapter>,
    onClick: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    val title = chapters.getOrNull(result.chapterIndex)?.title ?: "第 ${result.chapterIndex + 1} 章"
    val snippet = buildAnnotatedString {
        append(result.snippet)
        val start = result.highlightStart.coerceIn(0, result.snippet.length)
        val end = result.highlightEnd.coerceIn(start, result.snippet.length)
        if (end > start) {
            addStyle(
                style = SpanStyle(
                    background = palette.accentSoft,
                    color = palette.onAccentSoft,
                    fontWeight = FontWeight.SemiBold,
                ),
                start = start,
                end = end,
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Text(
            text = title,
            color = palette.accent,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = snippet,
            color = palette.text,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val bookmarkTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

internal fun formatBookmarkTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(bookmarkTimeFormatter)

@Composable
private fun OnlineReaderBanner(
    state: CacheUiState,
    bookId: Long,
    paper: ReaderPaperColors,
) {
    val palette = LocalReaderPalette.current
    val active = state.bookId == bookId
    val failed = active && state.finished && state.failures.isNotEmpty()
    val text = when {
        active && state.running -> "正在缓存 ${state.cached}/${state.total} 章…"
        failed -> "缓存完成 ${state.cached}/${state.total} 章，${state.failures.size} 章失败：${state.failures.first()}"
        active && state.finished -> "已缓存全部 ${state.cached}/${state.total} 章，可离线阅读"
        else -> "在线书籍 · 章节按需加载，点右上角可缓存整本离线阅读"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp),
    ) {
        if (active && state.running && state.total > 0) {
            LinearProgressIndicator(
                progress = { state.cached.toFloat() / state.total },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = palette.accent,
                trackColor = palette.surfaceAlt,
            )
            Spacer(Modifier.height(3.dp))
        }
        Text(
            text = text,
            color = if (failed) palette.danger else paper.muted,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 阅读页打开失败时的占位页；在线章节加载失败时可重试。 */
@Composable
fun ReaderFailedScreen(
    message: String,
    onBack: () -> Unit,
    onRetry: (() -> Unit)? = null,
) {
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
            Text(
                text = if (onRetry != null) "章节加载失败" else "无法打开这本书",
                color = palette.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(text = message, color = palette.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    shape = ReaderShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text("重试", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
            }
            TextButton(onClick = onBack) {
                Text("返回书架", color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** 打开书籍或加载在线章节时的加载占位页。 */
@Composable
fun ReaderLoadingScreen(message: String = "正在打开…") {
    val palette = LocalReaderPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.paper),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = message, color = palette.muted, fontSize = 14.sp)
    }
}
