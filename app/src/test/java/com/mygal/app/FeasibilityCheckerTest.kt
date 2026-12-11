package com.mygal.app.engine

import com.mygal.app.model.ExportMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeasibilityCheckerTest {

    @Test
    fun fastTrimContainerSupported_mp4AvcAac_returnsTrue() {
        assertTrue(
            FeasibilityLogic.isFastTrimContainerSupported(
                mimeType = "video/mp4",
                videoMime = "video/avc",
                audioMime = "audio/mp4a-latm"
            )
        )
    }

    @Test
    fun fastTrimContainerSupported_webmVp9_returnsFalse() {
        assertFalse(
            FeasibilityLogic.isFastTrimContainerSupported(
                mimeType = "video/webm",
                videoMime = "video/x-vnd.on2.vp9",
                audioMime = "audio/opus"
            )
        )
    }

    @Test
    fun evaluateStorage_blocksWhenInsufficientAndWarnsWhenTight() {
        val (okBlocked, warnBlocked) = FeasibilityLogic.evaluateStorage(
            estimatedBytes = 50_000_000L,
            availableBytes = 40_000_000L
        )
        assertFalse(okBlocked)
        assertTrue(warnBlocked.isNotEmpty())

        val (okTight, warnTight) = FeasibilityLogic.evaluateStorage(
            estimatedBytes = 50_000_000L,
            availableBytes = 55_000_000L
        )
        assertTrue(okTight)
        assertTrue(warnTight.isNotEmpty())

        val (okGood, warnGood) = FeasibilityLogic.evaluateStorage(
            estimatedBytes = 50_000_000L,
            availableBytes = 200_000_000L
        )
        assertTrue(okGood)
        assertEquals(0, warnGood.size)
    }

    @Test
    fun estimateVideoOutputBytes_lightModeSmallerThanHighBitrateOriginal() {
        val orig = FeasibilityLogic.estimateVideoOutputBytes(
            sourceBytes = 60_000_000L,
            totalDurationMs = 10_000L,
            trimDurationMs = 5_000L,
            exportMode = ExportMode.ORIGINAL
        )
        val light = FeasibilityLogic.estimateVideoOutputBytes(
            sourceBytes = 60_000_000L,
            totalDurationMs = 10_000L,
            trimDurationMs = 5_000L,
            exportMode = ExportMode.LIGHT
        )
        assertEquals(30_000_000L, orig)
        assertTrue(light < orig)
    }
}
