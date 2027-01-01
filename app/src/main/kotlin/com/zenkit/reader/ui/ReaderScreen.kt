package com.zenkit.reader.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.Bookmark
import com.zenkit.reader.domain.BookmarkNotes
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.CustomFont
import com.zenkit.reader.domain.PageTurnAnimation
import com.zenkit.reader.domain.ReaderDimming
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
import com.zenkit.reader.domain.tts.TtsUiState
import com.zenkit.reader.ui.components.ReaderBottomSheet
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconButton
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.components.ReaderPrimaryButton
import com.zenkit.reader.ui.components.ReaderSearchField
import com.zenkit.reader.ui.components.ReaderSettingsContent
import com.zenkit.reader.ui.components.ReaderSlider
import com.zenkit.reader.ui.components.SkeletonBox
import com.zenkit.reader.ui.components.TagPill
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderMotion
import com.zenkit.reader.ui.theme.ReaderPaperColors
import com.zenkit.reader.ui.theme.ReaderShapes
import com.zenkit.reader.ui.theme.ReaderSpacing
import com.zenkit.reader.ui.theme.readerPaperColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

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
    hasBookOverrides: Boolean = false,
    onResetReaderSettings: () -> Unit = {},
    onGlobalSettingsChange: ((ReaderSettings) -> Unit)? = null,
    pageSteps: Flow<Int> = emptyFlow(),
    searchState: BookSearchUiState = BookSearchUiState(),
    onOpenSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onJumpToSearchResult: (BookSearchResult) -> Unit = {},
    onUpdateBookmarkNote: (Long, String) -> Unit = { _, _ -> },
    cacheState: CacheUiState = CacheUiState(),
    onCacheBook: () -> Unit = {},
    ttsState: TtsUiState = TtsUiState(),
    onToggleTts: () -> Unit = {},
    onStopTts: () -> Unit = {},
    onPrevTtsSegment: () -> Unit = {},
    onNextTtsSegment: () -> Unit = {},
    onPrepareTts: () -> Unit = {},
    onRetryTts: () -> Unit = {},
) {
    val palette = LocalReaderPalette.current
    val paper = readerPaperColors(settings.background, palette.isDark)
    var showToc by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showTts by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(false) }
    var currentPage by remember(state.contentKey) { mutableStateOf(0) }
    var totalPages by remember(state.contentKey) { mutableStateOf(0) }
    var jumpRequest by remember(state.contentKey) { mutableStateOf<Int?>(null) }
    var scrubPage by remember(state.contentKey) { mutableStateOf<Int?>(null) }
    val ttsActive = ttsState.sessionActive
    val ttsBarVisible = ttsActive && !controlsVisible && !showTts
    val bookmarked = state.pageBookmark() != null
    val chapterCount = state.chapters.size.coerceAtLeast(1)
    val shownPage = if (totalPages > 0) currentPage.coerceIn(0, totalPages - 1) else 0
    val shownTotal = totalPages.coerceAtLeast(1)
    val shownPercent = scrubPage?.let { page ->
        (((state.chapterIndex + (page + 1).toFloat() / shownTotal) / chapterCount) * 100f)
    } ?: (((state.chapterIndex + (shownPage + 1).toFloat() / shownTotal) / chapterCount) * 100f)
    val bookPercent = shownPercent.roundToInt().coerceIn(0, 100)

    ImmersiveSystemBars(controlsVisible = controlsVisible)
    BackHandler(enabled = controlsVisible) { controlsVisible = false }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(paper.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                        currentPage = shownPage,
                        totalPages = shownTotal,
                        jumpRequest = jumpRequest,
                        onJumpHandled = { jumpRequest = null },
                        onPagePosition = { page, total ->
                            currentPage = page
                            totalPages = total
                        },
                        onPageChanged = onPageChanged,
                        onPrevChapter = onPrevChapter,
                        onNextChapter = onNextChapter,
                        onToggleControls = { controlsVisible = !controlsVisible },
                        pageSteps = pageSteps,
                    )
                }
            }
        }

        // 应用内亮度：仅通过半透明黑色遮罩压暗阅读区，不修改系统屏幕亮度，也不拦截触摸事件。
        val scrimAlpha = ReaderDimming.scrimAlpha(settings.brightness)
        if (scrimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha)),
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(ReaderMotion.BASE)) + slideInVertically(tween(ReaderMotion.BASE)) { -it },
            exit = fadeOut(tween(ReaderMotion.FAST)) + slideOutVertically(tween(ReaderMotion.FAST)) { -it },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderTopOverlay(
                state = state,
                bookmarked = bookmarked,
                cacheState = cacheState,
                onBack = onBack,
                onCacheBook = onCacheBook,
                onOpenSearch = onOpenSearch,
                onToggleBookmark = onToggleBookmark,
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(ReaderMotion.BASE)) + slideInVertically(tween(ReaderMotion.BASE)) { it },
            exit = fadeOut(tween(ReaderMotion.FAST)) + slideOutVertically(tween(ReaderMotion.FAST)) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ReaderBottomOverlay(
                state = state,
                currentPage = shownPage,
                totalPages = shownTotal,
                scrubPage = scrubPage,
                bookPercent = bookPercent,
                onScrub = { scrubPage = it },
                onScrubFinished = {
                    scrubPage?.let { target ->
                        jumpRequest = target.coerceIn(0, shownTotal - 1)
                    }
                    scrubPage = null
                    controlsVisible = false
                },
                onPrevChapter = onPrevChapter,
                onNextChapter = onNextChapter,
                onToc = { showToc = true },
                onBookmarks = { showBookmarks = true },
                onSettings = { showSettings = true },
                ttsActive = ttsActive,
                onTts = {
                    showTts = true
                    onPrepareTts()
                },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = when {
                        controlsVisible -> 190.dp
                        ttsBarVisible -> 84.dp
                        else -> 16.dp
                    },
                ),
        )

        if (ttsBarVisible) {
            TtsMiniBar(
                state = ttsState,
                onOpen = {
                    showTts = true
                    onPrepareTts()
                },
                onToggle = onToggleTts,
                onStop = onStopTts,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = ReaderSpacing.lg, end = ReaderSpacing.lg, bottom = ReaderSpacing.md),
            )
        }
    }

    if (showTts) {
        TtsSheet(
            state = ttsState,
            settings = settings,
            onDismiss = { showTts = false },
            onToggle = onToggleTts,
            onStop = onStopTts,
            onPrev = onPrevTtsSegment,
            onNext = onNextTtsSegment,
            onRetry = onRetryTts,
            onSettingsChange = onGlobalSettingsChange ?: onSettingsChange,
        )
    }

    if (showSettings) {
        ReaderBottomSheet(onDismissRequest = { showSettings = false }) {
            SheetHeader(title = "排版设置", onDismiss = { showSettings = false })
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ReaderSpacing.screen)
                    .padding(bottom = 20.dp),
            ) {
                ReaderSettingsContent(
                    settings = settings,
                    onSettingsChange = onSettingsChange,
                    showShelfSort = false,
                    customFonts = customFonts,
                    importingFont = importingFont,
                    onImportFont = onImportFont,
                    onDeleteFont = onDeleteFont,
                    bookOverridden = hasBookOverrides,
                    onResetOverrides = onResetReaderSettings,
                    onGlobalSettingsChange = onGlobalSettingsChange ?: onSettingsChange,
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
                controlsVisible = false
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
                controlsVisible = false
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
            onSelect = { result ->
                controlsVisible = false
                onJumpToSearchResult(result)
            },
        )
    }
}

