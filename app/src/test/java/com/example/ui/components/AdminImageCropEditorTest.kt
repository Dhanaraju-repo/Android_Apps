package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AdminImageCropEditorTest {

    @Test
    fun cropUsesTheSelectedPanAndPreservesAspectRatio() {
        val source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        for (x in 0 until source.width) {
            for (y in 0 until source.height) {
                source.setPixel(x, y, Color.rgb(x % 256, y % 256, 20))
            }
        }

        val frame = CropFrame.forViewport(
            bitmap = source,
            zoom = 1f,
            pan = Offset(x = 24f, y = 0f),
            viewportWidth = 240f,
            viewportHeight = 240f
        )

        val cropped = cropBitmap(source, frame)

        assertEquals(300, cropped.width)
        assertEquals(300, cropped.height)
        assertEquals(source.getPixel(170, 150), cropped.getPixel(150, 150))
        assertTrue(cropped.width.toFloat() / cropped.height in 0.99f..1.01f)
    }

    @Test
    fun cropFitsWideAspectWithoutStretching() {
        val source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val frame = CropFrame.forViewport(
            bitmap = source,
            zoom = 1f,
            pan = Offset.Zero,
            viewportWidth = 320f,
            viewportHeight = 180f
        )

        val cropped = cropBitmap(source, frame)

        assertEquals(400, cropped.width)
        assertTrue(cropped.height in 224..226)
        assertTrue(cropped.width.toFloat() / cropped.height in 1.77f..1.79f)
    }
}
