package com.picsort.demo

import com.picsort.demo.data.Catalog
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
        assertEquals(setOf("a", "c"), result.review.session?.viewed)
    }

    @Test fun revokedItemsDoNotRemainInActiveReviewOrPendingList() {
        val review = ReviewState().start("相册", listOf("a", "b")).mark("a")
        val result = AppState(review = review).withCatalog(Catalog(), GalleryAccess(false, false, false))
        assertTrue(result.review.available.isEmpty())
        assertTrue(result.review.pending.isEmpty())
        assertNull(result.review.session?.current)
    }
}
