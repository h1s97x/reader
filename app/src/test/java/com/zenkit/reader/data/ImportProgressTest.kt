package com.zenkit.reader.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImportProgressTest {
    @Test
    fun reportsZeroThenThrottlesSmallStepsAndAlwaysReportsCompletion() {
        val seen = mutableListOf<Float>()
        val reporter = ImportProgressReporter(totalBytes = 100L, onProgress = { seen += it })
        reporter.report(0f)
        assertEquals(listOf(0f), seen)
        reporter.report(0.004f)
        assertEquals(1, seen.size)
        reporter.report(0.02f)
        assertEquals(2, seen.size)
        reporter.report(1f)
        assertEquals(1f, seen.last())
    }

    @Test
    fun bytesReadMapsIntoReadPhaseWhenTotalKnown() {
        val seen = mutableListOf<Float>()
        val reporter = ImportProgressReporter(totalBytes = 1000L, onProgress = { seen += it }, readWeight = 0.6f)
        reporter.onBytesRead(100L)
        reporter.onBytesRead(500L)
        reporter.onBytesRead(2000L)
        assertEquals(0.06f, seen.first(), 0.001f)
        assertEquals(0.3f, seen[1], 0.001f)
        assertTrue(seen.last() <= 0.6f + 0.001f)
        assertTrue(seen.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun unknownTotalReportsSingleReadPhaseHint() {
        val seen = mutableListOf<Float>()
        val reporter = ImportProgressReporter(totalBytes = null, onProgress = { seen += it })
        reporter.onBytesRead(10L)
        reporter.onBytesRead(20L)
        assertEquals(1, seen.size)
        assertTrue(seen.single() > 0f && seen.single() < 0.9f)
    }

    @Test
    fun readPhaseEndAccountsForKnownTotal() {
        assertEquals(0.85f, importReadPhaseEnd(100L))
        assertEquals(0.6f, importReadPhaseEnd(100L, readWeight = 0.6f))
        assertEquals(0.9f, importReadPhaseEnd(null), 0.001f)
        assertEquals(0.9f, importReadPhaseEnd(0L), 0.001f)
        assertEquals(0.7f, importReadPhaseEnd(null, readWeight = 0.6f), 0.001f)
    }
}
