package com.zenkit.reader.data

import com.zenkit.reader.domain.online.BookSource
import com.zenkit.reader.domain.online.BookSourceParser
import com.zenkit.reader.domain.online.DemoBookSource
import com.zenkit.reader.domain.online.SourceParseOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed interface SourceSaveOutcome {
    data class Success(val source: BookSource) : SourceSaveOutcome

    data class Failure(val message: String) : SourceSaveOutcome
}

/** 库中已保存但无法解析的书源：不再静默隐藏，向用户展示可读原因并允许删除。 */
data class SourceIssue(
    val sourceId: Long,
    val sourceKey: String,
    val name: String,
    val message: String,
    val updatedAt: Long,
)

/** 书源管理入口：导入校验、编辑、启停与删除。 */
interface SourceRepository {
    fun observeSources(): Flow<List<BookSource>>

    /** 观察库中数据损坏、无法参与搜索的书源及其原因。 */
    fun observeIssues(): Flow<List<SourceIssue>>

    suspend fun getSource(sourceId: Long): BookSource?

    suspend fun listSources(): List<BookSource>

    suspend fun importSource(raw: String, builtInDemo: Boolean = false): SourceSaveOutcome

    suspend fun updateSource(sourceId: Long, raw: String): SourceSaveOutcome

    suspend fun setEnabled(sourceId: Long, enabled: Boolean)

    suspend fun deleteSource(sourceId: Long)

    /** 首次启动且没有任何书源时写入内置示例书源；用户删除后不会再次自动恢复。 */
    suspend fun ensureDemoSource()
}

class RoomSourceRepository(
    private val sourceDao: SourceDao,
    private val isDemoSeeded: suspend () -> Boolean,
    private val markDemoSeeded: suspend () -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) : SourceRepository {
    override fun observeSources(): Flow<List<BookSource>> =
        sourceDao.observeSources().map { list -> list.mapNotNull { it.toDomain() } }

    override fun observeIssues(): Flow<List<SourceIssue>> = sourceDao.observeSources().map { list ->
        list.mapNotNull { entity ->
            when (val outcome = BookSourceParser.parse(entity.definitionJson)) {
                is SourceParseOutcome.Failure -> SourceIssue(
                    sourceId = entity.id,
                    sourceKey = entity.sourceKey,
                    name = entity.name.ifBlank { entity.sourceKey },
                    message = outcome.message,
                    updatedAt = entity.updatedAt,
                )
                is SourceParseOutcome.Success -> null
            }
        }
    }

    override suspend fun getSource(sourceId: Long): BookSource? = sourceDao.getSource(sourceId)?.toDomain()

    override suspend fun listSources(): List<BookSource> = sourceDao.getSources().mapNotNull { it.toDomain() }

    override suspend fun importSource(raw: String, builtInDemo: Boolean): SourceSaveOutcome {
        val definition = when (val outcome = BookSourceParser.parse(raw)) {
            is SourceParseOutcome.Success -> outcome.definition
            is SourceParseOutcome.Failure -> return SourceSaveOutcome.Failure(outcome.message)
        }
        val duplicate = sourceDao.getSourceByKey(definition.sourceKey)
        if (duplicate != null) {
            return SourceSaveOutcome.Failure("已存在相同 id 的书源：${definition.sourceKey}")
        }
        val timestamp = now()
        val source = BookSource(
            id = 0L,
            definition = definition,
            enabled = true,
            builtInDemo = builtInDemo,
            createdAt = timestamp,
            updatedAt = timestamp,
        )
        val id = sourceDao.insert(source.toEntity())
        return SourceSaveOutcome.Success(source.copy(id = id))
    }

    override suspend fun updateSource(sourceId: Long, raw: String): SourceSaveOutcome {
        val existing = sourceDao.getSource(sourceId)
            ?: return SourceSaveOutcome.Failure("书源不存在或已删除")
        val definition = when (val outcome = BookSourceParser.parse(raw)) {
            is SourceParseOutcome.Success -> outcome.definition
            is SourceParseOutcome.Failure -> return SourceSaveOutcome.Failure(outcome.message)
        }
        val duplicate = sourceDao.getSourceByKey(definition.sourceKey)
        if (duplicate != null && duplicate.id != sourceId) {
            return SourceSaveOutcome.Failure("已存在相同 id 的书源：${definition.sourceKey}")
        }
        val current = existing.toDomain() ?: return SourceSaveOutcome.Failure("书源数据损坏，请删除后重新导入")
        val updated = current.copy(definition = definition, updatedAt = now())
        sourceDao.update(updated.toEntity())
        return SourceSaveOutcome.Success(updated)
    }

    override suspend fun setEnabled(sourceId: Long, enabled: Boolean) {
        val existing = sourceDao.getSource(sourceId) ?: return
        sourceDao.update(existing.copy(enabled = enabled, updatedAt = now()))
    }

    override suspend fun deleteSource(sourceId: Long) {
        sourceDao.delete(sourceId)
    }

    override suspend fun ensureDemoSource() {
        if (isDemoSeeded()) return
        markDemoSeeded()
        if (sourceDao.count() == 0) {
            importSource(DemoBookSource.JSON, builtInDemo = true)
        }
    }
}
