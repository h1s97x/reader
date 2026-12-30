package com.zenkit.reader.domain

import java.text.Collator
import java.util.Locale

/** 书架排序：纯函数，供 ViewModel 与单测共用。 */
object ShelfSorter {
    fun sort(books: List<ShelfBook>, sort: ShelfSort): List<ShelfBook> {
        val collator = Collator.getInstance(Locale.CHINA)
        return when (sort) {
            ShelfSort.RECENT_READ -> books.sortedWith(
                compareByDescending<ShelfBook> { it.lastReadAt ?: Long.MIN_VALUE }
                    .thenByDescending { it.book.importedAt }
                    .thenBy { it.book.id },
            )
            ShelfSort.RECENT_IMPORTED -> books.sortedWith(
                compareByDescending<ShelfBook> { it.book.importedAt }.thenByDescending { it.book.id },
            )
            ShelfSort.TITLE -> books.sortedWith { a, b ->
                val byTitle = collator.compare(a.book.title, b.book.title)
                if (byTitle != 0) byTitle else b.book.importedAt.compareTo(a.book.importedAt)
            }
            ShelfSort.AUTHOR -> books.sortedWith { a, b ->
                val aUnknown = a.book.author.isNullOrBlank()
                val bUnknown = b.book.author.isNullOrBlank()
                if (aUnknown != bUnknown) {
                    if (aUnknown) 1 else -1
                } else {
                    val byAuthor = collator.compare(a.book.author.orEmpty(), b.book.author.orEmpty())
                    if (byAuthor != 0) byAuthor else collator.compare(a.book.title, b.book.title)
                }
            }
        }
    }
}
