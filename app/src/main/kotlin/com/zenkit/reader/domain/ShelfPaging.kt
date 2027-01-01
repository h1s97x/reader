package com.zenkit.reader.domain

/** 大书架分批展示的纯逻辑：首屏只渲染前 PAGE_SIZE 本，接近已展示末尾时再追加一批。 */
object ShelfPaging {
    const val PAGE_SIZE = 60
    const val PREFETCH_THRESHOLD = 6

    fun initialLimit(total: Int, pageSize: Int = PAGE_SIZE): Int = total.coerceAtMost(pageSize).coerceAtLeast(0)

    /** 追加下一页后的上限，不会超过总数。 */
    fun nextLimit(current: Int, total: Int, pageSize: Int = PAGE_SIZE): Int {
        val safeTotal = total.coerceAtLeast(0)
        val safeCurrent = current.coerceIn(0, safeTotal)
        return (safeCurrent + pageSize.coerceAtLeast(1)).coerceAtMost(safeTotal)
    }

    /** 最后一个可见条目是否已接近已展示上限，需要提前加载下一批。 */
    fun shouldLoadMore(
        lastVisibleIndex: Int,
        displayed: Int,
        total: Int,
        threshold: Int = PREFETCH_THRESHOLD,
    ): Boolean {
        if (displayed >= total) return false
        return lastVisibleIndex >= displayed - threshold.coerceAtLeast(1)
    }
}
