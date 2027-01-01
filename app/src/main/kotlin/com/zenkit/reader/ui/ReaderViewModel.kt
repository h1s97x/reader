package com.zenkit.reader.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zenkit.reader.data.BackupImportOutcome
import com.zenkit.reader.data.BackupManager
import com.zenkit.reader.data.BookImporter
import com.zenkit.reader.data.BookRepository
import com.zenkit.reader.data.ChapterContentLoader
import com.zenkit.reader.data.FontImportOutcome
import com.zenkit.reader.data.FontImporter
import com.zenkit.reader.data.FontRepository
import com.zenkit.reader.data.GroupCreateOutcome
import com.zenkit.reader.data.GroupRepository
import com.zenkit.reader.data.ImportOutcome
import com.zenkit.reader.data.LoadedChapter
import com.zenkit.reader.data.OnlineAddOutcome
import com.zenkit.reader.data.OnlineLibraryService
import com.zenkit.reader.data.SettingsStore
import com.zenkit.reader.data.SourceIssue
import com.zenkit.reader.data.SourceRepository
import com.zenkit.reader.data.SourceSaveOutcome
import com.zenkit.reader.domain.Book
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookGroup
import com.zenkit.reader.domain.BookReaderOverrides
import com.zenkit.reader.domain.Bookmark
import com.zenkit.reader.domain.BookmarkNotes
import com.zenkit.reader.domain.Chapter
import com.zenkit.reader.domain.CustomFont
import com.zenkit.reader.domain.Locator
import com.zenkit.reader.domain.ProgressCalculator
import com.zenkit.reader.domain.ReaderFontSize
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.ShelfBook
import com.zenkit.reader.domain.ShelfFilter
import com.zenkit.reader.domain.ShelfSort
import com.zenkit.reader.domain.ShelfSorter
import com.zenkit.reader.domain.ThemeMode
import com.zenkit.reader.domain.content.ChapterContent
import com.zenkit.reader.domain.content.ContentOutline
import com.zenkit.reader.domain.online.BookSource
import com.zenkit.reader.domain.online.CacheResult
import com.zenkit.reader.domain.online.DemoBookSource
import com.zenkit.reader.domain.online.OnlineSearchItem
import com.zenkit.reader.domain.online.OnlineSourceError
import com.zenkit.reader.domain.online.SourceException
import com.zenkit.reader.domain.search.BookSearchOutcome
import com.zenkit.reader.domain.search.BookSearchResult
import com.zenkit.reader.domain.search.BookSearcher
import com.zenkit.reader.domain.tts.TtsController
import com.zenkit.reader.domain.tts.TtsEngine
import com.zenkit.reader.domain.tts.TtsPauseReason
import com.zenkit.reader.domain.tts.TtsPlaybackStatus
import com.zenkit.reader.domain.tts.TtsTextSegmenter
import com.zenkit.reader.domain.tts.TtsUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    val groups: List<BookGroup> = emptyList(),
    val groupMemberships: Map<Long, Set<Long>> = emptyMap(),
    val query: String = "",
    val selectedGroupId: Long? = null,
    val customFonts: List<CustomFont> = emptyList(),
    val importingFont: Boolean = false,
    /** 首帧数据尚未从数据库与设置流加载完成。 */
    val loading: Boolean = true,
    val totalBooks: Int = 0,
    val localBooks: Int = 0,
    val onlineBooks: Int = 0,
) {
    /** 是否正在按关键词或分组筛选（筛选时隐藏「继续阅读」卡片）。 */
    val filtering: Boolean get() = query.isNotBlank() || selectedGroupId != null
}

data class BookSearchUiState(
    val visible: Boolean = false,
    val query: String = "",
    val searching: Boolean = false,
    val results: List<BookSearchResult> = emptyList(),
    val truncated: Boolean = false,
    /** 当前查询已完成过一次搜索（用于区分「还没搜」与「无结果」）。 */
    val completed: Boolean = false,
    val error: String? = null,
)

data class OnlineSearchUiState(
    val visible: Boolean = false,
    val query: String = "",
    val searching: Boolean = false,
    val results: List<OnlineSearchItem> = emptyList(),
    val errors: List<OnlineSourceError> = emptyList(),
    /** 当前查询已完成过一次搜索（用于区分「还没搜」与「无结果」）。 */
    val completed: Boolean = false,
    val error: String? = null,
    val addingUrl: String? = null,
    val addedUrls: Set<String> = emptySet(),
)

data class CacheUiState(
    val bookId: Long? = null,
    val running: Boolean = false,
    val finished: Boolean = false,
    val cached: Int = 0,
    val total: Int = 0,
    val failures: List<String> = emptyList(),
)

sealed interface ReaderUiState {
    data object Closed : ReaderUiState

    data class Loading(val message: String = "正在打开…") : ReaderUiState

    data class Failed(
        val bookId: Long,
        val message: String,
        val canRetry: Boolean = false,
    ) : ReaderUiState

    data class Open(
        val book: Book,
        val chapters: List<Chapter>,
        val chapterIndex: Int,
        val content: ChapterContent,
        val resources: Map<String, ByteArray>,
        val bookmarks: List<Bookmark>,
        val currentCharOffset: Int,
        val currentPageEndOffset: Int,
        val currentExcerpt: String,
        val targetCharOffset: Int,
        val contentKey: Long,
        /** 听书正在朗读的章节内字符偏移；未使用听书时为 null。 */
        val ttsOffset: Int? = null,
        /** 每次听书进度更新时递增，阅读页据此翻到对应页。 */
        val ttsJumpKey: Long = 0,
    ) : ReaderUiState {
        val chapter: Chapter? get() = chapters.getOrNull(chapterIndex)
        val chapterTitle: String get() = chapter?.title ?: "正文"

        /** 当前页范围内已存在的书签（页范围 [currentCharOffset, currentPageEndOffset)）。 */
        fun pageBookmark(): Bookmark? {
            val endExclusive = maxOf(currentPageEndOffset, currentCharOffset + 1)
            return bookmarks.firstOrNull {
                it.locator.chapterIndex == chapterIndex && it.locator.charOffset in currentCharOffset until endExclusive
            }
        }
    }
}

