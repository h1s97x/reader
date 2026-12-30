package com.zenkit.reader.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zenkit.reader.data.BookFileStore
import com.zenkit.reader.data.BookRepository
import com.zenkit.reader.data.ImportOutcome
import com.zenkit.reader.data.SettingsStore
import com.zenkit.reader.data.TxtBookImporter
import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.Bookmark
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.Locator
import com.zenkit.reader.domain.ProgressCalculator
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ShelfBook
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.domain.ShelfSorter
import com.zenkit.reader.domain.ThemeMode
import com.zenkit.reader.domain.text.Paragraph
import com.zenkit.reader.domain.text.Paragraphs
import com.zenkit.reader.domain.text.TxtChapterReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

data class ShelfUiState(
    val books: List<ShelfBook> = emptyList(),
    val recentBook: ShelfBook? = null,
    val settings: ReaderSettings = ReaderSettings(),
    val importing: Boolean = false,
)

sealed interface ReaderUiState {
    data object Closed : ReaderUiState

    data object Loading : ReaderUiState

    data class Failed(val bookId: Long, val message: String) : ReaderUiState

    data class Open(
        val book: Book,
        val chapters: List<Chapter>,
        val chapterIndex: Int,
        val paragraphs: List<Paragraph>,
        val bookmarks: List<Bookmark>,
        val currentParagraphIndex: Int,
        val scrollTarget: Int,
        val scrollKey: Long,
    ) : ReaderUiState {
        val chapter: Chapter? get() = chapters.getOrNull(chapterIndex)
        val chapterTitle: String get() = chapter?.title ?: "正文"
    }
}

/**
 * 单 ViewModel 承载书架与阅读页：书架数据来自 Repository 的 Flow 组合，阅读页按章懒加载正文，
 * 滚动段落变化防抖保存进度，退出或切章立即落库。
 */
