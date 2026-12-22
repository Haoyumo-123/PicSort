package com.picsort.demo

import com.picsort.demo.domain.*
import com.picsort.demo.platform.fit
import org.junit.Assert.*
import org.junit.Test

class CompressionSafetyTest {
    @Test fun targetBoundsPreserveLandscapeAndPortraitWithoutUpscaling() {
        assertEquals(1920 to 1080, fit(3840, 2160, 1920, 1080))
        assertEquals(1080 to 1920, fit(2160, 3840, 1080, 1920))
        assertEquals(320 to 240, fit(320, 240, 1000, 1000))
        assertEquals(1280 to 840, fit(3200, 2100, 1280, 840))
    }

    @Test fun exportNamesAreIndependentAndRetainTheSelectedFileType() {
        val original = Media("identity", "example.jpg", 0, "camera", 1, 100L, 40, 40)
        val first = CompressionJob("first", original, CompressionSpec(20, 20, "JPEG"), 1)
        val second = first.copy(id = "second", spec = first.spec.copy(format = "WebP"))
        assertEquals("example.jpg", first.source.name)
        assertEquals("example-PicSort-first.jpg", first.displayName)
        assertEquals("example-PicSort-second.webp", second.displayName)
        assertEquals("image/webp", second.spec.mime)
    }

    @Test fun longSourceNamesRemainValidForTheMediaStoreJournal() {
        val original = Media("id", "旅行".repeat(70) + ".jpg", 0, "camera", 1, 1L, 40, 40)
        val job = CompressionJob("0123456789abcdef0123456789abcdef0123", original,
            CompressionSpec(20, 20), 1L)
        assertTrue(job.displayName.toByteArray().size < 200)
        assertTrue(job.displayName.endsWith("0123456789abcdef0123456789abcdef0123.jpg"))
    }

    @Test fun largeReviewRetainsOrderAndSeparateMarkedIds() {
        for (amount in listOf(100, 1_000, 10_001)) {
            val ids = (1..amount).map { "media-$it" }
            val current = ReviewState().start("相机", ids).navigate(1).mark(ids[1])
            assertEquals(ids[2], current.currentId)
            assertEquals(amount - 1, current.available.size)
            assertEquals(ids, current.undo().available)
        }
    }
}
