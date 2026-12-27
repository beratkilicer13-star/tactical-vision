package com.tacticalvision.overlay

import android.media.Image
import kotlin.math.sqrt

/**
 * Estimates visible-frame clarity from sampled luminance.
 * This is image-quality analysis, not player or object detection.
 */
class SceneVisibilityAnalyzer {
    data class SceneStatus(
        val label: String,
        val detail: String,
        val timestampMs: Long
    )

    fun analyze(image: Image): SceneStatus {
        val plane = image.planes.firstOrNull()
            ?: return SceneStatus("GÖRÜŞ BİLİNMİYOR", "Görüntü okunamadı", System.currentTimeMillis())
        val buffer = plane.buffer.duplicate()
        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        var sum = 0.0
        var sumSquares = 0.0
        var samples = 0

        for (y in 0 until height step 8) {
            for (x in 0 until width step 8) {
                val offset = y * rowStride + x * pixelStride
                if (offset + 2 >= buffer.limit()) continue
                val r = buffer.get(offset).toInt() and 0xFF
                val g = buffer.get(offset + 1).toInt() and 0xFF
                val b = buffer.get(offset + 2).toInt() and 0xFF
                val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
                sum += luminance
                sumSquares += luminance * luminance
                samples++
            }
        }

        if (samples == 0) {
            return SceneStatus("GÖRÜŞ BİLİNMİYOR", "Örnek alınamadı", System.currentTimeMillis())
        }

        val mean = sum / samples
        val variance = (sumSquares / samples - mean * mean).coerceAtLeast(0.0)
        val contrast = sqrt(variance)

        val result = when {
            mean < 48.0 -> "SAHNE ÇOK KARANLIK" to "Parlaklık düşük"
            mean > 218.0 -> "SAHNE ÇOK PARLAK" to "Parlak alanlar baskın"
            contrast < 23.0 -> "KONTRAST DÜŞÜK" to "Görüntü ayrıntısı zayıf"
            else -> "GÖRÜŞ NORMAL" to "Parlaklık ve kontrast dengeli"
        }
        return SceneStatus(result.first, result.second, System.currentTimeMillis())
    }
}
