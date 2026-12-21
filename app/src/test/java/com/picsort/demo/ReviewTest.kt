package com.picsort.demo

import com.picsort.demo.domain.ReviewState
import com.picsort.demo.domain.swipeStep
import com.picsort.demo.ui.compression.targetSize
import org.junit.Assert.*
import org.junit.Test

class ReviewTest {
    private val state = ReviewState().start("全部媒体", listOf("a", "b", "c"))

    @Test fun emptyAndSingleSessionsHaveNoNeighbors() {
        val empty = ReviewState().start("空相册", emptyList())
        assertNull(empty.session?.current)
        assertSame(empty, empty.navigate(1))
        val single = ReviewState().start("照片", listOf("a"))
        assertNull(single.neighbor(-1))
        assertNull(single.neighbor(1))
        assertNull(single.mark("a").session?.current)
    }

    @Test fun positionAndUniqueViewedCountsAreIndependent() {
        val returned = state.navigate(1).navigate(-1)
        assertEquals(0, returned.index)
        assertEquals(setOf("a", "b"), returned.session?.viewed)
        assertSame(returned, returned.navigate(-1))
        val last = state.navigate(1).navigate(1)
        assertSame(last, last.navigate(1))
    }

    @Test fun markIsIdempotentAndSkipsAlreadyMarkedItems() {
        val first = state.mark("b").mark("a")
        assertEquals("c", first.session?.current)
        assertSame(first, first.mark("a"))
        assertEquals(listOf("c"), first.available)
    }

    @Test fun markingLastFallsBackToPrevious() {
        val result = state.navigate(1).navigate(1).mark("c")
        assertEquals("b", result.session?.current)
        assertEquals(1, result.index)
    }

    @Test fun undoRestoresOriginalPositionAndFocus() {
        val restored = state.navigate(1).mark("b").undo()
        assertEquals(listOf("a", "b", "c"), restored.available)
        assertEquals("b", restored.session?.current)
        assertTrue(restored.pending.isEmpty())
    }

    @Test fun restoringOutOfSessionDoesNotChangeFocus() {
        val result = state.mark("a").start("新相册", listOf("b", "c")).undo()
        assertEquals("b", result.session?.current)
        assertEquals(listOf("b", "c"), result.available)
        assertTrue(result.pending.isEmpty())
    }

    @Test fun restoreFromEmptyRecoversFirstAvailableInOriginalOrder() {
        val marked = state.mark("a").mark("b").mark("c")
        val result = marked.restore(setOf("c", "b"))
        assertEquals("b", result.session?.current)
        assertEquals(listOf("a"), result.pending)
    }

    @Test fun swipeChecksDistanceDirectionAndVelocity() {
        assertEquals(0, swipeStep(-.12f, -100f, 760f))
        assertEquals(0, swipeStep(.12f, -900f, 760f))
        assertEquals(1, swipeStep(-.24f, 100f, 760f))
        assertEquals(-1, swipeStep(.09f, 900f, 760f))
        assertEquals(0, swipeStep(.02f, 900f, 760f))
    }

    @Test fun targetUsesSourceAspectRatioAndNeverUpscales() {
        assertEquals(2560 to 1707, targetSize(6000, 4000, 2560, 0))
        assertEquals(1080 to 1920, targetSize(2160, 3840, 1920, 1080))
        assertEquals(524 to 692, targetSize(524, 692, 2560, 0))
    }
}
