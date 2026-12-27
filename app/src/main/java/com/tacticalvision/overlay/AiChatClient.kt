package com.tacticalvision.overlay

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Connects the companion to the user's NEXORA Workers AI chat endpoint.
 * Only the spoken question and compact text telemetry are sent; no screenshots/audio are uploaded.
 */
class AiChatClient(context: Context) {
    companion object {
        private const val CHAT_URL = "https://nexora-aiya.beratkilicer13.workers.dev/api/ai/chat"
        private const val PREFS = "tactical_vision_ai"
        private const val CUSTOMER_KEY = "customer_id"
    }

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val customerId: String by lazy {
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(CUSTOMER_KEY, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(CUSTOMER_KEY, it).apply()
        }
    }

    fun send(question: String, liveContext: String, onResult: (Result<String>) -> Unit) {
        executor.execute {
            val result = runCatching {
                val message = buildString {
                    append(question.trim())
                    if (liveContext.isNotBlank()) {
                        append("\n\nOyun sırasında alınan metinsel bağlam:\n")
                        append(liveContext)
                    }
                }
                val payload = JSONObject()
                    .put("customer_id", customerId)
                    .put("message", message)
                    .toString()

                val connection = (URL(CHAT_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 7000
                    readTimeout = 12000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }

                try {
                    connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val code = connection.responseCode
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val response = stream?.use { input ->
                        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
                    }.orEmpty()
                    if (code !in 200..299) {
                        val detail = response.replace(Regex("\\s+"), " ").trim().take(350)
                        throw IllegalStateException("NEXORA HTTP $code${if (detail.isNotBlank()) ": $detail" else ""}")
                    }
                    extractReply(response)
                } finally {
                    connection.disconnect()
                }
            }
            mainHandler.post { onResult(result) }
        }
    }

    private fun extractReply(raw: String): String {
        val root = JSONObject(raw)
        val keys = listOf("reply", "response", "answer", "output", "text", "content")
        fun find(value: JSONObject, depth: Int): String? {
            if (depth > 3) return null
            for (key in keys) {
                val candidate = value.opt(key)
                if (candidate is String && candidate.isNotBlank()) return candidate.trim()
            }
            for (key in listOf("data", "result", "message")) {
                val nested = value.optJSONObject(key) ?: continue
                find(nested, depth + 1)?.let { return it }
            }
            return null
        }
        return find(root, 0) ?: throw IllegalStateException("NEXORA yanıt biçimi tanınmadı")
    }

    fun close() {
        executor.shutdownNow()
    }
}
