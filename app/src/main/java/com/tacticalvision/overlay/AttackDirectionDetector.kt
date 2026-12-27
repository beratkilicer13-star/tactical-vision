package com.tacticalvision.overlay

import android.media.Image
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Detects visible red directional damage cues near the screen edge.
 * It does not inspect game memory or infer hidden player coordinates.
 */
class AttackDirectionDetector {
    data class Detection(
        val dx: Float,
        val dy: Float,
        val confidence: Float,
        val label: String,
        val timestampMs: Long
    )

    fun analyze(image: Image): Detection? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val counts = IntArray(8)
        val sumX = FloatArray(8)
        val sumY = FloatArray(8)
        val minRadius = 0.70f
        val topLimit = (height * 0.035f).toInt()
        val bottomLimit = (height * 0.93f).toInt()

        // Keep sampling bounded while responding on the first qualifying frame.
        for (y in topLimit until bottomLimit step 2) {
            val ny = ((y.toFloat() / height) - 0.5f) * 2f
            for (x in 0 until width step 2) {
                val nx = ((x.toFloat() / width) - 0.5f) * 2f
                if (max(abs(nx), abs(ny)) < minRadius) continue

                val offset = y * rowStride + x * pixelStride
                if (offset + 2 >= buffer.limit()) continue
                val red = buffer.get(offset).toInt() and 0xFF
                val green = buffer.get(offset + 1).toInt() and 0xFF
                val blue = buffer.get(offset + 2).toInt() and 0xFF
                if (red < 150 || red - green < 58 || red - blue < 48 || red < green * 1.35f) continue

                val length = sqrt(nx * nx + ny * ny).coerceAtLeast(0.001f)
                val dx = nx / length
                val dy = ny / length
                val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                val sector = (((angle + 22.5f + 360f) % 360f) / 45f).toInt().coerceIn(0, 7)
                val weight = (red - max(green, blue)).toFloat()
                counts[sector]++
                sumX[sector] += dx * weight
                sumY[sector] += dy * weight
            }
        }

        var bestSector = -1
        var bestCount = 0
        for (i in counts.indices) {
            if (counts[i] > bestCount) {
                bestCount = counts[i]
                bestSector = i
            }
        }
        if (bestSector < 0 || bestCount < 12) return null

        val magnitude = sqrt(
            sumX[bestSector] * sumX[bestSector] +
                sumY[bestSector] * sumY[bestSector]
        )
        if (magnitude <= 0f) return null

        val dx = sumX[bestSector] / magnitude
        val dy = sumY[bestSector] / magnitude
        val confidence = (bestCount / 90f).coerceIn(0.25f, 0.95f)
        return Detection(dx, dy, confidence, sectorLabel(bestSector), System.currentTimeMillis())
    }

    private fun sectorLabel(sector: Int): String = when (sector) {
        0 -> "SAĞ"
        1 -> "SAĞ-ALT"
        2 -> "ALT"
        3 -> "SOL-ALT"
        4 -> "SOL"
        5 -> "SOL-ÜST"
        6 -> "ÜST"
        else -> "SAĞ-ÜST"
    }
}
