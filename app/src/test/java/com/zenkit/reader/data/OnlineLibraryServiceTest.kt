package com.zenkit.reader.data

import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.online.CacheResult
import com.zenkit.reader.domain.online.FakeHttpFetcher
import com.zenkit.reader.domain.online.OnlineSearchItem
import com.zenkit.reader.domain.online.SourceEngine
import com.zenkit.reader.domain.online.SourceException
import com.zenkit.reader.domain.online.htmlResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnlineLibraryServiceTest {
    private lateinit var root: File
    private lateinit var bookDao: FakeBookDao
    private lateinit var chapterDao: FakeChapterDao
    private lateinit var onlineChapterDao: FakeOnlineChapterDao
    private lateinit var sourceDao: FakeSourceDao
    private lateinit var repository: RoomBookRepository
    private lateinit var sourceRepository: RoomSourceRepository

    private val sourceJson = """
        {
          "format": "zenkit-reader-source",
          "version": 1,
          "id": "test-src",
          "name": "测试源",
          "baseUrl": "https://example.com",
          "search": {"url": "/s?q={{key}}", "list": "li.item", "title": ".title", "author": ".author", "link": "a@href"},
          "detail": {"url": "{{bookUrl}}", "title": "h1.t", "author": ".a"},
          "chapters": {"url": "{{bookUrl}}", "list": "#list a", "title": "", "link": "a@href"},
          "content": {"url": "{{chapterUrl}}", "selector": "#content", "paragraph": "p"}
        }
    """.trimIndent()

    @Before
    fun setUp() {
        root = Files.createTempDirectory("reader-online-test").toFile()
        bookDao = FakeBookDao()
        chapterDao = FakeChapterDao()
        onlineChapterDao = FakeOnlineChapterDao()
        sourceDao = FakeSourceDao()
        repository = fakeRepository(
            fileStore = BookFileStore(root),
            bookDao = bookDao,
            chapterDao = chapterDao,
            onlineChapterDao = onlineChapterDao,
        )
        sourceRepository = RoomSourceRepository(
            sourceDao = sourceDao,
            isDemoSeeded = { true },
            markDemoSeeded = {},
            now = { 5_000L },
        )
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun service(fetcher: FakeHttpFetcher): OnlineLibraryService = OnlineLibraryService(
        bookRepository = repository,
        sourceRepository = sourceRepository,
        chapterDao = chapterDao,
        onlineChapterDao = onlineChapterDao,
        engine = SourceEngine(fetcher),
        now = { 9_000L },
    )

    private fun defaultFetcher(
        failSecondChapter: () -> Boolean = { false },
        extra: (String) -> Pair<String, Int>? = { null },
    ): FakeHttpFetcher = FakeHttpFetcher { request ->
        val custom = extra(request.url)
        when {
            custom != null -> htmlResponse(request.url, custom.first, status = custom.second)
            request.url.startsWith("https://example.com/s?q=") -> htmlResponse(
                request.url,
                """
                <ul>
                  <li class="item"><a href="/book/1"><span class="title">搜索书名</span><span class="author">搜索作者</span></a></li>
                  <li class="item"><a href="/book/2"><span class="title">第二本</span></a></li>
                </ul>
                """.trimIndent(),
            )
            request.url == "https://example.com/book/1" -> htmlResponse(
                request.url,
                """
                <h1 class="t">详情书名</h1><span class="a">详情作者</span>
                <div id="list"><a href="/c/1">第一章</a><a href="/c/2">第二章</a></div>
                """.trimIndent(),
            )
            request.url == "https://example.com/c/1" -> htmlResponse(
                request.url,
                "<div id=\"content\"><p>第一章 正文</p></div>",
            )
            request.url == "https://example.com/c/2" && failSecondChapter() ->
                throw SourceException("请求超时，请检查网络或稍后重试")
            request.url == "https://example.com/c/2" -> htmlResponse(
                request.url,
                "<div id=\"content\"><p>第二章 正文</p></div>",
            )
            else -> htmlResponse(request.url, "", status = 404)
        }
    }

    private suspend fun addFirstBook(service: OnlineLibraryService): Long {
        val outcome = service.addOnlineBook(
            OnlineSearchItem(
                sourceId = sourceRepository.listSources().first().id,
                sourceName = "测试源",
                title = "搜索书名",
                author = "搜索作者",
                bookUrl = "https://example.com/book/1",
                coverUrl = null,
            ),
        )
        return assertIs<OnlineAddOutcome.Success>(outcome).bookId
    }

    @Test
    fun searchAggregatesSourcesAndReportsPerSourceErrors() = runTest {
        assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(sourceJson))
        val badJson = sourceJson.replace("\"test-src\"", "\"bad-src\"").replace("\"测试源\"", "\"坏源\"")
            .replace("https://example.com", "https://bad.example")
        assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(badJson))
        val fetcher = defaultFetcher(extra = { url ->
            if (url.startsWith("https://bad.example")) "" to 500 else null
        })
        val outcome = service(fetcher).search("关键词")
        assertEquals(listOf("搜索书名", "第二本"), outcome.items.map { it.title })
        assertEquals(1, outcome.errors.size)
        assertEquals("坏源", outcome.errors.single().sourceName)
        assertEquals("请求失败（HTTP 500）", outcome.errors.single().message)
    }

    @Test
    fun searchSkipsDisabledSourcesAndReportsWhenNoneEnabled() = runTest {
        val service = service(defaultFetcher())
        val empty = service.search("x")
        assertTrue(empty.items.isEmpty())
        assertTrue(empty.errors.single().message.contains("没有启用的书源"))
        val imported = assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(sourceJson)).source
        sourceRepository.setEnabled(imported.id, false)
        val disabled = service.search("x")
        assertTrue(disabled.items.isEmpty())
        assertTrue(disabled.errors.single().message.contains("没有启用的书源"))
    }

    @Test
    fun addOnlineBookFetchesDetailAndChapters() = runTest {
        val imported = assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(sourceJson)).source
        val service = service(defaultFetcher())
        val search = service.search("书")
        val item = search.items.first()
        val outcome = assertIs<OnlineAddOutcome.Success>(service.addOnlineBook(item))
        assertEquals(2, outcome.chapterCount)
        val book = assertNotNull(repository.getBook(outcome.bookId))
        assertEquals("详情书名", book.title)
        assertEquals("详情作者", book.author)
        assertEquals(BookFormat.ONLINE, book.format)
        assertEquals("测试源", book.encoding)
        assertEquals(imported.id, book.sourceId)
        assertEquals("https://example.com/book/1", book.bookUrl)
        assertEquals(2, book.chapterCount)
        assertEquals("", book.filePath)
        val chapters = repository.getChapters(outcome.bookId)
        assertEquals(listOf("第一章", "第二章"), chapters.map { it.title })
        assertEquals(listOf("https://example.com/c/1", "https://example.com/c/2"), chapters.map { it.source })
        assertEquals(book, repository.findOnlineBook(imported.id, "https://example.com/book/1"))
        val again = assertIs<OnlineAddOutcome.Failure>(service.addOnlineBook(item))
        assertEquals("这本书已在书架中", again.message)
    }

    @Test
    fun addOnlineBookReportsChapterFailure() = runTest {
        assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(sourceJson))
        val fetcher = FakeHttpFetcher { request ->
            if (request.url.endsWith("/book/1")) throw SourceException("请求超时，请检查网络或稍后重试")
            htmlResponse(request.url, "", status = 404)
        }
        val service = service(fetcher)
        val outcome = service.addOnlineBook(
            OnlineSearchItem(1L, "测试源", "书", null, "https://example.com/book/1", null),
        )
        val failure = assertIs<OnlineAddOutcome.Failure>(outcome)
        assertTrue(failure.message.contains("获取章节目录失败"))
        assertTrue(failure.message.contains("请求超时"))
        assertTrue(repository.observeShelfOnce().isEmpty())
    }

    @Test
    fun addOnlineBookFailsWhenSourceDeleted() = runTest {
        val outcome = service(defaultFetcher()).addOnlineBook(
            OnlineSearchItem(99L, "不存在", "书", null, "https://example.com/book/1", null),
        )
        assertTrue(assertIs<OnlineAddOutcome.Failure>(outcome).message.contains("书源不存在或已删除"))
    }

    @Test
    fun loadChapterTextUsesCacheFirstAndWorksOffline() = runTest {
        assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(sourceJson))
        var offline = false
        val fetcher = defaultFetcher(extra = { url ->
            if (offline && (url.endsWith("/c/1") || url.endsWith("/c/2"))) {
                throw SourceException("请求超时，请检查网络或稍后重试")
            }
            null
        })
        val service = service(fetcher)
        val bookId = addFirstBook(service)
        val book = repository.getBook(bookId)!!
        val chapters = repository.getChapters(bookId)
        val text = service.loadChapterText(book, chapters[0])
        assertEquals("第一章 正文", text)
        val cached = assertNotNull(onlineChapterDao.get(bookId, 0))
        assertEquals("https://example.com/c/1", cached.url)
        assertEquals("第一章 正文", cached.text)
        assertEquals(9_000L, cached.cachedAt)
        assertEquals("第一章 正文".length, chapterDao.getChapter(bookId, 0)?.charCount)
        assertEquals(1, service.cachedCount(bookId))

        val requestsBefore = fetcher.requests.size
        offline = true
        assertEquals("第一章 正文", service.loadChapterText(book, chapters[0]))
        assertEquals(requestsBefore, fetcher.requests.size)
        val error = assertFailsWith<SourceException> { service.loadChapterText(book, chapters[1]) }
        assertTrue(error.message!!.contains("请求超时"))
        assertNull(onlineChapterDao.get(bookId, 1))
    }

    @Test
    fun loadChapterTextFailsWhenSourceDeleted() = runTest {
        val imported = assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(sourceJson)).source
        val service = service(defaultFetcher())
        val bookId = addFirstBook(service)
        sourceRepository.deleteSource(imported.id)
        val error = assertFailsWith<SourceException> {
            service.loadChapterText(repository.getBook(bookId)!!, repository.getChapters(bookId)[0])
        }
        assertEquals("书源不存在或已删除，无法加载在线章节", error.message)
    }

    @Test
    fun cacheBookReportsProgressPartialFailureAndSkipsCached() = runTest {
        // 使用 3 章目录的独立书源规则
        val chaptersJson = """
            {
              "format": "zenkit-reader-source",
              "version": 1,
              "id": "three",
              "name": "三章源",
              "baseUrl": "https://example.com",
              "search": {"url": "/s?q={{key}}", "list": "li.item", "title": ".title", "link": "a@href"},
              "chapters": {"url": "{{bookUrl}}", "list": "#list a", "link": "a@href"},
              "content": {"url": "{{chapterUrl}}", "selector": "#content", "paragraph": "p"}
            }
        """.trimIndent()
        assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(chaptersJson))
        var failSecond = true
        val c1Requests = ArrayList<String>()
        val fetcher = FakeHttpFetcher { request ->
            when (request.url) {
                "https://example.com/s?q=x" -> htmlResponse(
                    request.url,
                    "<li class=\"item\"><a href=\"/three\"><span class=\"title\">三章书</span></a></li>",
                )
                "https://example.com/three" -> htmlResponse(
                    request.url,
                    "<div id=\"list\"><a href=\"/t/1\">第一章</a><a href=\"/t/2\">第二章</a><a href=\"/t/3\">第三章</a></div>",
                )
                "https://example.com/t/1" -> {
                    c1Requests.add(request.url)
                    htmlResponse(request.url, "<div id=\"content\"><p>正文一</p></div>")
                }
                "https://example.com/t/2" -> if (failSecond) {
                    throw SourceException("请求超时，请检查网络或稍后重试")
                } else {
                    htmlResponse(request.url, "<div id=\"content\"><p>正文二</p></div>")
                }
                "https://example.com/t/3" -> htmlResponse(request.url, "<div id=\"content\"><p>正文三</p></div>")
                else -> htmlResponse(request.url, "", status = 404)
            }
        }
        val service = service(fetcher)
        val search = service.search("x")
        val bookId = assertIs<OnlineAddOutcome.Success>(service.addOnlineBook(search.items.single())).bookId
        val progress = ArrayList<Pair<Int, Int>>()
        val first = service.cacheBook(bookId) { cached, total -> progress.add(cached to total) }
        assertEquals(3, first.total)
        assertEquals(2, first.cached)
        assertEquals(1, first.failures.size)
        assertTrue(first.failures.single().contains("第 2 章「第二章」"))
        assertTrue(first.failures.single().contains("请求超时"))
        assertEquals(0 to 3, progress.first())
        assertEquals(2 to 3, progress.last())
        assertEquals(2, service.cachedCount(bookId))
        assertEquals("正文一", service.loadCachedText(bookId, 0))
        assertEquals("正文三", service.loadCachedText(bookId, 2))
        assertNull(service.loadCachedText(bookId, 1))

        failSecond = false
        val second = service.cacheBook(bookId)
        assertEquals(CacheResult(total = 3, cached = 3), second)
        assertEquals(1, c1Requests.size)
        assertEquals(3, service.cachedCount(bookId))
    }

    @Test
    fun cacheBookRejectsLocalBookAndMissingBook() = runTest {
        val service = service(defaultFetcher())
        val localId = repository.saveImportedBook(sampleBook(), sampleChapters())
        val local = service.cacheBook(localId)
        assertEquals(0, local.total)
        assertEquals(listOf("仅在线书籍支持缓存"), local.failures)
        val missing = service.cacheBook(999L)
        assertEquals(listOf("书籍不存在或已删除"), missing.failures)
    }

    @Test
    fun deletingOnlineBookRemovesCachedChapters() = runTest {
        assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(sourceJson))
        val service = service(defaultFetcher())
        val bookId = addFirstBook(service)
        val book = repository.getBook(bookId)!!
        service.loadChapterText(book, repository.getChapters(bookId)[0])
        assertEquals(1, service.cachedCount(bookId))
        repository.deleteBook(bookId)
        assertNull(repository.getBook(bookId))
        assertTrue(repository.getChapters(bookId).isEmpty())
        assertEquals(0, service.cachedCount(bookId))
    }

    @Test
    fun onlineBookFlowWorksWithoutNetworkAfterCaching() = runTest {
        assertIs<SourceSaveOutcome.Success>(sourceRepository.importSource(sourceJson))
        val service = service(defaultFetcher())
        val bookId = addFirstBook(service)
        val result = service.cacheBook(bookId)
        assertEquals(2, result.cached)
        assertTrue(result.failures.isEmpty())
        val offlineFetcher = FakeHttpFetcher { throw SourceException("网络不可用") }
        val offlineService = service(offlineFetcher)
        val book = repository.getBook(bookId)!!
        val chapters = repository.getChapters(bookId)
        assertEquals("第一章 正文", offlineService.loadChapterText(book, chapters[0]))
        assertEquals("第二章 正文", offlineService.loadChapterText(book, chapters[1]))
        assertTrue(offlineFetcher.requests.isEmpty())
    }
}

private suspend fun RoomBookRepository.observeShelfOnce(): List<com.zenkit.reader.domain.ShelfBook> =
    observeShelf().first()
