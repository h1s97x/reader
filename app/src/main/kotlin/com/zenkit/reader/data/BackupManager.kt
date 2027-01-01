package com.zenkit.reader.data

import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookReaderOverrides
import com.zenkit.reader.domain.backup.BackupBook
import com.zenkit.reader.domain.backup.BackupBookmark
import com.zenkit.reader.domain.backup.BackupData
import com.zenkit.reader.domain.backup.BackupDecodeOutcome
import com.zenkit.reader.domain.backup.BackupGroup
import com.zenkit.reader.domain.backup.BackupProgress
import com.zenkit.reader.domain.backup.BackupSource
import com.zenkit.reader.domain.backup.ReadingBackupCodec
import com.zenkit.reader.domain.backup.bookIdentityKey
import com.zenkit.reader.domain.online.BookSourceParser
import com.zenkit.reader.domain.online.SourceParseOutcome
import kotlinx.coroutines.flow.first

/** 恢复完成后可读的统计摘要。 */
data class BackupSummary(
    val booksMatched: Int,
    val booksSkipped: Int,
    val progressRestored: Int,
    val bookmarksRestored: Int,
    val groupsRestored: Int,
    val sourcesRestored: Int,
    val sourcesSkipped: Int,
) {
    /** 面向用户的一条摘要说明。 */
    fun describe(): String = buildString {
        append("恢复完成：匹配 $booksMatched 本书")
        if (booksSkipped > 0) append("，跳过 $booksSkipped 本本机不存在的书")
        append("；进度 $progressRestored 条、书签 $bookmarksRestored 个、新建分组 $groupsRestored 个、书源 $sourcesRestored 个")
        if (sourcesSkipped > 0) append("（$sourcesSkipped 个重复或无效已跳过）")
    }
}

sealed interface BackupImportOutcome {
    data class Success(val summary: BackupSummary) : BackupImportOutcome

    data class Failure(val message: String) : BackupImportOutcome
}

/** 阅读数据备份：导出书架/进度/书签/分组/按书设置/全局设置/书源，恢复前先校验再应用。 */
interface BackupManager {
    suspend fun exportBackup(): String

    suspend fun importBackup(raw: String): BackupImportOutcome
}

