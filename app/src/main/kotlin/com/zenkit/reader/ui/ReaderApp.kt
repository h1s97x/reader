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

@Composable
fun ReaderApp(viewModel: ReaderViewModel) {
    val shelfState by viewModel.shelfState.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()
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

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    when (val reader = readerState) {
        ReaderUiState.Closed -> BookshelfScreen(
            state = shelfState,
            snackbarHostState = snackbarHostState,
            onImport = onImport,
            onOpenBook = viewModel::openBook,
            onDeleteBook = viewModel::deleteBook,
            onSettingsChange = viewModel::updateSettings,
        )

        ReaderUiState.Loading -> ReaderLoadingScreen()

        is ReaderUiState.Failed -> {
            BackHandler { viewModel.closeBook() }
            ReaderFailedScreen(
                message = reader.message,
                onBack = viewModel::closeBook,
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
            )
        }
    }
}
