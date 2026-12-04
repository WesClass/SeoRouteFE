package com.example.seoroute

import com.example.seoroute.network.posterSize
import org.junit.Assert.assertEquals
import org.junit.Test

class PosterSizeTest {
    @Test
    fun shrinksLongEdgeTo1280KeepingAspectRatio() {
        assertEquals(1280 to 960, posterSize(4000, 3000))
        assertEquals(720 to 1280, posterSize(2250, 4000))
    }

    @Test
    fun leavesSmallImagesAlone() {
        assertEquals(800 to 600, posterSize(800, 600))
    }
}