class ReaderViewModel(
    private val repository: BookRepository,
    private val settingsStore: SettingsStore,
    private val importer: TxtBookImporter,
    private val fileStore: BookFileStore,
    private val savedStateHandle: SavedStateHandle,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val importing = MutableStateFlow(false)
    private val _readerState = MutableStateFlow<ReaderUiState>(ReaderUiState.Closed)
    val readerState: StateFlow<ReaderUiState> = _readerState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val shelfState: StateFlow<ShelfUiState> = combine(
        repository.observeShelf(),
        settingsStore.settings,
        importing,
    ) { shelf, settings, isImporting ->
        val sorted = ShelfSorter.sort(shelf, settings.shelfSort)
        ShelfUiState(
            books = sorted,
            recentBook = sorted
                .filter { it.lastReadAt != null }
                .maxByOrNull { it.lastReadAt ?: Long.MIN_VALUE },
            settings = settings,
            importing = isImporting,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ShelfUiState())

    private var bookmarksJob: Job? = null
    private var saveJob: Job? = null
    private var scrollKey = 0L

    init {
        savedStateHandle.get<Long>(KEY_OPEN_BOOK_ID)?.let { openBook(it) }
    }

    // ---- 书架 ----

    fun importBook(displayName: String, openInput: () -> InputStream?) {
        if (importing.value) return
        importing.value = true
        viewModelScope.launch {
            val outcome = runCatching { importer.import(displayName, openInput) }
                .getOrElse { error -> ImportOutcome.Failure("导入失败：${error.message ?: "未知错误"}") }
            importing.value = false
            when (outcome) {
                is ImportOutcome.Success ->
                    emitMessage("已导入《${outcome.title}》：${outcome.chapterCount} 章 · ${outcome.encoding}")
                is ImportOutcome.Failure -> emitMessage(outcome.reason)
            }
        }
    }

    fun deleteBook(bookId: Long) {
        viewModelScope.launch {
            runCatching { repository.deleteBook(bookId) }
                .onSuccess { emitMessage("已删除") }
                .onFailure { emitMessage("删除失败：${it.message ?: "未知错误"}") }
        }
    }

    fun setShelfSort(sort: ShelfSort) {
        viewModelScope.launch { runCatching { settingsStore.setShelfSort(sort) } }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { runCatching { settingsStore.setThemeMode(mode) } }
    }

    fun setFontSize(size: ReaderFontSize) {
        viewModelScope.launch { runCatching { settingsStore.setFontSize(size) } }
    }

    // ---- 阅读页 ----

    fun openBook(bookId: Long) {
        val current = _readerState.value
        if (current is ReaderUiState.Open && current.book.id == bookId) return
        savedStateHandle[KEY_OPEN_BOOK_ID] = bookId
        bookmarksJob?.cancel()
        bookmarksJob = null
        saveJob?.cancel()
        _readerState.value = ReaderUiState.Loading
        viewModelScope.launch {
            val book = repository.getBook(bookId)
            if (book == null) {
                savedStateHandle[KEY_OPEN_BOOK_ID] = null
                _readerState.value = ReaderUiState.Failed(bookId, "书籍不存在或已被删除")
                return@launch
            }
            val chapters = repository.getChapters(bookId)
            if (chapters.isEmpty()) {
                _readerState.value = ReaderUiState.Failed(bookId, "章节索引为空，请删除后重新导入")
                return@launch
            }
            val saved = repository.observeProgress(bookId).first()
            val locator = saved?.locator ?: Locator.START
            val chapterIndex = locator.chapterIndex.coerceIn(0, chapters.lastIndex)
            bookmarksJob = viewModelScope.launch {
                repository.observeBookmarks(bookId).collect { list ->
                    _readerState.update { state ->
                        if (state is ReaderUiState.Open && state.book.id == bookId) {
                            state.copy(bookmarks = list)
                        } else {
                            state
                        }
                    }
                }
            }
            loadChapter(book, chapters, chapterIndex, locator.charOffset)
        }
    }

    fun closeBook() {
        val state = _readerState.value as? ReaderUiState.Open
        saveJob?.cancel()
        saveJob = null
        if (state != null) {
            val snapshot = state
            viewModelScope.launch { persistState(snapshot) }
        }
        bookmarksJob?.cancel()
        bookmarksJob = null
        savedStateHandle[KEY_OPEN_BOOK_ID] = null
        _readerState.value = ReaderUiState.Closed
    }

    /** 生命周期 onStop 时调用：取消防抖并立即保存当前位置。 */
    fun saveNow() {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        saveJob?.cancel()
        saveJob = null
        viewModelScope.launch { persistState(state) }
    }

    fun prevChapter() = moveChapter(-1)

    fun nextChapter() = moveChapter(+1)

    fun jumpToChapter(chapterIndex: Int) {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        if (chapterIndex !in state.chapters.indices || chapterIndex == state.chapterIndex) return
        loadChapter(state.book, state.chapters, chapterIndex, 0)
    }

    fun jumpToBookmark(bookmark: Bookmark) {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val chapterIndex = bookmark.locator.chapterIndex.coerceIn(0, state.chapters.lastIndex)
        loadChapter(state.book, state.chapters, chapterIndex, bookmark.locator.charOffset)
    }

    fun onVisibleParagraphChanged(index: Int) {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val clamped = index.coerceIn(0, (state.paragraphs.size - 1).coerceAtLeast(0))
        if (clamped == state.currentParagraphIndex) return
        _readerState.update { current ->
            if (current is ReaderUiState.Open && current.book.id == state.book.id &&
                current.chapterIndex == state.chapterIndex
            ) {
                current.copy(currentParagraphIndex = clamped)
            } else {
                current
            }
        }
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            persistCurrent()
        }
    }

    fun toggleBookmark() {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val paragraph = state.paragraphs.getOrNull(state.currentParagraphIndex)
        val offset = paragraph?.startOffset ?: 0
        val existing = state.bookmarks.firstOrNull {
            it.locator.chapterIndex == state.chapterIndex && it.locator.charOffset == offset
        }
        viewModelScope.launch {
            if (existing != null) {
                runCatching { repository.deleteBookmark(existing.id) }
                    .onSuccess { emitMessage("已移除书签") }
                    .onFailure { emitMessage("书签操作失败") }
            } else {
                val locator = Locator(
                    chapterIndex = state.chapterIndex,
                    charOffset = offset,
                    excerpt = paragraph?.let { Paragraphs.excerpt(it.text) } ?: "",
                )
                runCatching { repository.addBookmark(state.book.id, locator, clock()) }
                    .onSuccess { emitMessage("已添加书签") }
                    .onFailure { emitMessage("书签操作失败") }
            }
        }
    }

    fun removeBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            runCatching { repository.deleteBookmark(bookmarkId) }
                .onSuccess { emitMessage("已移除书签") }
                .onFailure { emitMessage("书签操作失败") }
        }
    }

    // ---- 内部实现 ----

    private fun moveChapter(delta: Int) {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val index = state.chapterIndex + delta
        if (index !in state.chapters.indices) return
        loadChapter(state.book, state.chapters, index, 0)
    }

    private fun loadChapter(book: Book, chapters: List<Chapter>, chapterIndex: Int, charOffset: Int) {
        saveJob?.cancel()
        saveJob = null
        viewModelScope.launch {
            val chapter = chapters.getOrNull(chapterIndex)
            if (chapter == null) {
                _readerState.value = ReaderUiState.Failed(book.id, "章节不存在")
                return@launch
            }
            val read = runCatching {
                withContext(Dispatchers.IO) {
                    TxtChapterReader(fileStore.file(book.filePath)).read(chapter)
                }
            }
            val text = read.getOrElse { error ->
                _readerState.value = ReaderUiState.Failed(book.id, "无法读取正文：${error.message ?: "文件缺失"}")
                return@launch
            }
            val paragraphs = Paragraphs.split(text)
            val target = if (charOffset > 0) Paragraphs.paragraphIndexAt(paragraphs, charOffset) else 0
            val existing = _readerState.value as? ReaderUiState.Open
            val bookmarks = if (existing != null && existing.book.id == book.id) existing.bookmarks else emptyList()
            scrollKey++
            _readerState.value = ReaderUiState.Open(
                book = book,
                chapters = chapters,
                chapterIndex = chapterIndex,
                paragraphs = paragraphs,
                bookmarks = bookmarks,
                currentParagraphIndex = target.coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0)),
                scrollTarget = target,
                scrollKey = scrollKey,
            )
            persistCurrent()
        }
    }

    private suspend fun persistCurrent() {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        persistState(state)
    }

    private suspend fun persistState(state: ReaderUiState.Open) {
        val paragraph = state.paragraphs.getOrNull(state.currentParagraphIndex)
        val charOffset = paragraph?.startOffset ?: 0
        val excerpt = paragraph?.let { Paragraphs.excerpt(it.text) } ?: ""
        val percent = ProgressCalculator.percent(state.chapters, state.chapterIndex, charOffset)
        runCatching {
            repository.saveProgress(
                bookId = state.book.id,
                locator = Locator(state.chapterIndex, charOffset, excerpt),
                percent = percent,
                now = clock(),
            )
        }
    }

    private fun emitMessage(message: String) {
        viewModelScope.launch { _messages.emit(message) }
    }

    companion object {
        const val KEY_OPEN_BOOK_ID = "open_book_id"
        private const val SAVE_DEBOUNCE_MS = 400L

        fun factory(
            repository: BookRepository,
            settingsStore: SettingsStore,
            importer: TxtBookImporter,
            fileStore: BookFileStore,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ReaderViewModel(
                    repository = repository,
                    settingsStore = settingsStore,
                    importer = importer,
                    fileStore = fileStore,
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
    }
}