private data class ShelfBase(
    val sorted: List<ShelfBook>,
    val settings: ReaderSettings,
    val importing: Boolean,
    val groups: List<BookGroup>,
    val memberships: Map<Long, Set<Long>>,
)

private data class FailedLoad(
    val book: Book,
    val chapters: List<Chapter>,
    val chapterIndex: Int,
    val charOffset: Int,
)

/**
 * 单 ViewModel 承载书架与阅读页：书架数据来自 Repository 的 Flow 组合，阅读页按章懒加载内容
 * （TXT 字节区间 / EPUB 压缩包条目），翻页位置变化防抖保存进度，退出或切章立即落库。
 * M2 新增：书架搜索 / 分组筛选、全书正文搜索定位、自定义字体导入与选择、书签备注。
 */
class ReaderViewModel(
    private val repository: BookRepository,
    private val settingsStore: SettingsStore,
    private val importer: BookImporter,
    private val contentLoader: ChapterContentLoader,
    private val groupRepository: GroupRepository,
    private val fontRepository: FontRepository,
    private val fontImporter: FontImporter,
    private val sourceRepository: SourceRepository,
    private val onlineLibrary: OnlineLibraryService,
    private val ttsEngineFactory: () -> TtsEngine,
    private val backupManager: BackupManager,
    private val savedStateHandle: SavedStateHandle,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val importing = MutableStateFlow(false)
    private val _importProgress = MutableStateFlow<Float?>(null)

    /** 导入中的进度（0..1）；未导入时为 null。 */
    val importProgress: StateFlow<Float?> = _importProgress.asStateFlow()

    private val _readerState = MutableStateFlow<ReaderUiState>(ReaderUiState.Closed)
    val readerState: StateFlow<ReaderUiState> = _readerState.asStateFlow()

    private val _onlineSearch = MutableStateFlow(OnlineSearchUiState())
    val onlineSearch: StateFlow<OnlineSearchUiState> = _onlineSearch.asStateFlow()

    val sources: StateFlow<List<BookSource>> = sourceRepository.observeSources()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 库中数据损坏、无法参与搜索的书源及原因。 */
    val sourceIssues: StateFlow<List<SourceIssue>> = sourceRepository.observeIssues()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 当前打开书籍的独立阅读设置覆盖；null 表示跟随全局设置。 */
    private val openOverrides = MutableStateFlow<BookReaderOverrides?>(null)

    /** 当前阅读页实际生效的设置：全局设置叠加本书覆盖。 */
    val readerSettings: StateFlow<ReaderSettings> = combine(settingsStore.settings, openOverrides) { base, overrides ->
        overrides?.applyTo(base) ?: base
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ReaderSettings())

    val hasOpenBookOverrides: StateFlow<Boolean> = openOverrides.map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _pageSteps = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    /** 音量键翻页请求：+1 下一页，-1 上一页。 */
    val pageSteps: SharedFlow<Int> = _pageSteps.asSharedFlow()

    private val _cacheState = MutableStateFlow(CacheUiState())
    val cacheState: StateFlow<CacheUiState> = _cacheState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val ttsController = TtsController(
        engineFactory = ttsEngineFactory,
        onSegmentStarted = { segment, _ -> applyTtsOffset(segment.startOffset) },
        onSpokenOffset = { offset -> applyTtsOffset(offset) },
        onChapterCompleted = { onTtsChapterCompleted() },
        onNotice = { message -> emitMessage(message) },
    )
    val ttsState: StateFlow<TtsUiState> = ttsController.state

    private val shelfQuery = MutableStateFlow("")
    private val selectedGroupId = MutableStateFlow<Long?>(null)
    private val importingFont = MutableStateFlow(false)

    private val baseShelf: Flow<ShelfBase> = combine(
        repository.observeShelf(),
        settingsStore.settings,
        importing,
        groupRepository.observeGroups(),
        groupRepository.observeMemberships(),
    ) { shelf, settings, isImporting, groups, memberships ->
        ShelfBase(
            sorted = ShelfSorter.sort(shelf, settings.shelfSort),
            settings = settings,
            importing = isImporting,
            groups = groups,
            memberships = memberships,
        )
    }

    val shelfState: StateFlow<ShelfUiState> = combine(
        baseShelf,
        shelfQuery,
        selectedGroupId,
        fontRepository.observeFonts(),
        importingFont,
    ) { base, query, groupId, fonts, fontBusy ->
        val activeGroup = groupId?.takeIf { id -> base.groups.any { it.id == id } }
        val filtered = ShelfFilter.filter(base.sorted, query, activeGroup, base.memberships)
        val filtering = query.isNotBlank() || activeGroup != null
        val onlineBooks = base.sorted.count { it.book.format == BookFormat.ONLINE }
        ShelfUiState(
            books = filtered,
            recentBook = if (filtering) {
                null
            } else {
                base.sorted.filter { it.lastReadAt != null }.maxByOrNull { it.lastReadAt ?: Long.MIN_VALUE }
            },
            settings = base.settings,
            importing = base.importing,
            groups = base.groups,
            groupMemberships = base.memberships,
            query = query,
            selectedGroupId = activeGroup,
            customFonts = fonts,
            importingFont = fontBusy,
            loading = false,
            totalBooks = base.sorted.size,
            localBooks = base.sorted.size - onlineBooks,
            onlineBooks = onlineBooks,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ShelfUiState())

    private val _bookSearch = MutableStateFlow(BookSearchUiState())
    val bookSearch: StateFlow<BookSearchUiState> = _bookSearch.asStateFlow()

    private var bookmarksJob: Job? = null
    private var saveJob: Job? = null
    private var searchJob: Job? = null
    private var onlineSearchJob: Job? = null
    private var cacheJob: Job? = null
    private var lastFailedLoad: FailedLoad? = null
    private var contentKey = 0L

    /** 听书当前会话对应的章节下标；-1 表示没有进行中的听书会话。 */
    private var ttsChapterIndex = -1

    /** 听书读完当前章后正在等待加载的下一章（bookId to chapterIndex）。 */
    private var pendingTtsChapter: Pair<Long, Int>? = null

    init {
        savedStateHandle.get<Long>(KEY_OPEN_BOOK_ID)?.let { openBook(it) }
        viewModelScope.launch { runCatching { sourceRepository.ensureDemoSource() } }
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                ttsController.configure(settings.ttsSpeed, settings.ttsVoice)
            }
        }
    }

    override fun onCleared() {
        ttsController.shutdown()
        super.onCleared()
    }

    // ---- 书架 ----

    fun importBook(
        displayName: String,
        totalBytes: Long? = null,
        openInput: () -> InputStream?,
    ) {
        if (importing.value) return
        importing.value = true
        _importProgress.value = 0f
        viewModelScope.launch {
            val outcome = runCatching {
                importer.import(
                    displayName = displayName,
                    totalBytes = totalBytes,
                    onProgress = { progress -> _importProgress.value = progress },
                    openInput = openInput,
                )
            }.getOrElse { error -> ImportOutcome.Failure("导入失败：${error.message ?: "未知错误"}") }
            importing.value = false
            _importProgress.value = null
            when (outcome) {
                is ImportOutcome.Success ->
                    emitMessage("已导入《${outcome.title}》：${outcome.chapterCount} 章 · ${outcome.encoding}")
                is ImportOutcome.Failure -> emitMessage(outcome.reason)
            }
        }
    }

    /** 导入内置示例书（书架空态「看示例」入口），与本地导入走同一套分章与入库流程。 */
    fun importSampleBook(openInput: () -> InputStream?) {
        importBook(SAMPLE_BOOK_NAME, totalBytes = null, openInput = openInput)
    }

    fun deleteBook(bookId: Long) {
        viewModelScope.launch {
            runCatching { repository.deleteBook(bookId) }
                .onSuccess {
                    runCatching { settingsStore.clearBookOverrides(bookId) }
                    emitMessage("已删除")
                }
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

    /** 保存整套排版 / 主题 / 排序设置，阅读页与书架即时生效。 */
    fun updateSettings(settings: ReaderSettings) {
        viewModelScope.launch { runCatching { settingsStore.save(settings) } }
    }

    /** 只更新全局听书语速/音色，避免阅读页内按书覆盖的排版设置被写回全局。 */
    fun updateTtsSettings(settings: ReaderSettings) {
        updateGlobalPreferences(settings)
    }

    /**
     * 阅读页内修改主题、书架排序或听书参数时只回写这些全局项；
     * 排版/背景/亮度等按书覆盖字段保持不变，不会污染全局设置。
     */
    fun updateGlobalPreferences(settings: ReaderSettings) {
        viewModelScope.launch {
            val current = currentSettings()
            runCatching {
                settingsStore.save(
                    current.copy(
                        themeMode = settings.themeMode,
                        shelfSort = settings.shelfSort,
                        ttsSpeed = settings.ttsSpeed,
                        ttsVoice = settings.ttsVoice,
                    ),
                )
            }
        }
    }

    /** 阅读页内修改排版/背景/亮度/翻页方式：只保存为本书的独立覆盖，不影响全局设置。 */
    fun updateReaderSettings(settings: ReaderSettings) {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val overrides = BookReaderOverrides.fromSettings(settings)
        openOverrides.value = overrides
        viewModelScope.launch {
            runCatching { settingsStore.saveBookOverrides(state.book.id, overrides) }
                .onFailure { emitMessage("保存本书设置失败：${it.message ?: "未知错误"}") }
        }
    }

    /** 清除当前书籍的独立覆盖，恢复跟随全局设置。 */
    fun resetReaderSettings() {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        openOverrides.value = null
        viewModelScope.launch {
            runCatching { settingsStore.clearBookOverrides(state.book.id) }
                .onSuccess { emitMessage("已恢复全局阅读设置") }
                .onFailure { emitMessage("恢复全局设置失败：${it.message ?: "未知错误"}") }
        }
    }

    /** 音量键翻页：仅阅读页打开且已启用开关时消费按键并发出翻页请求。 */
    fun consumeVolumeKey(direction: Int, repeat: Boolean = false): Boolean {
        if (_readerState.value !is ReaderUiState.Open) return false
        val effective = effectiveSettings()
        if (!effective.volumeKeyPaging) return false
        if (!repeat) _pageSteps.tryEmit(direction)
        return true
    }

    /** 当前是否由应用接管音量键（阅读页打开且开启了音量键翻页）。 */
    fun isVolumeKeyPagingActive(): Boolean {
        if (_readerState.value !is ReaderUiState.Open) return false
        return effectiveSettings().volumeKeyPaging
    }

    private fun effectiveSettings(): ReaderSettings {
        val base = shelfState.value.settings
        return openOverrides.value?.applyTo(base) ?: base
    }

    // ---- 数据备份 ----

    /** 导出阅读数据备份文本（JSON 信封，含版本与校验和）。 */
    fun exportBackup(onReady: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { backupManager.exportBackup() } }
            onReady(result)
        }
    }

    /** 校验并恢复备份；校验不通过时不改动任何本机数据，只返回可读原因。 */
    fun importBackup(raw: String, onResult: (BackupImportOutcome) -> Unit = {}) {
        viewModelScope.launch {
            val outcome = runCatching { withContext(Dispatchers.IO) { backupManager.importBackup(raw) } }
                .getOrElse { error -> BackupImportOutcome.Failure("恢复失败：${error.message ?: "未知错误"}") }
            when (outcome) {
                is BackupImportOutcome.Success -> emitMessage(outcome.summary.describe())
                is BackupImportOutcome.Failure -> emitMessage(outcome.message)
            }
            onResult(outcome)
        }
    }

    fun updateShelfQuery(query: String) {
        shelfQuery.value = query
    }

    fun selectGroup(groupId: Long?) {
        selectedGroupId.value = groupId
    }

    /** 创建分组；[assignToBookId] 非空时同时把该书归入新分组（用于书籍归类弹窗内直接新建）。 */
    fun createGroup(
        rawName: String,
        assignToBookId: Long? = null,
        onResult: (GroupCreateOutcome) -> Unit = {},
    ) {
        viewModelScope.launch {
            val outcome = runCatching { groupRepository.createGroup(rawName, clock()) }
                .getOrElse { error ->
                    GroupCreateOutcome.Rejected("创建分组失败：${error.message ?: "未知错误"}")
                }
            if (outcome is GroupCreateOutcome.Created) {
                if (assignToBookId != null) {
                    runCatching { groupRepository.setBookGroup(assignToBookId, outcome.group.id, true) }
                    emitMessage("已创建分组「${outcome.group.name}」并归类")
                } else {
                    emitMessage("已创建分组「${outcome.group.name}」")
                }
            } else if (outcome is GroupCreateOutcome.Rejected) {
                emitMessage(outcome.message)
            }
            onResult(outcome)
        }
    }

    fun deleteGroup(groupId: Long) {
        viewModelScope.launch {
            runCatching { groupRepository.deleteGroup(groupId) }
                .onSuccess {
                    if (selectedGroupId.value == groupId) selectedGroupId.value = null
                    emitMessage("已删除分组")
                }
                .onFailure { emitMessage("删除分组失败：${it.message ?: "未知错误"}") }
        }
    }

    fun setBookGroup(bookId: Long, groupId: Long, member: Boolean) {
        viewModelScope.launch {
            runCatching { groupRepository.setBookGroup(bookId, groupId, member) }
                .onFailure { emitMessage("归类失败：${it.message ?: "未知错误"}") }
        }
    }

    // ---- 自定义字体 ----

    fun importFont(displayName: String, openInput: () -> InputStream?) {
        if (importingFont.value) return
        importingFont.value = true
        viewModelScope.launch {
            val outcome = runCatching { fontImporter.import(displayName, openInput) }
                .getOrElse { error -> FontImportOutcome.Failure("字体导入失败：${error.message ?: "未知错误"}") }
            when (outcome) {
                is FontImportOutcome.Success -> {
                    val current = currentSettings()
                    val saved = runCatching { settingsStore.save(current.copy(customFontId = outcome.font.id)) }.isSuccess
                    val openState = _readerState.value as? ReaderUiState.Open
                    val currentOverride = openOverrides.value
                    if (openState != null && currentOverride != null) {
                        val updated = currentOverride.copy(customFontId = outcome.font.id)
                        runCatching { settingsStore.saveBookOverrides(openState.book.id, updated) }
                        openOverrides.value = updated
                    }
                    if (saved) {
                        emitMessage("已导入并启用字体「${outcome.font.name}」")
                    } else {
                        emitMessage("字体「${outcome.font.name}」已导入，但保存选择失败")
                    }
                }
                is FontImportOutcome.Failure -> emitMessage(outcome.message)
            }
            importingFont.value = false
        }
    }

    fun deleteFont(fontId: Long) {
        viewModelScope.launch {
            runCatching { fontRepository.deleteFont(fontId) }
                .onSuccess {
                    val current = currentSettings()
                    if (current.customFontId == fontId) {
                        runCatching { settingsStore.save(current.copy(customFontId = null)) }
                    }
                    val openState = _readerState.value as? ReaderUiState.Open
                    val currentOverride = openOverrides.value
                    if (openState != null && currentOverride?.customFontId == fontId) {
                        val updated = currentOverride.copy(customFontId = null)
                        runCatching { settingsStore.saveBookOverrides(openState.book.id, updated) }
                        openOverrides.value = updated
                    }
                    emitMessage("已删除字体")
                }
                .onFailure { emitMessage("删除字体失败：${it.message ?: "未知错误"}") }
        }
    }

    /** 读取最新持久化设置，避免与刚发起的其它设置保存竞争时丢失字段。 */
    private suspend fun currentSettings(): ReaderSettings =
        runCatching { settingsStore.settings.first() }.getOrElse { shelfState.value.settings }

    fun fontFilePath(font: CustomFont): String = fontRepository.filePath(font)

    // ---- 在线搜索与书源管理 ----

    fun openOnlineSearch() {
        onlineSearchJob?.cancel()
        onlineSearchJob = null
        _onlineSearch.value = OnlineSearchUiState(visible = true)
    }

    fun closeOnlineSearch() {
        onlineSearchJob?.cancel()
        onlineSearchJob = null
        _onlineSearch.value = OnlineSearchUiState()
    }

    fun updateOnlineQuery(query: String) {
        if (_onlineSearch.value.searching) {
            onlineSearchJob?.cancel()
            onlineSearchJob = null
        }
        _onlineSearch.update { it.copy(query = query, searching = false, error = null) }
    }

    fun submitOnlineSearch() {
        val keyword = _onlineSearch.value.query.trim()
        if (keyword.isEmpty()) {
            _onlineSearch.update { it.copy(error = "请输入书名或作者关键词") }
            return
        }
        onlineSearchJob?.cancel()
        _onlineSearch.update {
            it.copy(
                searching = true,
                results = emptyList(),
                errors = emptyList(),
                completed = false,
                error = null,
            )
        }
        onlineSearchJob = viewModelScope.launch {
            val outcome = try {
                withContext(Dispatchers.IO) { onlineLibrary.search(keyword) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _onlineSearch.update { current ->
                    if (current.query.trim() == keyword) {
                        current.copy(
                            searching = false,
                            completed = true,
                            error = "搜索失败：${e.message ?: "未知错误"}",
                        )
                    } else {
                        current
                    }
                }
                return@launch
            }
            _onlineSearch.update { current ->
                if (!current.visible || current.query.trim() != keyword) {
                    current
                } else {
                    current.copy(
                        searching = false,
                        results = outcome.items,
                        errors = outcome.errors,
                        completed = true,
                        error = null,
                    )
                }
            }
        }
    }

    fun addOnlineItem(item: OnlineSearchItem) {
        val state = _onlineSearch.value
        if (state.addingUrl != null || item.bookUrl in state.addedUrls) return
        _onlineSearch.update { it.copy(addingUrl = item.bookUrl) }
        viewModelScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) { onlineLibrary.addOnlineBook(item) }
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                OnlineAddOutcome.Failure("加入书架失败：${error.message ?: "未知错误"}")
            }
            _onlineSearch.update { current ->
                if (outcome is OnlineAddOutcome.Success) {
                    current.copy(addingUrl = null, addedUrls = current.addedUrls + item.bookUrl)
                } else {
                    current.copy(addingUrl = null)
                }
            }
            when (outcome) {
                is OnlineAddOutcome.Success ->
                    emitMessage("已加入书架《${item.title}》：${outcome.chapterCount} 章")
                is OnlineAddOutcome.Failure -> emitMessage(outcome.message)
            }
        }
    }

    fun importSource(raw: String, onResult: (SourceSaveOutcome) -> Unit = {}) {
        viewModelScope.launch {
            val outcome = runCatching { sourceRepository.importSource(raw) }
                .getOrElse { error -> SourceSaveOutcome.Failure("导入失败：${error.message ?: "未知错误"}") }
            if (outcome is SourceSaveOutcome.Success) {
                emitMessage("已导入书源「${outcome.source.definition.name}」")
            }
            onResult(outcome)
        }
    }

    fun updateSource(sourceId: Long, raw: String, onResult: (SourceSaveOutcome) -> Unit = {}) {
        viewModelScope.launch {
            val outcome = runCatching { sourceRepository.updateSource(sourceId, raw) }
                .getOrElse { error -> SourceSaveOutcome.Failure("保存失败：${error.message ?: "未知错误"}") }
            if (outcome is SourceSaveOutcome.Success) {
                emitMessage("已保存书源「${outcome.source.definition.name}」")
            }
            onResult(outcome)
        }
    }

    fun setSourceEnabled(sourceId: Long, enabled: Boolean) {
        viewModelScope.launch {
            runCatching { sourceRepository.setEnabled(sourceId, enabled) }
                .onFailure { emitMessage("切换书源状态失败：${it.message ?: "未知错误"}") }
        }
    }

    fun deleteSource(sourceId: Long) {
        viewModelScope.launch {
            runCatching { sourceRepository.deleteSource(sourceId) }
                .onSuccess { emitMessage("已删除书源") }
                .onFailure { emitMessage("删除书源失败：${it.message ?: "未知错误"}") }
        }
    }

    /** 书源为空或误删时一键恢复内置示例书源。 */
    fun restoreDemoSource() {
        viewModelScope.launch {
            val exists = sourceRepository.listSources().any { it.definition.sourceKey == DemoBookSource.SOURCE_KEY }
            if (exists) {
                emitMessage("示例书源已在书源列表中")
                return@launch
            }
            val outcome = runCatching { sourceRepository.importSource(DemoBookSource.JSON, builtInDemo = true) }
                .getOrElse { error -> SourceSaveOutcome.Failure("恢复示例书源失败：${error.message ?: "未知错误"}") }
            when (outcome) {
                is SourceSaveOutcome.Success -> emitMessage("已恢复示例书源「${outcome.source.definition.name}」")
                is SourceSaveOutcome.Failure -> emitMessage(outcome.message)
            }
        }
    }

    // ---- 在线阅读缓存 ----

    fun cacheCurrentBook() {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val book = state.book
        if (book.format != BookFormat.ONLINE) return
        if (_cacheState.value.running) return
        cacheJob?.cancel()
        _cacheState.value = CacheUiState(bookId = book.id, running = true)
        cacheJob = viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    onlineLibrary.cacheBook(book.id) { cached, total ->
                        _cacheState.update { current ->
                            if (current.bookId == book.id) current.copy(cached = cached, total = total) else current
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CacheResult(total = 0, cached = 0, failures = listOf("缓存失败：${e.message ?: "未知错误"}"))
            }
            _cacheState.value = CacheUiState(
                bookId = book.id,
                running = false,
                finished = true,
                cached = result.cached,
                total = result.total,
                failures = result.failures,
            )
            val message = if (result.failures.isEmpty()) {
                "已缓存全部 ${result.cached}/${result.total} 章，可离线阅读"
            } else {
                "已缓存 ${result.cached}/${result.total} 章，${result.failures.size} 章失败"
            }
            emitMessage(message)
        }
    }

    // ---- 听书（TTS） ----

    /** 预检系统语音引擎是否可用并获取音色列表（打开听书面板或设置页时调用）。 */
    fun prepareTts() {
        ttsController.ensureEngine()
    }

    /** 重新检测 / 初始化系统语音引擎；若此前是因引擎缺失导致播放失败，恢复后自动继续朗读。 */
    fun retryTts() {
        ttsController.retryEngine()
    }

    /** 播放 / 暂停 / 继续当前章节朗读；无会话（首次或已停止）时从当前阅读位置开始。 */
    fun toggleTts() {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        when (ttsController.state.value.status) {
            TtsPlaybackStatus.Speaking -> ttsController.pause(TtsPauseReason.USER)
            TtsPlaybackStatus.Paused -> {
                if (ttsChapterIndex != state.chapterIndex) startTts(state) else ttsController.play()
            }

            TtsPlaybackStatus.Preparing -> Unit
            TtsPlaybackStatus.Idle, TtsPlaybackStatus.Unavailable -> startTts(state)
        }
    }

    fun stopTts() {
        stopTtsInternal()
    }

    fun ttsPrevSegment() {
        ttsController.prevSegment()
    }

    fun ttsNextSegment() {
        ttsController.nextSegment()
    }

    /** 生命周期 onStop 时调用：朗读或准备中自动暂停，并立即保存阅读进度。 */
    fun onAppStopped() {
        when (ttsController.state.value.status) {
            TtsPlaybackStatus.Speaking -> ttsController.pause(TtsPauseReason.BACKGROUND)
            TtsPlaybackStatus.Preparing -> {
                if (pendingTtsChapter != null) {
                    // 正在为自动接下一章加载内容：直接结束听书，回到前台后需重新开始。
                    stopTtsInternal()
                } else {
                    ttsController.pause(TtsPauseReason.BACKGROUND)
                }
            }

            else -> Unit
        }
        saveNow()
    }

    private fun startTts(state: ReaderUiState.Open) {
        val segments = TtsTextSegmenter.segment(state.content.blocks)
        if (segments.isEmpty()) {
            emitMessage("当前章节没有可朗读的正文")
            return
        }
        val startIndex = TtsTextSegmenter.segmentIndexForOffset(segments, state.currentCharOffset)
        pendingTtsChapter = null
        ttsChapterIndex = state.chapterIndex
        ttsController.openSession(state.chapterTitle, segments, startIndex, autoPlay = true)
    }

    private fun stopTtsInternal() {
        pendingTtsChapter = null
        ttsChapterIndex = -1
        ttsController.stop()
    }

    /** 朗读位置变化时同步阅读进度：更新当前字符偏移、摘录并防抖保存；阅读页据 ttsJumpKey 翻到对应页。 */
    private fun applyTtsOffset(offset: Int) {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        if (state.chapterIndex != ttsChapterIndex) return
        val blocks = state.content.blocks
        val target = ContentOutline.clampOffset(blocks, offset)
        if (target == state.ttsOffset) return
        val excerpt = ContentOutline.excerptAt(blocks, target)
        _readerState.update { current ->
            if (current is ReaderUiState.Open && current.book.id == state.book.id &&
                current.chapterIndex == state.chapterIndex && current.contentKey == state.contentKey
            ) {
                current.copy(
                    currentCharOffset = target,
                    currentExcerpt = excerpt,
                    ttsOffset = target,
                    ttsJumpKey = current.ttsJumpKey + 1,
                )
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

    /** 当前章节读完后自动加载下一章继续朗读；已是最后一章则结束听书并提示。 */
    private fun onTtsChapterCompleted() {
        val state = _readerState.value as? ReaderUiState.Open
        if (state == null) {
            stopTtsInternal()
            return
        }
        val nextIndex = state.chapterIndex + 1
        if (nextIndex !in state.chapters.indices) {
            stopTtsInternal()
            emitMessage("已读完最后一章，听书结束")
            return
        }
        pendingTtsChapter = state.book.id to nextIndex
        loadChapter(state.book, state.chapters, nextIndex, 0, fromTts = true)
    }

    private fun handleTtsChapterLoadFailure() {
        stopTtsInternal()
        emitMessage("下一章加载失败，听书已停止")
    }

    // ---- 阅读页 ----

    fun openBook(bookId: Long) {
        val current = _readerState.value
        if (current is ReaderUiState.Open && current.book.id == bookId) return
        stopTtsInternal()
        savedStateHandle[KEY_OPEN_BOOK_ID] = bookId
        bookmarksJob?.cancel()
        bookmarksJob = null
        saveJob?.cancel()
        closeSearchInternal()
        lastFailedLoad = null
        _cacheState.value = CacheUiState()
        openOverrides.value = null
        _readerState.value = ReaderUiState.Loading()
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
            openOverrides.value = runCatching { settingsStore.readBookOverrides(bookId) }.getOrNull()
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
        stopTtsInternal()
        saveJob?.cancel()
        saveJob = null
        if (state != null) {
            val snapshot = state
            viewModelScope.launch { persistState(snapshot) }
        }
        bookmarksJob?.cancel()
        bookmarksJob = null
        cacheJob?.cancel()
        cacheJob = null
        lastFailedLoad = null
        _cacheState.value = CacheUiState()
        closeSearchInternal()
        openOverrides.value = null
        savedStateHandle[KEY_OPEN_BOOK_ID] = null
        _readerState.value = ReaderUiState.Closed
    }

    /** 在线章节加载失败后重试同一章节。 */
    fun retryLoad() {
        val request = lastFailedLoad ?: return
        val current = _readerState.value as? ReaderUiState.Failed ?: return
        if (!current.canRetry) return
        lastFailedLoad = null
        _cacheState.update { if (it.bookId == request.book.id) it else CacheUiState() }
        loadChapter(request.book, request.chapters, request.chapterIndex, request.charOffset)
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

    /** 打开正文搜索弹窗并清空上一次的结果。 */
    fun openSearch() {
        if (_readerState.value !is ReaderUiState.Open) return
        closeSearchInternal()
        _bookSearch.value = BookSearchUiState(visible = true)
    }

    fun closeSearch() {
        closeSearchInternal()
    }

    private fun closeSearchInternal() {
        searchJob?.cancel()
        searchJob = null
        _bookSearch.value = BookSearchUiState()
    }

    fun updateSearchQuery(query: String) {
        _bookSearch.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = null
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            _bookSearch.update {
                it.copy(searching = false, results = emptyList(), truncated = false, completed = false, error = null)
            }
            return
        }
        _bookSearch.update { it.copy(searching = true, error = null) }
        val book = state.book
        val chapters = state.chapters
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val outcome = try {
                withContext(Dispatchers.IO) { searchInBook(book, chapters, keyword) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bookSearch.update { current ->
                    if (current.query.trim() == keyword) {
                        current.copy(
                            searching = false,
                            results = emptyList(),
                            truncated = false,
                            completed = true,
                            error = "搜索失败：${e.message ?: "章节读取失败"}",
                        )
                    } else {
                        current
                    }
                }
                return@launch
            }
            _bookSearch.update { current ->
                if (!current.visible || current.query.trim() != keyword ||
                    (_readerState.value as? ReaderUiState.Open)?.book?.id != book.id
                ) {
                    current
                } else {
                    current.copy(
                        searching = false,
                        results = outcome.results,
                        truncated = outcome.truncated,
                        completed = true,
                        error = null,
                    )
                }
            }
        }
    }

    private suspend fun searchInBook(book: Book, chapters: List<Chapter>, keyword: String): BookSearchOutcome {
        if (book.format == BookFormat.ONLINE) {
            val cachedTexts = HashMap<Int, String>()
            for (chapter in chapters) {
                onlineLibrary.loadCachedText(book.id, chapter.index)?.let { cachedTexts[chapter.index] = it }
            }
            if (cachedTexts.size < chapters.size) {
                throw SourceException(
                    "在线书籍需先缓存整本后才能全文搜索（已缓存 ${cachedTexts.size}/${chapters.size} 章），" +
                        "请点击阅读页右上角缓存整本",
                )
            }
            return BookSearcher.search(keyword, chapters) { chapter ->
                cachedTexts[chapter.index]?.let { ChapterContent.fromPlainText(it).blocks } ?: emptyList()
            }
        }
        var loadedAny = false
        var lastError: Exception? = null
        val outcome = BookSearcher.search(keyword, chapters) { chapter ->
            try {
                val blocks = contentLoader.loadForSearch(book, chapter).blocks
                loadedAny = true
                blocks
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                emptyList()
            }
        }
        if (!loadedAny) lastError?.let { throw it }
        return outcome
    }

    fun jumpToSearchResult(result: BookSearchResult) {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val chapterIndex = result.chapterIndex.coerceIn(0, state.chapters.lastIndex)
        closeSearchInternal()
        loadChapter(state.book, state.chapters, chapterIndex, result.charOffset)
    }

    /** 阅读页分页完成后回调：报告当前页起止字符偏移，更新摘录并防抖保存进度。 */
    fun onPageChanged(startOffset: Int, endOffset: Int) {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val blocks = state.content.blocks
        val start = ContentOutline.clampOffset(blocks, startOffset)
        val end = ContentOutline.clampOffset(blocks, endOffset).coerceAtLeast(start)
        if (start == state.currentCharOffset && end == state.currentPageEndOffset) return
        val excerpt = ContentOutline.excerptAt(blocks, start)
        _readerState.update { current ->
            if (current is ReaderUiState.Open && current.book.id == state.book.id &&
                current.chapterIndex == state.chapterIndex && current.contentKey == state.contentKey
            ) {
                current.copy(
                    currentCharOffset = start,
                    currentPageEndOffset = end,
                    currentExcerpt = excerpt,
                )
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

    /** 当前页已有书签则移除，否则在当前页起始偏移添加书签。 */
    fun toggleBookmark() {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        val existing = state.pageBookmark()
        viewModelScope.launch {
            if (existing != null) {
                runCatching { repository.deleteBookmark(existing.id) }
                    .onSuccess { emitMessage("已移除书签") }
                    .onFailure { emitMessage("书签操作失败") }
            } else {
                val offset = ContentOutline.clampOffset(state.content.blocks, state.currentCharOffset)
                val excerpt = state.currentExcerpt.ifBlank {
                    ContentOutline.excerptAt(state.content.blocks, offset)
                }
                val locator = Locator(
                    chapterIndex = state.chapterIndex,
                    charOffset = offset,
                    excerpt = excerpt,
                )
                runCatching { repository.addBookmark(state.book.id, locator, clock()) }
                    .onSuccess { emitMessage("已添加书签") }
                    .onFailure { emitMessage("书签操作失败") }
            }
        }
    }

    fun updateBookmarkNote(bookmarkId: Long, note: String) {
        val normalized = BookmarkNotes.normalize(note)
        viewModelScope.launch {
            runCatching { repository.updateBookmarkNote(bookmarkId, normalized) }
                .onSuccess { emitMessage(if (normalized.isEmpty()) "已清空备注" else "已保存备注") }
                .onFailure { emitMessage("备注保存失败") }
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

    private fun loadChapter(
        book: Book,
        chapters: List<Chapter>,
        chapterIndex: Int,
        charOffset: Int,
        fromTts: Boolean = false,
    ) {
        if (!fromTts) stopTtsInternal()
        saveJob?.cancel()
        saveJob = null
        val online = book.format == BookFormat.ONLINE
        if (online) {
            _readerState.value = ReaderUiState.Loading("正在加载在线章节…")
        }
        viewModelScope.launch {
            val chapter = chapters.getOrNull(chapterIndex)
            if (chapter == null) {
                if (fromTts) handleTtsChapterLoadFailure()
                _readerState.value = ReaderUiState.Failed(book.id, "章节不存在")
                return@launch
            }
            if (online) {
                val loaded = try {
                    withContext(Dispatchers.IO) {
                        val text = onlineLibrary.loadChapterText(book, chapter)
                        LoadedChapter(ChapterContent.fromPlainText(text))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (fromTts) handleTtsChapterLoadFailure()
                    lastFailedLoad = FailedLoad(book, chapters, chapterIndex, charOffset)
                    _readerState.value = ReaderUiState.Failed(
                        bookId = book.id,
                        message = "在线章节加载失败：${e.message ?: "请检查网络或书源规则"}",
                        canRetry = true,
                    )
                    return@launch
                }
                showLoadedChapter(book, chapters, chapterIndex, charOffset, loaded, fromTts = fromTts)
                return@launch
            }
            val loaded = runCatching {
                withContext(Dispatchers.IO) { contentLoader.load(book, chapter) }
            }.getOrElse { error ->
                if (fromTts) handleTtsChapterLoadFailure()
                _readerState.value = ReaderUiState.Failed(book.id, "无法读取正文：${error.message ?: "文件缺失"}")
                return@launch
            }
            showLoadedChapter(book, chapters, chapterIndex, charOffset, loaded, fromTts = fromTts)
        }
    }

    private suspend fun showLoadedChapter(
        book: Book,
        chapters: List<Chapter>,
        chapterIndex: Int,
        charOffset: Int,
        loaded: LoadedChapter,
        fromTts: Boolean = false,
    ) {
        val content = loaded.content
        val target = if (charOffset > 0) ContentOutline.clampOffset(content.blocks, charOffset) else 0
        val excerpt = ContentOutline.excerptAt(content.blocks, target)
        val existing = _readerState.value as? ReaderUiState.Open
        val bookmarks = if (existing != null && existing.book.id == book.id) existing.bookmarks else emptyList()
        contentKey++
        _readerState.value = ReaderUiState.Open(
            book = book,
            chapters = chapters,
            chapterIndex = chapterIndex,
            content = content,
            resources = loaded.resources,
            bookmarks = bookmarks,
            currentCharOffset = target,
            currentPageEndOffset = target,
            currentExcerpt = excerpt,
            targetCharOffset = target,
            contentKey = contentKey,
        )
        persistCurrent()
        if (fromTts && pendingTtsChapter == (book.id to chapterIndex)) {
            pendingTtsChapter = null
            val title = chapters.getOrNull(chapterIndex)?.title ?: "正文"
            val segments = TtsTextSegmenter.segment(content.blocks)
            if (segments.isEmpty()) {
                ttsChapterIndex = -1
                ttsController.stop()
                emitMessage("下一章没有可朗读的正文，听书已停止")
            } else {
                ttsChapterIndex = chapterIndex
                ttsController.continueNextChapter(title, segments)
            }
        }
    }

    private suspend fun persistCurrent() {
        val state = _readerState.value as? ReaderUiState.Open ?: return
        persistState(state)
    }

    private suspend fun persistState(state: ReaderUiState.Open) {
        val charOffset = ContentOutline.clampOffset(state.content.blocks, state.currentCharOffset)
        val excerpt = state.currentExcerpt.ifBlank { ContentOutline.excerptAt(state.content.blocks, charOffset) }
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
        const val SAMPLE_BOOK_NAME = "示例书·阅读入门.txt"
        private const val SAVE_DEBOUNCE_MS = 400L
        private const val SEARCH_DEBOUNCE_MS = 250L

        fun factory(
            repository: BookRepository,
            settingsStore: SettingsStore,
            importer: BookImporter,
            contentLoader: ChapterContentLoader,
            groupRepository: GroupRepository,
            fontRepository: FontRepository,
            fontImporter: FontImporter,
            sourceRepository: SourceRepository,
            onlineLibrary: OnlineLibraryService,
            ttsEngineFactory: () -> TtsEngine,
            backupManager: BackupManager,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ReaderViewModel(
                    repository = repository,
                    settingsStore = settingsStore,
                    importer = importer,
                    contentLoader = contentLoader,
                    groupRepository = groupRepository,
                    fontRepository = fontRepository,
                    fontImporter = fontImporter,
                    sourceRepository = sourceRepository,
                    onlineLibrary = onlineLibrary,
                    ttsEngineFactory = ttsEngineFactory,
                    backupManager = backupManager,
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
    }
}
