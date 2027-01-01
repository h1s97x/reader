package com.zenkit.reader.domain.backup

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.zenkit.reader.domain.BookFormat
import com.zenkit.reader.domain.BookReaderOverridesCodec
import com.zenkit.reader.domain.ReaderDimming
import com.zenkit.reader.domain.ReaderSettings
import java.security.MessageDigest

sealed interface BackupDecodeOutcome {
    data class Success(val data: BackupData, val createdAt: Long) : BackupDecodeOutcome
    data class Failure(val message: String) : BackupDecodeOutcome
}

/** 备份内容校验失败的内部异常，message 直接面向用户展示。 */
class BackupFormatException(message: String) : Exception(message)

/**
 * 阅读数据备份的版本化编解码：
 * 外层信封包含 format / version / createdAt / checksum / payload，
 * checksum 为 payload 规范化 JSON 的 SHA-256，恢复前先校验再解析，失败信息全部可读中文。
 */
object ReadingBackupCodec {
    const val FORMAT = "zenkit-reader-backup"
    const val VERSION = 1

    private const val MAX_BOOKS = 20_000
    private const val MAX_BOOKMARKS_PER_BOOK = 5_000
    private const val MAX_GROUPS = 1_000
    private const val MAX_SOURCES = 1_000
    private const val MAX_TEXT_FIELD = 4_000

    private val compactGson: Gson = GsonBuilder().disableHtmlEscaping().create()
    private val prettyGson: Gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    fun encode(data: BackupData, createdAt: Long): String {
        val payload = payloadToJson(data)
        val checksum = checksum(compactGson.toJson(payload))
        val envelope = JsonObject().apply {
            addProperty(KEY_FORMAT, FORMAT)
            addProperty(KEY_VERSION, VERSION)
            addProperty(KEY_CREATED_AT, createdAt)
            addProperty(KEY_CHECKSUM, checksum)
            add(KEY_PAYLOAD, payload)
        }
        return prettyGson.toJson(envelope)
    }