@Composable
private fun ImmersiveSystemBars(controlsVisible: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(view, controlsVisible) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controlsVisible) {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {}
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun ReaderTopOverlay(
    state: ReaderUiState.Open,
    bookmarked: Boolean,
    cacheState: CacheUiState,
    onBack: () -> Unit,
    onCacheBook: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleBookmark: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReaderIconButton(
                kind = ReaderIconKind.Back,
                contentDescription = "返回书架",
                onClick = onBack,
                size = 38.dp,
                iconSize = 19.dp,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.chapterTitle,
                    color = palette.text,
                    fontSize = 14.sp,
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
            Spacer(Modifier.width(6.dp))
            if (state.book.format == BookFormat.ONLINE) {
                val caching = cacheState.bookId == state.book.id && cacheState.running
                ReaderIconButton(
                    kind = ReaderIconKind.Download,
                    contentDescription = if (caching) "正在缓存整本" else "缓存整本",
                    onClick = onCacheBook,
                    enabled = !caching,
                    tint = if (caching) palette.muted else palette.text,
                    size = 38.dp,
                    iconSize = 19.dp,
                )
                Spacer(Modifier.width(4.dp))
            }
            ReaderIconButton(
                kind = ReaderIconKind.Search,
                contentDescription = "搜索正文",
                onClick = onOpenSearch,
                size = 38.dp,
                iconSize = 19.dp,
            )
            Spacer(Modifier.width(4.dp))
            ReaderIconButton(
                kind = ReaderIconKind.Bookmark,
                contentDescription = if (bookmarked) "移除书签" else "添加书签",
                onClick = onToggleBookmark,
                tint = if (bookmarked) palette.accent else palette.text,
                size = 38.dp,
                iconSize = 19.dp,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.hairline),
        )
    }
}

