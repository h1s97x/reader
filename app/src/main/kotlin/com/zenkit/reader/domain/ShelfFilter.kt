package com.zenkit.reader.domain

/**
 * 书架筛选：按书名 / 作者关键词搜索（不区分大小写，多个关键词需同时命中书名或作者），
 * 并按分组过滤。纯函数，供 ViewModel 与单测共用。
 */
object ShelfFilter {
    private val WHITESPACE_RUN = Regex("\\s+")

    fun filter(
        books: List<ShelfBook>,
        query: String,
        groupId: Long?,
        memberships: Map<Long, Set<Long>>,
    ): List<ShelfBook> {
        val tokens = query.trim().lowercase().split(WHITESPACE_RUN).filter { it.isNotEmpty() }
        if (tokens.isEmpty() && groupId == null) return books
        return books.filter { shelf ->
            if (groupId != null && groupId !in memberships[shelf.book.id].orEmpty()) return@filter false
            if (tokens.isEmpty()) return@filter true
            val haystack = listOfNotNull(shelf.book.title, shelf.book.author).joinToString(" ").lowercase()
            tokens.all { haystack.contains(it) }
        }
    }
}
