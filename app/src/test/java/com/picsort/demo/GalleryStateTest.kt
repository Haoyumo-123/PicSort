package com.picsort.demo

import com.picsort.demo.data.Catalog
import com.picsort.demo.data.stableMediaId
import com.picsort.demo.domain.Media
import com.picsort.demo.domain.ReviewState
import com.picsort.demo.navigation.AppState
import com.picsort.demo.navigation.Page
import com.picsort.demo.platform.GalleryAccess
import org.junit.Assert.*
import org.junit.Test

class GalleryStateTest {
    private val full = GalleryAccess(photos = true, videos = true, selected = false)
    private val partial = GalleryAccess(photos = false, videos = false, selected = true)

    private fun item(id: String, bucket: String = "primary:1") =
        Media(id, "$id.jpg", 0, bucket, 1, null, 100, 100, uri = id, albumLabel = "相机")

    @Test fun equalAlbumNamesOnDifferentVolumesRemainSeparate() {
        val catalogue = Catalog(listOf(item("a", "primary:1"), item("b", "sd:1")))
        assertEquals(listOf("primary:1", "sd:1"), catalogue.albums.map { it.id })
        assertEquals(listOf("相机", "相机"), catalogue.albums.map { it.name })
    }

    @Test fun newMediaDoesNotReorderAnActiveSession() {
        val existing = Catalog(listOf(item("a"), item("b")))
        val review = ReviewState().start("相册", listOf("b", "a"))
        val original = AppState(catalog = existing, review = review)
        val result = original.withCatalog(Catalog(existing.media + item("c")), full)
        assertEquals(listOf("b", "a"), result.review.session?.ordered)
        assertEquals("b", result.review.session?.current)
        assertNotNull(result.catalog.byId["c"])
    }

    @Test fun missingCurrentAndPreviewMoveToAVisibleNeighbour() {
        val original = AppState(review = ReviewState().start("相册", listOf("a", "b", "c")).navigate(1),
            stack = listOf(Page.Home, Page.Review, Page.Preview("b")))
        val result = original.withCatalog(Catalog(listOf(item("a"), item("c"))), partial)
        assertEquals(Page.Review, result.page)
        assertEquals("c", result.review.session?.current)
        assertEquals(setOf("a", "b", "c"), result.review.session?.viewed)
        assertEquals(listOf("a", "b", "c"), result.review.session?.ordered)
    }

    @Test fun revokedItemsAreHiddenAndTheirSavedRecordsRemain() {
        val review = ReviewState().start("相册", listOf("a", "b")).mark("a")
        val result = AppState(review = review).withCatalog(Catalog(), GalleryAccess(false, false, false))
        assertTrue(result.review.available.isEmpty())
        assertEquals(listOf("a"), result.review.pending)
        assertEquals("b", result.review.session?.current)
        assertNull(result.review.currentId)
        assertFalse(result.review.canUndo)
        val regranted = result.withCatalog(Catalog(listOf(item("a"), item("b"))), full)
        assertEquals("b", regranted.review.currentId)
        assertTrue(regranted.review.canUndo)
    }
    @Test fun recycledUrisCannotInheritAnOldMark() {
        val uri = "content://media/external_primary/images/media/42"
        val oldId = stableMediaId(uri, "version-a", 12, 10)
        val replacement = stableMediaId(uri, "version-a", 14, 10)
        val rebuiltProvider = stableMediaId(uri, "version-b", 12, 10)
        assertNotEquals(oldId, replacement)
        assertNotEquals(oldId, rebuiltProvider)
        val persisted = ReviewState().start("相机", listOf(oldId)).mark(oldId)
        val reloaded = persisted.project(setOf(replacement))
        assertNull(reloaded.currentId)
        assertFalse(reloaded.canUndo)
        assertEquals(replacement, reloaded.start("相机", listOf(replacement)).currentId)
    }
}
