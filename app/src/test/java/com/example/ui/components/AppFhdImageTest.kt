package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFhdImageTest {

    @Test
    fun posterOptimizationPreservesUnsplashImageFraming() {
        val url = "https://images.unsplash.com/photo-example?auto=format&fit=crop&w=800"

        val optimized = optimizeImageUrlForFhd(url, preserveAspectRatio = true)

        assertTrue(optimized.orEmpty().contains("fit=max"))
        assertTrue(optimized.orEmpty().contains("w=1200"))
    }

    @Test
    fun otherImageOptimizationKeepsExistingCropBehavior() {
        val optimized = optimizeImageUrlForFhd("https://images.unsplash.com/photo-example")

        assertTrue(optimized.orEmpty().contains("fit=crop"))
    }

    @Test
    fun nonUnsplashImageUrlIsNotRewritten() {
        val url = "https://cdn.example.com/poster.png?size=original"

        assertEquals(url, optimizeImageUrlForFhd(url, preserveAspectRatio = true))
    }
}
