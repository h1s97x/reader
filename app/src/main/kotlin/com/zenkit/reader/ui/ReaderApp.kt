package com.zenkit.reader.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenkit.reader.R
import com.zenkit.reader.data.ContentUriSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/** 导入时可选择的 MIME：TXT 通常是 text/plain，少数文件管理器标成 octet-stream；EPUB 为 application/epub+zip。 */
private val IMPORT_MIME_TYPES = arrayOf("text/*", "application/epub+zip", "application/octet-stream")

/** 备份文件可选择的 MIME：JSON 或任意文本/二进制兜底，真实格式由解析与校验值判定。 */
private val BACKUP_MIME_TYPES = arrayOf("application/json", "text/*", "application/octet-stream")

/** 备份文件大小上限，避免误选超大文件导致内存占用过高。 */
private const val MAX_BACKUP_FILE_BYTES = 20 * 1024 * 1024

private fun readBackupText(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("无法打开所选文件")
    val bytes = input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_BACKUP_FILE_BYTES) throw IllegalStateException("备份文件超过 20 MB 上限")
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    }
    return bytes.toString(Charsets.UTF_8)
}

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
    val readerSettings by viewModel.readerSettings.collectAsStateWithLifecycle()
    val hasBookOverrides by viewModel.hasOpenBookOverrides.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val sourceIssues by viewModel.sourceIssues.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            val displayName = ContentUriSource.displayName(resolver, uri)
            viewModel.importBook(displayName, ContentUriSource.size(resolver, uri)) {
                ContentUriSource.openInput(resolver, uri)
            }
        }
    }
    val onImport: () -> Unit = {
        runCatching { filePicker.launch(IMPORT_MIME_TYPES) }
    }
    val onImportSample: () -> Unit = {
        viewModel.importSampleBook { context.resources.openRawResource(R.raw.sample_book) }
    }

    val exportBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            viewModel.exportBackup { result ->
                result.onSuccess { json ->
                    scope.launch {
                        val error = withContext(Dispatchers.IO) {
                            runCatching {
                                val stream = context.contentResolver.openOutputStream(uri)
                                    ?: error("无法打开输出文件")
                                stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                            }.exceptionOrNull()
                        }
                        snackbarHostState.showSnackbar(
                            if (error == null) "备份已导出" else "导出备份失败：${error.message ?: "写入文件失败"}",
                        )
                    }
                }.onFailure { error ->
                    scope.launch {
                        snackbarHostState.showSnackbar(error.message ?: "导出备份失败")
                    }
                }
            }
        }
    }
    val onExportBackup: () -> Unit = {
        runCatching { exportBackupPicker.launch("zenkit-reader-backup-${LocalDate.now()}.json") }
            .onFailure { scope.launch { snackbarHostState.showSnackbar("无法打开文件保存器：${it.message ?: "未知错误"}") } }
    }

    val importBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val read = withContext(Dispatchers.IO) { runCatching { readBackupText(context, uri) } }
                read.onSuccess { text -> viewModel.importBackup(text) }
                    .onFailure { error ->
                        snackbarHostState.showSnackbar("读取备份文件失败：${error.message ?: "无法读取"}")
                    }
            }
        }
    }
    val onImportBackup: () -> Unit = {
        runCatching { importBackupPicker.launch(BACKUP_MIME_TYPES) }
            .onFailure { scope.launch { snackbarHostState.showSnackbar("无法打开文件选择器：${it.message ?: "未知错误"}") } }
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
                sourceIssues = sourceIssues,
                onRestoreDemoSource = viewModel::restoreDemoSource,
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
                importProgress = importProgress,
                onImportSample = onImportSample,
                sourceIssues = sourceIssues,
                onRestoreDemoSource = viewModel::restoreDemoSource,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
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
                settings = readerSettings,
                snackbarHostState = snackbarHostState,
                onBack = viewModel::closeBook,
                onPrevChapter = viewModel::prevChapter,
                onNextChapter = viewModel::nextChapter,
                onPageChanged = viewModel::onPageChanged,
                onToggleBookmark = viewModel::toggleBookmark,
                onRemoveBookmark = viewModel::removeBookmark,
                onJumpToBookmark = viewModel::jumpToBookmark,
                onJumpToChapter = viewModel::jumpToChapter,
                onSettingsChange = viewModel::updateReaderSettings,
                customFonts = shelfState.customFonts,
                importingFont = shelfState.importingFont,
                onImportFont = onImportFont,
                onDeleteFont = viewModel::deleteFont,
                fontPathResolver = viewModel::fontFilePath,
                hasBookOverrides = hasBookOverrides,
                onResetReaderSettings = viewModel::resetReaderSettings,
                onGlobalSettingsChange = viewModel::updateGlobalPreferences,
                pageSteps = viewModel.pageSteps,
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
