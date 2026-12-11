package com.mygal.app.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class TrimRangeValidatorTest {

    @Test
    fun clampRange_enforcesMinimumDuration() {
        val (start, end) = TrimRangeValidator.clampRange(
            startMs = 4900L,
            endMs = 4950L,
            totalDurationMs = 5000L
        )
        assertEquals(4500L, start)
        assertEquals(5000L, end)
    }

    @Test
    fun formatDuration_formatsMinutesSecondsAndTenths() {
        assertEquals("01:05", TrimRangeValidator.formatDuration(65_000L, includeTenths = false))
        assertEquals("01:05.4", TrimRangeValidator.formatDuration(65_420L, includeTenths = true))
    }
}
