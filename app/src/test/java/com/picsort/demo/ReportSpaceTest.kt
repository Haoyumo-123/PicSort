package com.picsort.demo

import com.picsort.demo.domain.TrashBatch
import com.picsort.demo.domain.TrashHistory
import com.picsort.demo.domain.TrashItem
import com.picsort.demo.domain.TrashStatus
import com.picsort.demo.domain.estimateReportSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportSpaceTest {
    private fun verified(id: String, bytes: Long?) = TrashItem(id, "content://media/$id", bytes, TrashStatus.VERIFIED)

    @Test fun twoRecycledVideosStillCountWhenThePendingQueueIsEmpty() {
        val recent = TrashBatch("latest", 1L, listOf(verified("video1", 3_600_000L), verified("video2", 5_400_000L)))
        val history = TrashHistory(recent, mapOf("video1" to 3_600_000L, "video2" to 5_400_000L))
        val report = estimateReportSpace(emptyMap(), history, emptySet(), emptySet())
        assertEquals(0L, report.marked.knownBytes)
        assertEquals(9_000_000L, report.recycled.knownBytes)
        assertEquals(9_000_000L, report.total.displayBytes)
    }

    @Test fun priorBatchesInTheCurrentReviewSurviveALaterCancellation() {
        val recent = TrashBatch("cancel", 2L, listOf(verified("new", 4L).copy(status = TrashStatus.CANCELLED)))
        val history = TrashHistory(recent, mapOf("earlier" to 8L, "unrelated" to 20L))
        val report = estimateReportSpace(mapOf("new" to 4L), history, setOf("earlier", "new"), setOf("new"))
        assertEquals(4L, report.marked.knownBytes)
        assertEquals(8L, report.recycled.knownBytes)
        assertEquals(12L, report.total.displayBytes)
    }

    @Test fun restoredAndRemarkedMediaNeverDoubleCount() {
        val recent = TrashBatch("latest", 1L, listOf(verified("restored", 7L), verified("remarked", 10L)))
        val history = TrashHistory(recent, mapOf("restored" to 7L, "remarked" to 10L))
        val report = estimateReportSpace(mapOf("remarked" to 12L), history, emptySet(), setOf("restored"))
        assertEquals(0, report.recycled.totalItems)
        assertEquals(12L, report.total.displayBytes)
    }

    @Test fun unknownSizesAreDistinctFromZeroAndFromKnownSubtotals() {
        val recent = TrashBatch("latest", 1L, listOf(verified("unknown", null)))
        val history = TrashHistory(recent, mapOf("unknown" to null))
        val unknown = estimateReportSpace(emptyMap(), history, emptySet(), emptySet())
        assertNull(unknown.total.displayBytes)
        val mixed = estimateReportSpace(mapOf("known" to 6L), history, emptySet(), emptySet())
        assertEquals(1, mixed.total.unknownItems)
        assertEquals(6L, mixed.total.displayBytes)
        val empty = estimateReportSpace(emptyMap(), TrashHistory(), emptySet(), emptySet())
        assertEquals(0L, empty.total.displayBytes)
    }
}
