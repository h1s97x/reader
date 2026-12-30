package com.zenkit.reader.data

import android.content.Context
import androidx.room.withTransaction

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: ReaderDatabase by lazy { ReaderDatabase.build(appContext) }

    val fileStore: BookFileStore by lazy { BookFileStore(appContext) }

    val repository: BookRepository by lazy {
        RoomBookRepository(
            bookDao = database.bookDao(),
            chapterDao = database.chapterDao(),
            progressDao = database.progressDao(),
            bookmarkDao = database.bookmarkDao(),
            fileStore = fileStore,
            transaction = { block -> database.withTransaction { block() } },
        )
    }

    val importer: TxtBookImporter by lazy {
        TxtBookImporter(repository = repository, fileStore = fileStore)
    }

    val settingsStore: SettingsStore by lazy { SettingsStore(appContext.readerSettingsDataStore) }
}
