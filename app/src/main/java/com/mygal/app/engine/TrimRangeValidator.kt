package com.mygal.app.engine

import java.util.Locale

object TrimRangeValidator {

    const val MIN_TRIM_DURATION_MS = 500L

    fun clampRange(startMs: Long, endMs: Long, totalDurationMs: Long): Pair<Long, Long> {
        if (totalDurationMs <= MIN_TRIM_DURATION_MS) {
            return 0L to totalDurationMs.coerceAtLeast(0L)
        }
        val clampedStart = startMs.coerceIn(0L, totalDurationMs - MIN_TRIM_DURATION_MS)
        val clampedEnd = endMs.coerceIn(clampedStart + MIN_TRIM_DURATION_MS, totalDurationMs)
        return clampedStart to clampedEnd
    }

    fun formatDuration(ms: Long, includeTenths: Boolean = false): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (includeTenths) {
            val tenths = (safeMs % 1000L) / 100L
            String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
