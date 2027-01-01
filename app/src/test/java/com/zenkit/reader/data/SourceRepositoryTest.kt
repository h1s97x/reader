package com.zenkit.reader.data

import com.zenkit.reader.domain.online.BookSourceParser
import com.zenkit.reader.domain.online.DemoBookSource
import com.zenkit.reader.domain.online.SourceParseOutcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceRepositoryTest {
    private var clock = 1_000L
    private var seeded = false

    private fun repo(dao: FakeSourceDao = FakeSourceDao()): Pair<RoomSourceRepository, FakeSourceDao> =
        RoomSourceRepository(
            sourceDao = dao,
            isDemoSeeded = { seeded },
            markDemoSeeded = { seeded = true },
            now = { clock },
        ) to dao

    private fun minimalJson(id: String = "test-src", name: String = "测试书源"): String = """
        {
          "format": "zenkit-reader-source",
          "version": 1,
          "id": "$id",
          "name": "$name",
          "baseUrl": "https://example.com",
          "search": {"url": "/s?q={{key}}", "list": ".item", "title": ".title"},
          "chapters": {"list": ".chapter"},
          "content": {"selector": "#content"}
        }
    """.trimIndent()

    @Test
    fun importValidSourceAndObserve() = runTest {
        val (repository, _) = repo()
        val outcome = repository.importSource(minimalJson())
        val source = assertIs<SourceSaveOutcome.Success>(outcome).source
        assertTrue(source.id > 0L)
        assertEquals("test-src", source.definition.sourceKey)
        assertEquals(true, source.enabled)
        assertEquals(false, source.builtInDemo)
        assertEquals(1_000L, source.createdAt)
        assertEquals(source, repository.getSource(source.id))
        assertEquals(listOf(source), repository.observeSources().first())
        assertEquals(listOf(source), repository.listSources())
    }

    @Test
    fun importRejectsInvalidJsonWithExplicitError() = runTest {
        val (repository, _) = repo()
        val failure = assertIs<SourceSaveOutcome.Failure>(repository.importSource("{oops"))
        assertTrue(failure.message.contains("书源 JSON 解析失败"))
        val duplicate = repository.importSource(minimalJson())
        assertIs<SourceSaveOutcome.Success>(duplicate)
        val dupFailure = assertIs<SourceSaveOutcome.Failure>(repository.importSource(minimalJson()))
        assertEquals("已存在相同 id 的书源：test-src", dupFailure.message)
        assertTrue(repository.listSources().size == 1)
    }

    @Test
    fun updateSourceValidatesAndPreservesIdentity() = runTest {
        val (repository, _) = repo()
        val imported = assertIs<SourceSaveOutcome.Success>(repository.importSource(minimalJson())).source
        clock = 2_000L
        val updated = assertIs<SourceSaveOutcome.Success>(
            repository.updateSource(imported.id, minimalJson(name = "改名后的书源")),
        ).source
        assertEquals(imported.id, updated.id)
        assertEquals("改名后的书源", updated.definition.name)
        assertEquals(1_000L, updated.createdAt)
        assertEquals(2_000L, updated.updatedAt)
        assertEquals("改名后的书源", repository.getSource(imported.id)?.definition?.name ?: "")
        assertTrue(assertIs<SourceSaveOutcome.Failure>(repository.updateSource(999L, minimalJson())).message.contains("书源不存在"))
        assertTrue(assertIs<SourceSaveOutcome.Failure>(repository.updateSource(imported.id, "{}")).message.contains("缺少必填字段 format"))
    }

    @Test
    fun updateCannotDuplicateAnotherSourceKey() = runTest {
        val (repository, _) = repo()
        val first = assertIs<SourceSaveOutcome.Success>(repository.importSource(minimalJson("a"))).source
        val second = assertIs<SourceSaveOutcome.Success>(repository.importSource(minimalJson("b"))).source
        val failure = assertIs<SourceSaveOutcome.Failure>(repository.updateSource(second.id, minimalJson("a")))
        assertEquals("已存在相同 id 的书源：a", failure.message)
        assertEquals("b", repository.getSource(second.id)?.definition?.sourceKey)
        assertEquals("a", repository.getSource(first.id)?.definition?.sourceKey ?: "")
    }

    @Test
    fun enableDisableAndDeleteSource() = runTest {
        val (repository, _) = repo()
        val source = assertIs<SourceSaveOutcome.Success>(repository.importSource(minimalJson())).source
        repository.setEnabled(source.id, false)
        assertEquals(false, repository.getSource(source.id)?.enabled)
        repository.setEnabled(source.id, true)
        assertEquals(true, repository.getSource(source.id)?.enabled)
        repository.deleteSource(source.id)
        assertNull(repository.getSource(source.id))
        assertTrue(repository.listSources().isEmpty())
    }

    @Test
    fun ensureDemoSourceSeedsOnceAndStaysDeleted() = runTest {
        val (repository, _) = repo()
        repository.ensureDemoSource()
        val sources = repository.listSources()
        assertEquals(1, sources.size)
        val demo = sources.single()
        assertEquals(DemoBookSource.SOURCE_KEY, demo.definition.sourceKey)
        assertEquals(true, demo.builtInDemo)
        assertEquals(true, demo.enabled)
        assertTrue(seeded)
        repository.deleteSource(demo.id)
        repository.ensureDemoSource()
        assertTrue(repository.listSources().isEmpty())
    }

    @Test
    fun ensureDemoSourceDoesNotSeedWhenSourcesAlreadyExist() = runTest {
        val (repository, _) = repo()
        repository.importSource(minimalJson("existing"))
        repository.ensureDemoSource()
        assertEquals(listOf("existing"), repository.listSources().map { it.definition.sourceKey })
        assertTrue(seeded)
    }

    @Test
    fun demoSourceEncodesAndReparses() {
        val definition = assertIs<SourceParseOutcome.Success>(BookSourceParser.parse(DemoBookSource.JSON)).definition
        val encoded = BookSourceParser.encode(definition)
        val reparsed = assertIs<SourceParseOutcome.Success>(BookSourceParser.parse(encoded)).definition
        assertEquals(definition, reparsed)
        assertEquals(true, reparsed.detail != null)
    }

    @Test
    fun observeIssuesReportsCorruptSourceWithReadableReason() = runTest {
        val (repository, dao) = repo()
        repository.importSource(minimalJson())
        dao.insert(
            BookSourceEntity(
                sourceKey = "broken-src",
                name = "",
                description = "",
                baseUrl = "",
                definitionJson = "{oops",
                enabled = true,
                builtInDemo = false,
                createdAt = 500L,
                updatedAt = 600L,
            ),
        )
        val issues = repository.observeIssues().first()
        assertEquals(1, issues.size)
        val issue = issues.single()
        assertEquals("broken-src", issue.sourceKey)
        assertEquals("broken-src", issue.name)
        assertEquals(600L, issue.updatedAt)
        assertTrue(issue.sourceId > 0L)
        assertTrue(issue.message.contains("解析"))
        // 损坏书源不进入正常书源列表，也不会被静默隐藏。
        assertEquals(listOf("test-src"), repository.observeSources().first().map { it.definition.sourceKey })
    }
}
