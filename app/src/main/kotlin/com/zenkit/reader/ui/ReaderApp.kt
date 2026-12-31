package com.zenkit.reader.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenkit.reader.data.ContentUriSource

/** 导入时可选择的 MIME：TXT 通常是 text/plain，少数文件管理器标成 octet-stream；EPUB 为 application/epub+zip。 */
private val IMPORT_MIME_TYPES = arrayOf("text/*", "application/epub+zip", "application/octet-stream")

/** 字体文件可选择的 MIME：不同文件管理器标记不一，附带 octet-stream 兜底，真实格式由文件头识别。 */
private val FONT_MIME_TYPES = arrayOf(
    "font/*",
    "application/font-sfnt",
    "application/x-font-ttf",
    "application/x-font-otf",
    "application/octet-stream",
)

@Composable
fun ReaderApp(viewModel: ReaderViewModel) {
    val shelfState by viewModel.shelfState.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()
    val searchState by viewModel.bookSearch.collectAsStateWithLifecycle()
    val onlineSearchState by viewModel.onlineSearch.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val cacheState by viewModel.cacheState.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            val displayName = ContentUriSource.displayName(resolver, uri)
            viewModel.importBook(displayName) { ContentUriSource.openInput(resolver, uri) }
        }
    }
    val onImport: () -> Unit = {
        runCatching { filePicker.launch(IMPORT_MIME_TYPES) }
    }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            val displayName = ContentUriSource.displayName(resolver, uri)
            viewModel.importFont(displayName) { ContentUriSource.openInput(resolver, uri) }
        }
    }
    val onImportFont: () -> Unit = {
        runCatching { fontPicker.launch(FONT_MIME_TYPES) }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    when (val reader = readerState) {
        ReaderUiState.Closed -> if (onlineSearchState.visible) {
            BackHandler { viewModel.closeOnlineSearch() }
            OnlineSearchScreen(
                state = onlineSearchState,
                sources = sources,
                snackbarHostState = snackbarHostState,
                onBack = viewModel::closeOnlineSearch,
                onQueryChange = viewModel::updateOnlineQuery,
                onSubmitSearch = viewModel::submitOnlineSearch,
                onAddBook = viewModel::addOnlineItem,
                onImportSource = viewModel::importSource,
                onUpdateSource = viewModel::updateSource,
                onSetSourceEnabled = viewModel::setSourceEnabled,
                onDeleteSource = viewModel::deleteSource,
            )
        } else {
            BookshelfScreen(
                state = shelfState,
                sources = sources,
                snackbarHostState = snackbarHostState,
                onImport = onImport,
                onOpenOnlineSearch = viewModel::openOnlineSearch,
                onOpenBook = viewModel::openBook,
                onDeleteBook = viewModel::deleteBook,
                onSettingsChange = viewModel::updateSettings,
                onQueryChange = viewModel::updateShelfQuery,
                onSelectGroup = viewModel::selectGroup,
                onCreateGroup = viewModel::createGroup,
                onDeleteGroup = viewModel::deleteGroup,
                onSetBookGroup = viewModel::setBookGroup,
                onImportFont = onImportFont,
                onDeleteFont = viewModel::deleteFont,
                ttsState = ttsState,
                onPrepareTts = viewModel::prepareTts,
                onRetryTts = viewModel::retryTts,
            )
        }

        is ReaderUiState.Loading -> ReaderLoadingScreen(reader.message)

        is ReaderUiState.Failed -> {
            BackHandler { viewModel.closeBook() }
            ReaderFailedScreen(
                message = reader.message,
                onBack = viewModel::closeBook,
                onRetry = if (reader.canRetry) viewModel::retryLoad else null,
            )
        }

        is ReaderUiState.Open -> {
            BackHandler { viewModel.closeBook() }
            ReaderScreen(
                state = reader,
                settings = shelfState.settings,
                snackbarHostState = snackbarHostState,
                onBack = viewModel::closeBook,
                onPrevChapter = viewModel::prevChapter,
                onNextChapter = viewModel::nextChapter,
                onPageChanged = viewModel::onPageChanged,
                onToggleBookmark = viewModel::toggleBookmark,
                onRemoveBookmark = viewModel::removeBookmark,
                onJumpToBookmark = viewModel::jumpToBookmark,
                onJumpToChapter = viewModel::jumpToChapter,
                onSettingsChange = viewModel::updateSettings,
                customFonts = shelfState.customFonts,
                importingFont = shelfState.importingFont,
                onImportFont = onImportFont,
                onDeleteFont = viewModel::deleteFont,
                fontPathResolver = viewModel::fontFilePath,
                searchState = searchState,
                onOpenSearch = viewModel::openSearch,
                onCloseSearch = viewModel::closeSearch,
                onSearchQueryChange = viewModel::updateSearchQuery,
                onJumpToSearchResult = viewModel::jumpToSearchResult,
                onUpdateBookmarkNote = viewModel::updateBookmarkNote,
                cacheState = cacheState,
                onCacheBook = viewModel::cacheCurrentBook,
                ttsState = ttsState,
                onToggleTts = viewModel::toggleTts,
                onStopTts = viewModel::stopTts,
                onPrevTtsSegment = viewModel::ttsPrevSegment,
                onNextTtsSegment = viewModel::ttsNextSegment,
                onPrepareTts = viewModel::prepareTts,
                onRetryTts = viewModel::retryTts,
            )
        }
    }
}