@Composable
private fun ReaderBottomOverlay(
    state: ReaderUiState.Open,
    currentPage: Int,
    totalPages: Int,
    scrubPage: Int?,
    bookPercent: Int,
    onScrub: (Int) -> Unit,
    onScrubFinished: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToc: () -> Unit,
    onBookmarks: () -> Unit,
    onSettings: () -> Unit,
    ttsActive: Boolean,
    onTts: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    val sliderPage = (scrubPage ?: currentPage).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val maxPage = (totalPages - 1).coerceAtLeast(1).toFloat()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .navigationBarsPadding()
            .padding(start = ReaderSpacing.xl, end = ReaderSpacing.xl, top = 12.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TagPill(
                text = "第 ${state.chapterIndex + 1} / ${state.chapters.size} 章",
                container = palette.surfaceAlt,
                content = palette.text,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "第 ${sliderPage + 1} / $totalPages 页 · 全书 $bookPercent%",
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(2.dp))
        ReaderSlider(
            value = sliderPage.toFloat().coerceIn(0f, maxPage),
            onValueChange = { onScrub(it.roundToInt()) },
            onValueChangeFinished = onScrubFinished,
            valueRange = 0f..maxPage,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReaderBottomControl(
                kind = ReaderIconKind.Toc,
                label = "目录",
                onClick = onToc,
            )
            ReaderBottomControl(
                kind = ReaderIconKind.ChevronLeft,
                label = "上一章",
                onClick = onPrevChapter,
                enabled = state.chapterIndex > 0,
            )
            ReaderBottomControl(
                kind = ReaderIconKind.Bookmark,
                label = "书签",
                onClick = onBookmarks,
            )
            ReaderBottomControl(
                kind = ReaderIconKind.Headphones,
                label = "听书",
                onClick = onTts,
                highlight = ttsActive,
            )
            ReaderBottomControl(
                kind = ReaderIconKind.ChevronRight,
                label = "下一章",
                onClick = onNextChapter,
                enabled = state.chapterIndex < state.chapters.size - 1,
            )
            ReaderBottomControl(
                kind = ReaderIconKind.Tune,
                label = "排版设置",
                onClick = onSettings,
            )
        }
    }
}

