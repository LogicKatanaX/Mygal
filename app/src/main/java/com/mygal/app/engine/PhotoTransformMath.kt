package com.mygal.app.engine

import com.mygal.app.model.ExportMode
import com.mygal.app.model.NormalizedCropRect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class IntSize2D(val width: Int, val height: Int)

data class PixelCropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

object PhotoTransformMath {

    const val LIGHT_MAX_DIMENSION = 1920

    fun rotatedBoundingSize(srcWidth: Int, srcHeight: Int, totalDegrees: Float): IntSize2D {
        if (srcWidth <= 0 || srcHeight <= 0) return IntSize2D(1, 1)
        val rad = Math.toRadians(totalDegrees.toDouble())
        val cosA = abs(cos(rad))
        val sinA = abs(sin(rad))
        val outW = (srcWidth * cosA + srcHeight * sinA).roundToInt().coerceAtLeast(1)
        val outH = (srcWidth * sinA + srcHeight * cosA).roundToInt().coerceAtLeast(1)
        return IntSize2D(outW, outH)
    }

    fun mapNormalizedCrop(
        rotatedWidth: Int,
        rotatedHeight: Int,
        crop: NormalizedCropRect
    ): PixelCropRect {
        val safeW = rotatedWidth.coerceAtLeast(1)
        val safeH = rotatedHeight.coerceAtLeast(1)

        val l = (crop.left.coerceIn(0f, 0.95f) * safeW).roundToInt().coerceIn(0, safeW - 1)
        val t = (crop.top.coerceIn(0f, 0.95f) * safeH).roundToInt().coerceIn(0, safeH - 1)
        val r = (crop.right.coerceIn(0.05f, 1f) * safeW).roundToInt().coerceIn(l + 1, safeW)
        val b = (crop.bottom.coerceIn(0.05f, 1f) * safeH).roundToInt().coerceIn(t + 1, safeH)

        return PixelCropRect(
            left = l,
            top = t,
            width = (r - l).coerceAtLeast(1),
            height = (b - t).coerceAtLeast(1)
        )
    }

    fun targetOutputSize(
        croppedWidth: Int,
        croppedHeight: Int,
        exportMode: ExportMode
    ): IntSize2D {
        val w = croppedWidth.coerceAtLeast(1)
        val h = croppedHeight.coerceAtLeast(1)
        if (exportMode == ExportMode.ORIGINAL) return IntSize2D(w, h)

        val maxSide = maxOf(w, h)
        if (maxSide <= LIGHT_MAX_DIMENSION) return IntSize2D(w, h)

        val scale = LIGHT_MAX_DIMENSION.toFloat() / maxSide.toFloat()
        return IntSize2D(
            width = (w * scale).roundToInt().coerceAtLeast(1),
            height = (h * scale).roundToInt().coerceAtLeast(1)
        )
    }
}
