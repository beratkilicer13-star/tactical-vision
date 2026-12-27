package com.tacticalvision.overlay

import android.graphics.Bitmap
import android.media.Image
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device OCR for readable HUD messages and notifications.
 * Frames are copied for inference and are not persisted.
 */
class GameTextAnalyzer {
    data class GameTextStatus(
        val lines: List<String>,
        val timestampMs: Long
    ) {
        fun summary(): String = lines.joinToString(" · ")
    }

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val inFlight = AtomicBoolean(false)
    @Volatile private var lastSubmittedAt = 0L

    fun analyze(image: Image, onResult: (GameTextStatus) -> Unit) {
        val now = System.currentTimeMillis()
        if (now - lastSubmittedAt < 1400L || !inFlight.compareAndSet(false, true)) return
        lastSubmittedAt = now

        val bitmap = try {
            imageToBitmap(image)
        } catch (_: Exception) {
            inFlight.set(false)
            return
        }

        val input = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(input)
            .addOnSuccessListener { result ->
                val lines = result.textBlocks
                    .flatMap { block -> block.lines.map { it.text.trim() } }
                    .filter { it.length >= 3 }
                    .distinct()
                    .take(12)
                if (lines.isNotEmpty()) onResult(GameTextStatus(lines, now))
            }
            .addOnCompleteListener {
                runCatching { bitmap.recycle() }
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
                pixels[out + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    fun close() {
        runCatching { recognizer.close() }
    }
}