@Composable
private fun ReaderBottomControl(
    kind: ReaderIconKind,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlight: Boolean = false,
) {
    val palette = LocalReaderPalette.current
    val tint = when {
        !enabled -> palette.muted
        highlight -> palette.accent
        else -> palette.text
    }
    val labelColor = when {
        !enabled -> palette.muted.copy(alpha = 0.5f)
        highlight -> palette.accent
        else -> palette.muted
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ReaderIconButton(
            kind = kind,
            contentDescription = label,
            onClick = onClick,
            enabled = enabled,
            tint = tint,
            size = 38.dp,
            iconSize = 19.dp,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = labelColor,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SheetHeader(title: String, onDismiss: () -> Unit) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ReaderSpacing.screen, end = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        ReaderIconButton(
            kind = ReaderIconKind.Close,
            contentDescription = "关闭",
            onClick = onDismiss,
            size = 34.dp,
            iconSize = 17.dp,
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
    currentPage: Int,
    totalPages: Int,
    jumpRequest: Int?,
    onJumpHandled: () -> Unit,
    onPagePosition: (Int, Int) -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToggleControls: () -> Unit,
    pageSteps: Flow<Int>,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(paper.background)
            .padding(horizontal = settings.margin.horizontalDp.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 2.dp, top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.chapterTitle,
                color = paper.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "${currentPage + 1} / $totalPages",
                color = paper.muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 4.dp),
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
                                jumpRequest = jumpRequest,
                                onJumpHandled = onJumpHandled,
                                onPagePosition = onPagePosition,
                                onPageChanged = onPageChanged,
                                onPrevChapter = onPrevChapter,
                                onNextChapter = onNextChapter,
                                onToggleControls = onToggleControls,
                                pageTurnAnimation = settings.pageTurnAnimation,
                                pageSteps = pageSteps,
                            )
                        }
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
    jumpRequest: Int?,
    onJumpHandled: () -> Unit,
    onPagePosition: (Int, Int) -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToggleControls: () -> Unit,
    pageTurnAnimation: PageTurnAnimation,
    pageSteps: Flow<Int>,
) {
    val scope = rememberCoroutineScope()
    val initialPage = Paginator.pageForOffset(pages, state.currentCharOffset).coerceIn(0, pages.lastIndex)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pages.size })
    // 仅「淡入淡出」模式使用整页透明度动画：先淡出到纸面背景，跳页后再淡入。
    val pageAlpha = remember { Animatable(1f) }

    suspend fun turnPage(target: Int) {
        if (pages.isEmpty()) return
        val clamped = target.coerceIn(0, pages.lastIndex)
        if (clamped == pagerState.currentPage) return
        when (pageTurnAnimation) {
            PageTurnAnimation.NONE -> pagerState.scrollToPage(clamped)
            PageTurnAnimation.SLIDE -> pagerState.animateScrollToPage(clamped)
            PageTurnAnimation.FADE -> {
                pageAlpha.animateTo(0f, tween(120))
                pagerState.scrollToPage(clamped)
                pageAlpha.animateTo(1f, tween(180))
            }
        }
    }

    // 音量键翻页：方向 +1 为下一页（到页尾自动切下一章），-1 为上一页（到页首自动切上一章）。
    LaunchedEffect(pageSteps, pages, pageTurnAnimation) {
        pageSteps.collect { direction ->
            if (direction == 0 || pages.isEmpty()) return@collect
            val index = pagerState.currentPage
            if (direction > 0) {
                if (index < pages.lastIndex) turnPage(index + 1) else onNextChapter()
            } else {
                if (index > 0) turnPage(index - 1) else onPrevChapter()
            }
        }
    }

    LaunchedEffect(pagerState, pages) {
        snapshotFlow { pagerState.currentPage }.collect { index ->
            onPagePosition(index, pages.size)
            pages.getOrNull(index)?.let { page -> onPageChanged(page.startOffset, page.endOffset) }
        }
    }

    LaunchedEffect(jumpRequest, pages) {
        val target = jumpRequest ?: return@LaunchedEffect
        if (pages.isNotEmpty()) {
            pagerState.scrollToPage(target.coerceIn(0, pages.lastIndex))
        }
        onJumpHandled()
    }

    // 听书朗读位置变化时翻到对应页，让阅读进度跟随朗读进度。
    LaunchedEffect(state.ttsJumpKey, pages) {
        val offset = state.ttsOffset ?: return@LaunchedEffect
        if (pages.isNotEmpty()) {
            val target = Paginator.pageForOffset(pages, offset).coerceIn(0, pages.lastIndex)
            if (target != pagerState.currentPage) {
                pagerState.scrollToPage(target)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pagerState, pages.size, pageTurnAnimation, onPrevChapter, onNextChapter, onToggleControls) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat()
                    when {
                        offset.x < width * 0.3f -> {
                            val index = pagerState.currentPage
                            if (index > 0) {
                                scope.launch { turnPage(index - 1) }
                            } else {
                                onPrevChapter()
                            }
                        }
                        offset.x > width * 0.7f -> {
                            val index = pagerState.currentPage
                            if (index < pages.lastIndex) {
                                scope.launch { turnPage(index + 1) }
                            } else {
                                onNextChapter()
                            }
                        }
                        else -> onToggleControls()
                    }
                }
            },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = pageAlpha.value },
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
private fun TocDialog(
    state: ReaderUiState.Open,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val palette = LocalReaderPalette.current
    val tocState = rememberLazyListState(
        initialFirstVisibleItemIndex = state.chapterIndex.coerceIn(0, (state.chapters.size - 1).coerceAtLeast(0)),
    )
    ReaderBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(title = "目录 · 共 ${state.chapters.size} 章", onDismiss = onDismiss)
        LazyColumn(
            state = tocState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp),
            contentPadding = PaddingValues(start = ReaderSpacing.screen, end = ReaderSpacing.screen, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(state.chapters, key = { it.index }) { chapter ->
                val current = chapter.index == state.chapterIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ReaderShapes.Control)
                        .background(if (current) palette.accentSoft else Color.Transparent)
                        .clickable { onSelect(chapter.index) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = chapter.title,
                        color = if (current) palette.onAccentSoft else palette.text,
                        fontSize = 14.sp,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (current) {
                        Spacer(Modifier.width(8.dp))
                        TagPill(
                            text = "当前",
                            container = palette.accent,
                            content = palette.onAccent,
                        )
                    }
                }
            }
        }
    }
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
    ReaderBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(title = "书签 · ${state.bookmarks.size} 条", onDismiss = onDismiss)
        if (state.bookmarks.isEmpty()) {
            Text(
                text = "还没有书签。阅读时点击右上角书签按钮，即可在当前页添加书签。",
                color = palette.muted,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = ReaderSpacing.screen, vertical = 8.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                contentPadding = PaddingValues(start = ReaderSpacing.screen, end = ReaderSpacing.screen, bottom = 16.dp),
            ) {
                items(state.bookmarks, key = { it.id }) { bookmark ->
                    val chapterTitle = state.chapters.getOrNull(bookmark.locator.chapterIndex)?.title
                        ?: "第 ${bookmark.locator.chapterIndex + 1} 章"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ReaderShapes.Control)
                            .clickable { onJump(bookmark) }
                            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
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
                        ReaderIconButton(
                            kind = ReaderIconKind.Edit,
                            contentDescription = "编辑书签备注",
                            onClick = { editingBookmark = bookmark },
                            tint = palette.muted,
                            size = 34.dp,
                            iconSize = 16.dp,
                        )
                        ReaderIconButton(
                            kind = ReaderIconKind.Trash,
                            contentDescription = "删除书签",
                            onClick = { onRemove(bookmark.id) },
                            tint = palette.muted,
                            size = 34.dp,
                            iconSize = 17.dp,
                        )
                    }
                }
            }
        }
    }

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
        shape = ReaderShapes.Panel,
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
                    shape = ReaderShapes.Field,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.surfaceAlt,
                        unfocusedContainerColor = palette.surfaceAlt,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.outline,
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
    ReaderBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(title = "搜索正文", onDismiss = onDismiss)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ReaderSpacing.screen)
                .padding(bottom = 16.dp),
        ) {
            ReaderSearchField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = "输入关键词搜索全书正文",
                onClear = { onQueryChange("") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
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
                    LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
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
    }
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
            .clip(ReaderShapes.Control)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ReaderSpacing.screen, vertical = 6.dp)
            .clip(ReaderShapes.Control)
            .background(if (failed) palette.dangerSoft else palette.onlineSoft)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReaderIcon(
            kind = ReaderIconKind.Info,
            contentDescription = null,
            tint = if (failed) palette.danger else palette.onOnlineSoft,
            size = 15.dp,
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (active && state.running && state.total > 0) {
                LinearProgressIndicator(
                    progress = { state.cached.toFloat() / state.total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(ReaderShapes.Pill),
                    color = palette.online,
                    trackColor = palette.surfaceAlt,
                )
                Spacer(Modifier.height(5.dp))
            }
            Text(
                text = text,
                color = if (failed) palette.danger else palette.onOnlineSoft,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(ReaderShapes.Panel)
                    .background(palette.dangerSoft),
                contentAlignment = Alignment.Center,
            ) {
                ReaderIcon(ReaderIconKind.Info, contentDescription = null, tint = palette.danger, size = 38.dp)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = if (onRetry != null) "章节加载失败" else "无法打开这本书",
                color = palette.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                color = palette.muted,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            if (onRetry != null) {
                ReaderPrimaryButton(text = "重试", onClick = onRetry)
                Spacer(Modifier.height(10.dp))
            }
            Row(
                modifier = Modifier
                    .clip(ReaderShapes.Pill)
                    .background(palette.surface)
                    .clickable(onClick = onBack)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("返回书架", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** 打开书籍或加载在线章节时的加载占位页。 */
@Composable
fun ReaderLoadingScreen(message: String = "正在打开…") {
    val palette = LocalReaderPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(ReaderShapes.Panel)
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            ReaderIcon(ReaderIconKind.Book, contentDescription = null, tint = palette.onAccentSoft, size = 34.dp)
        }
        Spacer(Modifier.height(18.dp))
        Text(text = message, color = palette.muted, fontSize = 14.sp)
        Spacer(Modifier.height(18.dp))
        Column(
            modifier = Modifier.width(220.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp),
            )
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(12.dp),
            )
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(12.dp),
            )
        }
    }
}
