package com.tacticalvision.overlay

import android.media.Image
import kotlin.math.abs

/** Estimates frame-to-frame motion in the central gameplay region. It is a camera-motion
 * indicator only: it does not detect targets, crosshair position, or opponent locations. */
class ScreenMotionAnalyzer {
    data class MotionStatus(val score: Int, val label: String, val timestampMs: Long)
    private var previous = FloatArray(0)

    @Synchronized
    fun analyze(image: Image): MotionStatus {
        val plane = image.planes.firstOrNull() ?: return MotionStatus(0, "ÖLÇÜLEMİYOR", System.currentTimeMillis())
        val buffer = plane.buffer.duplicate()
        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val left = width / 5
        val right = width * 4 / 5
        val top = height / 5
        val bottom = height * 4 / 5
        val stepX = 12
        val stepY = 12
        val cols = ((right - left) + stepX - 1) / stepX
        val rows = ((bottom - top) + stepY - 1) / stepY
        val current = FloatArray(cols * rows)
        var index = 0
        for (y in top until bottom step stepY) {
            for (x in left until right step stepX) {
                val offset = y * rowStride + x * pixelStride
                if (offset + 2 >= buffer.limit()) continue
                val r = buffer.get(offset).toInt() and 0xFF
                val g = buffer.get(offset + 1).toInt() and 0xFF
                val b = buffer.get(offset + 2).toInt() and 0xFF
                current[index++] = 0.2126f * r + 0.7152f * g + 0.0722f * b
            }
        }
        if (previous.size != index || index == 0) {
            previous = current.copyOf(index)
            return MotionStatus(0, "ÖLÇÜLÜYOR", System.currentTimeMillis())
        }
        var total = 0f
        for (i in 0 until index) total += abs(current[i] - previous[i])
        previous = current.copyOf(index)
        val averageDelta = total / index
        val score = (100f - averageDelta * 1.65f).toInt().coerceIn(0, 100)
        val label = when {
            averageDelta < 7f -> "SAKİN"
            averageDelta < 18f -> "HAREKETLİ"
            else -> "YOĞUN HAREKET"
        }
        return MotionStatus(score, label, System.currentTimeMillis())
    }

    @Synchronized
    fun reset() { previous = FloatArray(0) }
}
