package com.mygal.app.engine

import com.mygal.app.model.ExportMode
import com.mygal.app.model.NormalizedCropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoTransformMathTest {

    @Test
    fun rotatedBoundingSize_90Degrees_swapsDimensions() {
        val size = PhotoTransformMath.rotatedBoundingSize(1000, 500, 90f)
        assertEquals(500, size.width)
        assertEquals(1000, size.height)
    }

    @Test
    fun rotatedBoundingSize_45Degrees_expandsSquareCorrectly() {
        val size = PhotoTransformMath.rotatedBoundingSize(100, 100, 45f)
        assertEquals(141, size.width)
        assertEquals(141, size.height)
    }

    @Test
    fun mapNormalizedCrop_mapsCenterHalfAccurately() {
        val crop = PhotoTransformMath.mapNormalizedCrop(
            rotatedWidth = 1000,
            rotatedHeight = 800,
            crop = NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f)
        )
        assertEquals(250, crop.left)
        assertEquals(200, crop.top)
        assertEquals(500, crop.width)
        assertEquals(400, crop.height)
    }

    @Test
    fun targetOutputSize_lightMode_capsLongestEdgeTo1920() {
        val out = PhotoTransformMath.targetOutputSize(3840, 2160, ExportMode.LIGHT)
        assertEquals(1920, out.width)
        assertEquals(1080, out.height)

        val orig = PhotoTransformMath.targetOutputSize(3840, 2160, ExportMode.ORIGINAL)
        assertEquals(3840, orig.width)
        assertEquals(2160, orig.height)
        assertTrue(out.width < orig.width)
    }
}