class RoomBackupManager(
    private val bookDao: BookDao,
    private val progressDao: ProgressDao,
    private val bookmarkDao: BookmarkDao,
    private val groupDao: GroupDao,
    private val sourceDao: SourceDao,
    private val settingsStore: SettingsStore,
    private val transaction: suspend (suspend () -> Unit) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) : BackupManager {
    override suspend fun exportBackup(): String {
        val books = bookDao.getAllBooks()
        val progressByBook = progressDao.getAll().associateBy { it.bookId }
        val bookmarksByBook = bookmarkDao.getAll().groupBy { it.bookId }
        val groups = groupDao.getGroups()
        val groupNameById = groups.associate { it.id to it.name }
        val linksByBook = groupDao.getLinks().groupBy({ it.bookId }, { it.groupId })
        val overridesByBook = settingsStore.exportBookOverrides()
        val sources = sourceDao.getSources()
        val data = BackupData(
            settings = settingsStore.settings.first(),
            groups = groups.map { BackupGroup(name = it.name, createdAt = it.createdAt) },
            books = books.map { entity ->
                val format = runCatching { BookFormat.valueOf(entity.format) }.getOrDefault(BookFormat.TXT)
                val progress = progressByBook[entity.id]
                BackupBook(
                    title = entity.title,
                    author = entity.author,
                    format = format,
                    fileName = entity.fileName,
                    bookUrl = entity.bookUrl,
                    encoding = entity.encoding,
                    charCount = entity.charCount,
                    chapterCount = entity.chapterCount,
                    importedAt = entity.importedAt,
                    lastReadAt = entity.lastReadAt,
                    progress = progress?.let {
                        BackupProgress(
                            chapterIndex = it.chapterIndex,
                            charOffset = it.charOffset,
                            excerpt = it.excerpt,
                            percent = it.percent,
                            updatedAt = it.updatedAt,
                        )
                    },
                    bookmarks = bookmarksByBook[entity.id].orEmpty().map {
                        BackupBookmark(
                            chapterIndex = it.chapterIndex,
                            charOffset = it.charOffset,
                            excerpt = it.excerpt,
                            createdAt = it.createdAt,
                            note = it.note,
                        )
                    },
                    groupNames = linksByBook[entity.id].orEmpty()
                        .mapNotNull { groupNameById[it] }
                        .distinct(),
                    overrides = overridesByBook[entity.id],
                )
            },
            sources = sources.map {
                BackupSource(
                    sourceKey = it.sourceKey,
                    name = it.name,
                    definitionJson = it.definitionJson,
                    enabled = it.enabled,
                    builtInDemo = it.builtInDemo,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                )
            },
        )
        return ReadingBackupCodec.encode(data, now())
    }

    override suspend fun importBackup(raw: String): BackupImportOutcome {
        val decoded = when (val outcome = ReadingBackupCodec.decode(raw)) {
            is BackupDecodeOutcome.Failure -> return BackupImportOutcome.Failure(outcome.message)
            is BackupDecodeOutcome.Success -> outcome.data
        }
        var booksMatched = 0
        var booksSkipped = 0
        var progressRestored = 0
        var bookmarksRestored = 0
        var groupsRestored = 0
        var sourcesRestored = 0
        var sourcesSkipped = 0
        val overridesToApply = mutableMapOf<Long, BookReaderOverrides>()
        val matchedLocalIds = mutableSetOf<Long>()
        try {
            transaction {
                val localByIdentity = mutableMapOf<String, Long>()
                bookDao.getAllBooks().forEach { entity ->
                    val format = runCatching { BookFormat.valueOf(entity.format) }.getOrDefault(BookFormat.TXT)
                    val key = bookIdentityKey(format, entity.fileName, entity.title, entity.bookUrl)
                    localByIdentity.putIfAbsent(key, entity.id)
                }
                val groupIdsByName = mutableMapOf<String, Long>()
                groupDao.getGroups().forEach { groupIdsByName[it.name] = it.id }
                val backupGroupTimes = decoded.groups.associate { it.name to it.createdAt }

                suspend fun ensureGroup(name: String): Long {
                    groupIdsByName[name]?.let { return it }
                    val createdAt = backupGroupTimes[name] ?: now()
                    val id = groupDao.insertGroup(BookGroupEntity(name = name, createdAt = createdAt))
                    groupIdsByName[name] = id
                    groupsRestored++
                    return id
                }

                decoded.groups.forEach { group -> ensureGroup(group.name) }

                decoded.books.forEach { backupBook ->
                    val localId = localByIdentity[backupBook.identityKey()]
                    if (localId == null) {
                        booksSkipped++
                        return@forEach
                    }
                    booksMatched++
                    matchedLocalIds += localId
                    backupBook.progress?.let { progress ->
                        progressDao.upsert(
                            ReadingProgressEntity(
                                bookId = localId,
                                chapterIndex = progress.chapterIndex,
                                charOffset = progress.charOffset,
                                excerpt = progress.excerpt,
                                percent = progress.percent,
                                updatedAt = progress.updatedAt,
                            ),
                        )
                        progressRestored++
                    }
                    backupBook.lastReadAt?.let { bookDao.updateLastReadAt(localId, it) }
                    bookmarkDao.deleteForBook(localId)
                    backupBook.bookmarks.forEach { bookmark ->
                        bookmarkDao.insert(
                            BookmarkEntity(
                                bookId = localId,
                                chapterIndex = bookmark.chapterIndex,
                                charOffset = bookmark.charOffset,
                                excerpt = bookmark.excerpt,
                                createdAt = bookmark.createdAt,
                                note = bookmark.note,
                            ),
                        )
                        bookmarksRestored++
                    }
                    backupBook.groupNames.forEach { name ->
                        groupDao.insertLink(BookGroupLinkEntity(bookId = localId, groupId = ensureGroup(name)))
                    }
                    backupBook.overrides?.let { overridesToApply[localId] = it }
                }

                val existingSourceKeys = sourceDao.getSources().map { it.sourceKey }.toMutableSet()
                decoded.sources.forEach { source ->
                    val definition = when (val parsed = BookSourceParser.parse(source.definitionJson)) {
                        is SourceParseOutcome.Failure -> {
                            sourcesSkipped++
                            return@forEach
                        }
                        is SourceParseOutcome.Success -> parsed.definition
                    }
                    if (definition.sourceKey in existingSourceKeys) {
                        sourcesSkipped++
                        return@forEach
                    }
                    sourceDao.insert(
                        BookSourceEntity(
                            sourceKey = definition.sourceKey,
                            name = source.name.ifBlank { definition.name },
                            description = definition.description,
                            baseUrl = definition.baseUrl,
                            definitionJson = source.definitionJson,
                            enabled = source.enabled,
                            builtInDemo = source.builtInDemo,
                            createdAt = source.createdAt,
                            updatedAt = source.updatedAt,
                        ),
                    )
                    existingSourceKeys += definition.sourceKey
                    sourcesRestored++
                }

                settingsStore.save(decoded.settings)
                val mergedOverrides = settingsStore.exportBookOverrides()
                    .filterKeys { it !in matchedLocalIds }
                    .toMutableMap()
                mergedOverrides.putAll(overridesToApply)
                settingsStore.replaceBookOverrides(mergedOverrides)
            }
        } catch (e: Exception) {
            return BackupImportOutcome.Failure("恢复失败：${e.message ?: "未知错误"}")
        }
        return BackupImportOutcome.Success(
            BackupSummary(
                booksMatched = booksMatched,
                booksSkipped = booksSkipped,
                progressRestored = progressRestored,
                bookmarksRestored = bookmarksRestored,
                groupsRestored = groupsRestored,
                sourcesRestored = sourcesRestored,
                sourcesSkipped = sourcesSkipped,
            ),
        )
    }
}
