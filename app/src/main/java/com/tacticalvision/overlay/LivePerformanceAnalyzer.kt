package com.tacticalvision.overlay

/** Lightweight live pipeline telemetry; it does not infer player positions or game state. */
class LivePerformanceAnalyzer {
    data class Metrics(val fps: Float, val processingMs: Long, val timestampMs: Long)
    private var previousFrameAt = 0L
    private var smoothedFps = 0f

    @Synchronized
    fun recordFrame(frameStartedAt: Long, completedAt: Long): Metrics {
        val interval = if (previousFrameAt == 0L) 0L else frameStartedAt - previousFrameAt
        previousFrameAt = frameStartedAt
        if (interval > 0L) {
            val instantFps = (1000f / interval.toFloat()).coerceIn(0f, 60f)
            smoothedFps = if (smoothedFps == 0f) instantFps else smoothedFps * 0.78f + instantFps * 0.22f
        }
        return Metrics(smoothedFps, (completedAt - frameStartedAt).coerceAtLeast(0L), completedAt)
    }

    @Synchronized
    fun reset() { previousFrameAt = 0L; smoothedFps = 0f }
}
