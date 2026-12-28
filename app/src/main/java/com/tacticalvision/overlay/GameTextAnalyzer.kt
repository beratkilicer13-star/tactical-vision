package com.tacticalvision.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.Image
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Higher-resolution, contrast-enhanced on-device OCR for visible game HUD text.
 * It extracts text only; it does not identify players, icons, or hidden objects.
 * Frames are processed in memory and never persisted.
 */
class GameTextAnalyzer {
    data class GameTextStatus(
        val lines: List<String>,
        val timestampMs: Long
    ) {
        fun summary(): String = lines.joinToString(" | ")
    }

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val inFlight = AtomicBoolean(false)
    @Volatile private var lastSubmittedAt = 0L

    fun analyze(image: Image, onResult: (GameTextStatus) -> Unit) {
        val now = System.currentTimeMillis()
        if (now - lastSubmittedAt < 1100L || !inFlight.compareAndSet(false, true)) return
        lastSubmittedAt = now

        val source = try {
            imageToBitmap(image)
        } catch (_: Exception) {
            inFlight.set(false)
            return
        }

        val enhanced = try {
            enhanceForOcr(source)
        } catch (_: Exception) {
            source
        }
        if (enhanced !== source) source.recycle()

        val input = InputImage.fromBitmap(enhanced, 0)
        recognizer.process(input)
            .addOnSuccessListener { result ->
                val lines = result.textBlocks
                    .flatMap { block -> block.lines.map { line ->
                        line.text.replace(Regex("\\s+"), " ").trim()
                    } }
                    .filter { line ->
                        line.length >= 2 &&
                            line.any { it.isLetterOrDigit() } &&
                            !line.matches(Regex("^[|._\\-–—]+$"))
                    }
                    .distinct()
                    .take(20)
                if (lines.isNotEmpty()) onResult(GameTextStatus(lines, now))
            }
            .addOnFailureListener { error ->
                android.util.Log.w("TacticalVisionOCR", "Text recognition failed", error)
            }
            .addOnCompleteListener {
                runCatching { enhanced.recycle() }
                inFlight.set(false)
            }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        require(image.format == android.graphics.PixelFormat.RGBA_8888) {
            "Unsupported capture pixel format"
        }
        val plane = image.planes.first()
        val buffer: ByteBuffer = plane.buffer.duplicate()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        require(pixelStride >= 3 && bytes.size >= rowStride * (height - 1) + width * pixelStride)

        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val row = y * rowStride
            val out = y * width
            for (x in 0 until width) {
                val offset = row + x * pixelStride
                val r = bytes[offset].toInt() and 0xFF
                val g = bytes[offset + 1].toInt() and 0xFF
                val b = bytes[offset + 2].toInt() and 0xFF
                pixels[out + x] = Color.rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun enhanceForOcr(source: Bitmap): Bitmap {
        val scale = 1.5f
        val width = (source.width * scale).toInt()
        val height = (source.height * scale).toInt()
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            // Mild contrast boost; preserve color so game text remains distinguishable.
            colorFilter = android.graphics.ColorMatrixColorFilter(
                android.graphics.ColorMatrix(
                    floatArrayOf(
                        1.18f, 0f, 0f, 0f, -12f,
                        0f, 1.18f, 0f, 0f, -12f,
                        0f, 0f, 1.18f, 0f, -12f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        canvas.drawBitmap(source, Rect(0, 0, source.width, source.height),
            Rect(0, 0, width, height), paint)
        return output
    }

    fun close() {
        runCatching { recognizer.close() }
    }
}