    fun checksum(payloadJson: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(payloadJson.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun decode(text: String): BackupDecodeOutcome {
        if (text.isBlank()) return BackupDecodeOutcome.Failure("备份文件为空，无法恢复")
        val root = try {
            JsonParser.parseString(text)
        } catch (e: Exception) {
            return BackupDecodeOutcome.Failure("备份文件不是有效的 JSON：${e.message?.lineSequence()?.firstOrNull().orEmpty()}")
        }
        if (!root.isJsonObject) {
            return BackupDecodeOutcome.Failure("备份文件格式不正确：顶层应为 JSON 对象")
        }
        val envelope = root.asJsonObject
        val format = envelope.stringOrNull(KEY_FORMAT)
        if (format != FORMAT) {
            return BackupDecodeOutcome.Failure("这不是「阅读」应用导出的备份文件（format 标记不匹配）")
        }
        val versionElement = envelope.get(KEY_VERSION)
        if (versionElement == null || !versionElement.isJsonPrimitive || !versionElement.asJsonPrimitive.isNumber) {
            return BackupDecodeOutcome.Failure("备份文件缺少有效的版本号（version）")
        }
        val version = versionElement.asLong
        if (version > VERSION) {
            return BackupDecodeOutcome.Failure("备份文件版本过新（v$version），当前应用仅支持 v$VERSION，请先升级应用后再恢复")
        }
        if (version < 1) {
            return BackupDecodeOutcome.Failure("备份文件版本号无效（v$version）")
        }
        val payload = envelope.get(KEY_PAYLOAD)
        if (payload == null || !payload.isJsonObject) {
            return BackupDecodeOutcome.Failure("备份文件缺少数据内容（payload）")
        }
        val expectedChecksum = envelope.stringOrNull(KEY_CHECKSUM)
        if (expectedChecksum.isNullOrBlank()) {
            return BackupDecodeOutcome.Failure("备份文件缺少校验值（checksum），无法确认内容完整")
        }
        val actualChecksum = checksum(compactGson.toJson(payload))
        if (!expectedChecksum.equals(actualChecksum, ignoreCase = true)) {
            return BackupDecodeOutcome.Failure("备份文件校验失败：内容可能已损坏或被修改，已停止恢复")
        }
        val createdAt = envelope.get(KEY_CREATED_AT)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asLong ?: 0L
        return try {
            BackupDecodeOutcome.Success(payloadFromJson(payload.asJsonObject), createdAt)
        } catch (e: BackupFormatException) {
            BackupDecodeOutcome.Failure(e.message ?: "备份文件内容无效")
        } catch (e: Exception) {
            BackupDecodeOutcome.Failure("备份文件内容解析失败：${e.message ?: "未知错误"}")
        }
    }

    private fun payloadToJson(data: BackupData): JsonObject = JsonObject().apply {
        add("settings", settingsToJson(data.settings))
        add(
            "groups",
            JsonArray().apply {
                data.groups.forEach { group ->
                    add(
                        JsonObject().apply {
                            addProperty("name", group.name)
                            addProperty("createdAt", group.createdAt)
                        },
                    )
                }
            },
        )
        add("books", JsonArray().apply { data.books.forEach { add(bookToJson(it)) } })
        add(
            "sources",
            JsonArray().apply {
                data.sources.forEach { source ->
                    add(
                        JsonObject().apply {
                            addProperty("sourceKey", source.sourceKey)
                            addProperty("name", source.name)
                            addProperty("definitionJson", source.definitionJson)
                            addProperty("enabled", source.enabled)
                            addProperty("builtInDemo", source.builtInDemo)
                            addProperty("createdAt", source.createdAt)
                            addProperty("updatedAt", source.updatedAt)
                        },
                    )
                }
            },
        )
    }

    private fun settingsToJson(settings: ReaderSettings): JsonObject = JsonObject().apply {
        addProperty("themeMode", settings.themeMode.name)
        addProperty("fontSize", settings.fontSize.name)
        addProperty("lineSpacing", settings.lineSpacing.name)
        addProperty("paragraphSpacing", settings.paragraphSpacing.name)
        addProperty("fontFamily", settings.fontFamily.name)
        addProperty("background", settings.background.name)
        addProperty("firstLineIndent", settings.firstLineIndent)
        addProperty("margin", settings.margin.name)
        addProperty("shelfSort", settings.shelfSort.name)
        settings.customFontId?.let { addProperty("customFontId", it) }
        addProperty("ttsSpeed", settings.ttsSpeed.name)
        settings.ttsVoice?.takeIf { it.isNotBlank() }?.let { addProperty("ttsVoice", it) }
        addProperty("brightness", ReaderDimming.normalize(settings.brightness))
        addProperty("pageTurnAnimation", settings.pageTurnAnimation.name)
        addProperty("volumeKeyPaging", settings.volumeKeyPaging)
    }

    private fun bookToJson(book: BackupBook): JsonObject = JsonObject().apply {
        addProperty("title", book.title)
        book.author?.let { addProperty("author", it) }
        addProperty("format", book.format.name)
        addProperty("fileName", book.fileName)
        addProperty("bookUrl", book.bookUrl)
        addProperty("encoding", book.encoding)
        addProperty("charCount", book.charCount)
        addProperty("chapterCount", book.chapterCount)
        addProperty("importedAt", book.importedAt)
        book.lastReadAt?.let { addProperty("lastReadAt", it) }
        book.progress?.let { progress ->
            add(
                "progress",
                JsonObject().apply {
                    addProperty("chapterIndex", progress.chapterIndex)
                    addProperty("charOffset", progress.charOffset)
                    addProperty("excerpt", progress.excerpt)
                    addProperty("percent", progress.percent)
                    addProperty("updatedAt", progress.updatedAt)
                },
            )
        }
        add(
            "bookmarks",
            JsonArray().apply {
                book.bookmarks.forEach { bookmark ->
                    add(
                        JsonObject().apply {
                            addProperty("chapterIndex", bookmark.chapterIndex)
                            addProperty("charOffset", bookmark.charOffset)
                            addProperty("excerpt", bookmark.excerpt)
                            addProperty("createdAt", bookmark.createdAt)
                            addProperty("note", bookmark.note)
                        },
                    )
                }
            },
        )
        add("groupNames", JsonArray().apply { book.groupNames.forEach { add(it) } })
        book.overrides?.let { add("overrides", BookReaderOverridesCodec.toJson(it)) }
    }

    private fun payloadFromJson(payload: JsonObject): BackupData {
        val settings = payload.get("settings")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw BackupFormatException("备份文件缺少阅读设置数据（settings）")
        val groups = parseGroups(payload.get("groups"))
        val books = parseBooks(payload.get("books"))
        val sources = parseSources(payload.get("sources"))
        return BackupData(
            settings = settingsFromJson(settings),
            groups = groups,
            books = books,
            sources = sources,
        )
    }

    private fun settingsFromJson(obj: JsonObject): ReaderSettings {
        val defaults = ReaderSettings()
        val customFontId = obj.get("customFontId")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asLong?.takeIf { it > 0L }
        val brightness = obj.get("brightness")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asFloat ?: defaults.brightness
        return ReaderSettings(
            themeMode = enumField(obj, "themeMode", defaults.themeMode),
            fontSize = enumField(obj, "fontSize", defaults.fontSize),
            lineSpacing = enumField(obj, "lineSpacing", defaults.lineSpacing),
            paragraphSpacing = enumField(obj, "paragraphSpacing", defaults.paragraphSpacing),
            fontFamily = enumField(obj, "fontFamily", defaults.fontFamily),
            background = enumField(obj, "background", defaults.background),
            firstLineIndent = boolField(obj, "firstLineIndent", defaults.firstLineIndent),
            margin = enumField(obj, "margin", defaults.margin),
            shelfSort = enumField(obj, "shelfSort", defaults.shelfSort),
            customFontId = customFontId,
            ttsSpeed = enumField(obj, "ttsSpeed", defaults.ttsSpeed),
            ttsVoice = obj.stringOrNull("ttsVoice")?.takeIf { it.isNotBlank() },
            brightness = ReaderDimming.normalize(brightness),
            pageTurnAnimation = enumField(obj, "pageTurnAnimation", defaults.pageTurnAnimation),
            volumeKeyPaging = boolField(obj, "volumeKeyPaging", defaults.volumeKeyPaging),
        )
    }

    private fun parseGroups(element: JsonElement?): List<BackupGroup> {
        if (element == null || element.isJsonNull) return emptyList()
        if (!element.isJsonArray) throw BackupFormatException("备份文件中的分组数据格式错误（groups 应为数组）")
        val array = element.asJsonArray
        if (array.size() > MAX_GROUPS) {
            throw BackupFormatException("备份文件中的分组数量异常（${array.size()} 个，上限 $MAX_GROUPS）")
        }
        return array.mapIndexed { index, item ->
            val obj = item.takeIf { it.isJsonObject }?.asJsonObject
                ?: throw BackupFormatException("第 ${index + 1} 个分组数据格式错误")
            val name = obj.stringOrNull("name")?.trim()
            if (name.isNullOrEmpty()) {
                throw BackupFormatException("第 ${index + 1} 个分组缺少名称")
            }
            BackupGroup(name = name, createdAt = obj.longOrZero("createdAt"))
        }
    }

    private fun parseBooks(element: JsonElement?): List<BackupBook> {
        if (element == null || element.isJsonNull) return emptyList()
        if (!element.isJsonArray) throw BackupFormatException("备份文件中的书籍数据格式错误（books 应为数组）")
        val array = element.asJsonArray
        if (array.size() > MAX_BOOKS) {
            throw BackupFormatException("备份文件中的书籍数量异常（${array.size()} 本，上限 $MAX_BOOKS）")
        }
        return array.mapIndexed { index, item ->
            val obj = item.takeIf { it.isJsonObject }?.asJsonObject
                ?: throw BackupFormatException("第 ${index + 1} 本书的数据格式错误")
            parseBook(obj, index + 1)
        }
    }

    private fun parseBook(obj: JsonObject, ordinal: Int): BackupBook {
        val title = obj.stringOrNull("title")?.trim().orEmpty()
        if (title.isEmpty()) throw BackupFormatException("第 $ordinal 本书缺少书名")
        val formatRaw = obj.stringOrNull("format")?.trim().orEmpty()
        val format = enumValues<BookFormat>().firstOrNull { it.name == formatRaw }
            ?: throw BackupFormatException("第 $ordinal 本书「$title」的格式无效：$formatRaw")
        val fileName = obj.stringOrNull("fileName").orEmpty()
        val bookUrl = obj.stringOrNull("bookUrl").orEmpty()
        val progressElement = obj.get("progress")?.takeIf { !it.isJsonNull }
        val progress = progressElement?.let {
            if (!it.isJsonObject) throw BackupFormatException("第 $ordinal 本书「$title」的阅读进度格式错误")
            parseProgress(it.asJsonObject, title)
        }
        val bookmarksElement = obj.get("bookmarks")
        val bookmarks = if (bookmarksElement == null || bookmarksElement.isJsonNull) {
            emptyList()
        } else {
            if (!bookmarksElement.isJsonArray) {
                throw BackupFormatException("第 $ordinal 本书「$title」的书签数据格式错误")
            }
            val array = bookmarksElement.asJsonArray
            if (array.size() > MAX_BOOKMARKS_PER_BOOK) {
                throw BackupFormatException("第 $ordinal 本书「$title」的书签数量异常（${array.size()} 个，上限 $MAX_BOOKMARKS_PER_BOOK）")
            }
            array.mapIndexed { bookmarkIndex, bookmarkItem ->
                val bookmarkObj = bookmarkItem.takeIf { it.isJsonObject }?.asJsonObject
                    ?: throw BackupFormatException("第 $ordinal 本书「$title」第 ${bookmarkIndex + 1} 个书签格式错误")
                parseBookmark(bookmarkObj, title, bookmarkIndex + 1)
            }
        }
        val groupNamesElement = obj.get("groupNames")
        val groupNames = if (groupNamesElement == null || groupNamesElement.isJsonNull) {
            emptyList()
        } else {
            if (!groupNamesElement.isJsonArray) {
                throw BackupFormatException("第 $ordinal 本书「$title」的分组数据格式错误")
            }
            groupNamesElement.asJsonArray.mapNotNull { it.takeIf { e -> e.isJsonPrimitive && e.asJsonPrimitive.isString }?.asString?.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        }
        val overrides = obj.get("overrides")?.takeIf { it.isJsonObject }?.asJsonObject?.let {
            BookReaderOverridesCodec.fromJson(it)
        }
        return BackupBook(
            title = title,
            author = obj.stringOrNull("author")?.takeIf { it.isNotBlank() },
            format = format,
            fileName = fileName,
            bookUrl = bookUrl,
            encoding = obj.stringOrNull("encoding")?.takeIf { it.isNotBlank() } ?: "UTF-8",
            charCount = obj.longOrZero("charCount").coerceAtLeast(0L),
            chapterCount = obj.longOrZero("chapterCount").coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
            importedAt = obj.longOrZero("importedAt"),
            lastReadAt = obj.get("lastReadAt")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asLong,
            progress = progress,
            bookmarks = bookmarks,
            groupNames = groupNames,
            overrides = overrides,
        )
    }

    private fun parseProgress(obj: JsonObject, title: String): BackupProgress {
        val chapterIndex = obj.longOrNull("chapterIndex")
            ?: throw BackupFormatException("第「$title」的阅读进度缺少章节索引")
        if (chapterIndex < 0L) throw BackupFormatException("「$title」的阅读进度无效：章节索引不能为负数")
        val charOffset = obj.longOrNull("charOffset") ?: 0L
        if (charOffset < 0L) throw BackupFormatException("「$title」的阅读进度无效：字符偏移不能为负数")
        val percentRaw = obj.get("percent")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat ?: 0f
        val percent = if (percentRaw.isNaN()) 0f else percentRaw.coerceIn(0f, 100f)
        return BackupProgress(
            chapterIndex = chapterIndex.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            charOffset = charOffset.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            excerpt = obj.stringOrNull("excerpt").orEmpty().take(MAX_TEXT_FIELD),
            percent = percent,
            updatedAt = obj.longOrZero("updatedAt"),
        )
    }

    private fun parseBookmark(obj: JsonObject, title: String, ordinal: Int): BackupBookmark {
        val chapterIndex = obj.longOrNull("chapterIndex")
            ?: throw BackupFormatException("「$title」第 $ordinal 个书签缺少章节索引")
        if (chapterIndex < 0L) {
            throw BackupFormatException("「$title」第 $ordinal 个书签无效：章节索引不能为负数")
        }
        val charOffset = obj.longOrNull("charOffset") ?: 0L
        if (charOffset < 0L) {
            throw BackupFormatException("「$title」第 $ordinal 个书签无效：字符偏移不能为负数")
        }
        return BackupBookmark(
            chapterIndex = chapterIndex.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            charOffset = charOffset.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            excerpt = obj.stringOrNull("excerpt").orEmpty().take(MAX_TEXT_FIELD),
            createdAt = obj.longOrZero("createdAt"),
            note = obj.stringOrNull("note").orEmpty().take(MAX_TEXT_FIELD),
        )
    }

    private fun parseSources(element: JsonElement?): List<BackupSource> {
        if (element == null || element.isJsonNull) return emptyList()
        if (!element.isJsonArray) throw BackupFormatException("备份文件中的书源数据格式错误（sources 应为数组）")
        val array = element.asJsonArray
        if (array.size() > MAX_SOURCES) {
            throw BackupFormatException("备份文件中的书源数量异常（${array.size()} 个，上限 $MAX_SOURCES）")
        }
        return array.mapIndexed { index, item ->
            val obj = item.takeIf { it.isJsonObject }?.asJsonObject
                ?: throw BackupFormatException("第 ${index + 1} 个书源的数据格式错误")
            val sourceKey = obj.stringOrNull("sourceKey")?.trim().orEmpty()
            if (sourceKey.isEmpty()) throw BackupFormatException("第 ${index + 1} 个书源缺少唯一标识（sourceKey）")
            val definitionJson = obj.stringOrNull("definitionJson")?.trim().orEmpty()
            if (definitionJson.isEmpty()) throw BackupFormatException("第 ${index + 1} 个书源缺少定义内容（definitionJson）")
            BackupSource(
                sourceKey = sourceKey,
                name = obj.stringOrNull("name")?.trim().orEmpty().ifEmpty { sourceKey },
                definitionJson = definitionJson,
                enabled = boolField(obj, "enabled", true),
                builtInDemo = boolField(obj, "builtInDemo", false),
                createdAt = obj.longOrZero("createdAt"),
                updatedAt = obj.longOrZero("updatedAt"),
            )
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val element = get(key) ?: return null
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) return null
        return element.asString
    }

    private fun JsonObject.longOrNull(key: String): Long? {
        val element = get(key) ?: return null
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isNumber) return null
        return element.asLong
    }

    private fun JsonObject.longOrZero(key: String): Long = longOrNull(key) ?: 0L

    private inline fun <reified T : Enum<T>> enumField(obj: JsonObject, name: String, default: T): T {
        val raw = obj.stringOrNull(name) ?: return default
        return enumValues<T>().firstOrNull { it.name == raw } ?: default
    }

    private fun boolField(obj: JsonObject, name: String, default: Boolean): Boolean {
        val element = obj.get(name) ?: return default
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isBoolean) return default
        return element.asBoolean
    }

    private const val KEY_FORMAT = "format"
    private const val KEY_VERSION = "version"
    private const val KEY_CREATED_AT = "createdAt"
    private const val KEY_CHECKSUM = "checksum"
    private const val KEY_PAYLOAD = "payload"
}
