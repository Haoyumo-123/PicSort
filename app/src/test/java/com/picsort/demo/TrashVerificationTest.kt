package com.picsort.demo

import com.picsort.demo.domain.TrashBatch
import com.picsort.demo.domain.TrashItem
import com.picsort.demo.domain.TrashStatus
import com.picsort.demo.platform.TrashInspection
import com.picsort.demo.platform.preflightStatus
import com.picsort.demo.platform.verifiedStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class TrashVerificationTest {
    @Test fun onlyAnActiveMatchingItemCanBeRequested() {
        assertEquals(TrashStatus.WAITING, preflightStatus(TrashInspection.ACTIVE))
        assertEquals(TrashStatus.CHANGED, preflightStatus(TrashInspection.CHANGED))
        assertEquals(TrashStatus.UNVERIFIED, preflightStatus(TrashInspection.TRASHED))
        assertEquals(TrashStatus.UNVERIFIED, preflightStatus(TrashInspection.UNKNOWN))
    }

    @Test fun onlyAnExplicitTrashedRowCountsAsVerified() {
        assertEquals(TrashStatus.VERIFIED, verifiedStatus(TrashInspection.TRASHED))
        assertEquals(TrashStatus.FAILED, verifiedStatus(TrashInspection.ACTIVE))
        assertEquals(TrashStatus.UNVERIFIED, verifiedStatus(TrashInspection.UNKNOWN))
        assertEquals(TrashStatus.CHANGED, verifiedStatus(TrashInspection.CHANGED))
    }

    @Test fun partialResultsOnlyExposeVerifiedItemsForQueueRemoval() {
        val first = TrashItem("matching", "content://media", 100L, TrashStatus.VERIFIED)
        val unknown = TrashItem("missing", "content://media", 200L, TrashStatus.UNVERIFIED)
        val cancelled = TrashItem("cancelled", "content://media", 300L, TrashStatus.CANCELLED)
        val batch = TrashBatch("batch", 1L, listOf(first, unknown, cancelled))
        assertEquals(listOf(first), batch.verified)
        assertEquals(1, batch.count(TrashStatus.UNVERIFIED))
        assertEquals(1, batch.count(TrashStatus.CANCELLED))
    }
}
