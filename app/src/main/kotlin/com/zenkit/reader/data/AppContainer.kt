package com.zenkit.reader.data

import android.content.Context
import androidx.room.withTransaction
import com.zenkit.reader.data.network.UrlConnectionHttpFetcher
import com.zenkit.reader.data.tts.AndroidTtsEngine
import com.zenkit.reader.domain.online.HttpFetcher
import com.zenkit.reader.domain.online.SourceEngine
import com.zenkit.reader.domain.tts.TtsEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: ReaderDatabase by lazy { ReaderDatabase.build(appContext) }

    val fileStore: BookFileStore by lazy { BookFileStore(appContext) }

    val fontStore: FontFileStore by lazy { FontFileStore(appContext) }

    val repository: BookRepository by lazy {
        RoomBookRepository(
            bookDao = database.bookDao(),
            chapterDao = database.chapterDao(),
            progressDao = database.progressDao(),
            bookmarkDao = database.bookmarkDao(),
            groupDao = database.groupDao(),
            onlineChapterDao = database.onlineChapterDao(),
            fileStore = fileStore,
            transaction = { block -> database.withTransaction { block() } },
        )
    }

    val groupRepository: GroupRepository by lazy {
        RoomGroupRepository(
            groupDao = database.groupDao(),
            transaction = { block -> database.withTransaction { block() } },
        )
    }

    val fontRepository: FontRepository by lazy {
        RoomFontRepository(fontDao = database.fontDao(), fontStore = fontStore)
    }

    val fontImporter: FontImporter by lazy {
        FontImporter(fontRepository = fontRepository, fontStore = fontStore)
    }

    val importer: BookImporter by lazy {
        BookImporter(
            txtImporter = TxtBookImporter(repository = repository, fileStore = fileStore),
            epubImporter = EpubBookImporter(repository = repository, fileStore = fileStore),
        )
    }

    val contentLoader: ChapterContentLoader by lazy { ChapterContentLoader(fileStore = fileStore) }

    val settingsStore: SettingsStore by lazy { SettingsStore(appContext.readerSettingsDataStore) }

    /** 每次调用创建一个新的系统 TextToSpeech 引擎实例（听书重试时由控制器重建）。 */
    val ttsEngineFactory: () -> TtsEngine = { AndroidTtsEngine(appContext) }

    private val httpFetcher: HttpFetcher by lazy { UrlConnectionHttpFetcher() }

    val sourceEngine: SourceEngine by lazy { SourceEngine(httpFetcher) }

    val sourceRepository: SourceRepository by lazy {
        RoomSourceRepository(
            sourceDao = database.sourceDao(),
            isDemoSeeded = { settingsStore.isDemoSourceSeeded() },
            markDemoSeeded = { settingsStore.markDemoSourceSeeded() },
        )
    }

    val onlineLibrary: OnlineLibraryService by lazy {
        OnlineLibraryService(
            bookRepository = repository,
            sourceRepository = sourceRepository,
            chapterDao = database.chapterDao(),
            onlineChapterDao = database.onlineChapterDao(),
            engine = sourceEngine,
        )
    }

    val backupManager: BackupManager by lazy {
        RoomBackupManager(
            bookDao = database.bookDao(),
            progressDao = database.progressDao(),
            bookmarkDao = database.bookmarkDao(),
            groupDao = database.groupDao(),
            sourceDao = database.sourceDao(),
            settingsStore = settingsStore,
            transaction = { block -> database.withTransaction { block() } },
        )
    }
}
