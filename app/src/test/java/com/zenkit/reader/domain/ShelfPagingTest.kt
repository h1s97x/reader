package com.zenkit.reader.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShelfPagingTest {
    @Test
    fun initialLimitNeverExceedsTotalOrPageSize() {
        assertEquals(0, ShelfPaging.initialLimit(0))
        assertEquals(12, ShelfPaging.initialLimit(12))
        assertEquals(60, ShelfPaging.initialLimit(60))
        assertEquals(60, ShelfPaging.initialLimit(10_000))
        assertEquals(0, ShelfPaging.initialLimit(-10))
        assertEquals(0, ShelfPaging.initialLimit(0, pageSize = 0))
        assertEquals(0, ShelfPaging.initialLimit(5, pageSize = 0))
    }

    @Test
    fun nextLimitPagesForwardAndClampsAtTotal() {
        assertEquals(120, ShelfPaging.nextLimit(60, 200))
        assertEquals(200, ShelfPaging.nextLimit(180, 200))
        assertEquals(200, ShelfPaging.nextLimit(200, 200))
        assertEquals(200, ShelfPaging.nextLimit(999, 200))
        assertEquals(0, ShelfPaging.nextLimit(0, 0))
    }

    @Test
    fun shouldLoadMoreOnlyWhenNearDisplayedEndAndMoreRemain() {
        assertFalse(ShelfPaging.shouldLoadMore(lastVisibleIndex = 59, displayed = 200, total = 200))
        assertFalse(ShelfPaging.shouldLoadMore(lastVisibleIndex = 10, displayed = 60, total = 200))
        assertTrue(ShelfPaging.shouldLoadMore(lastVisibleIndex = 54, displayed = 60, total = 200))
        assertTrue(ShelfPaging.shouldLoadMore(lastVisibleIndex = 59, displayed = 60, total = 200))
        assertFalse(ShelfPaging.shouldLoadMore(lastVisibleIndex = 59, displayed = 60, total = 60))
    }
}
