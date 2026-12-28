package com.tacticalvision.overlay

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Content
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device Gemma runtime. The model is downloaded separately and is never bundled in the APK.
 * CPU is used as the compatibility baseline; device-specific GPU acceleration can be enabled
 * after a real-device compatibility test.
 */
class GemmaLocalEngine(context: Context) {
    companion object {
        const val MODEL_FILE_NAME = "gemma-4-E2B-it.litertlm"
        const val MODEL_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
        private const val MIN_MODEL_BYTES = 2_400_000_000L

        fun modelFile(context: Context): File =
            File(context.getExternalFilesDir(null) ?: context.filesDir, MODEL_FILE_NAME)

        fun isModelDownloaded(context: Context): Boolean =
            modelFile(context).let { it.exists() && it.length() >= MIN_MODEL_BYTES }
    }

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val initializing = AtomicBoolean(false)
    @Volatile private var engine: Engine? = null
    @Volatile private var conversation: Conversation? = null
    @Volatile var isReady: Boolean = false
        private set

    fun initialize(onResult: (Result<Unit>) -> Unit) {
        if (isReady) {
            onResult(Result.success(Unit))
            return
        }
        if (!initializing.compareAndSet(false, true)) return

        executor.execute {
            val result = runCatching {
                check(isModelDownloaded(appContext)) {
                    "Gemma modeli bulunamadı veya indirme tamamlanmadı."
                }
                val model = modelFile(appContext)
                val newEngine = Engine(
                    EngineConfig(
                        modelPath = model.absolutePath,
                        backend = Backend.CPU(),
                        visionBackend = Backend.CPU(),
                        cacheDir = appContext.cacheDir.absolutePath
                    )
                )
                newEngine.initialize()
                val newConversation = newEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(
                            "Sen Tactical Vision adlı PUBG Mobile taktik koçusun. " +
                                "Yalnızca kullanıcı tarafından verilen görünür ekran/OCR ve ölçüm verilerine dayan. " +
                                "Görmediğin oyuncu, düşman konumu, duvar arkası veya oyun olayını asla uydurma. " +
                                "Belirsizliği açıkça söyle. Türkçe, kısa ve uygulanabilir öneriler ver. " +
                                "Hile, ESP veya gizli hedef takibi önerme."
                        )
                    )
                )
                engine = newEngine
                conversation = newConversation
                isReady = true
            }
            initializing.set(false)
            mainHandler.post { onResult(result) }
        }
    }

    fun send(prompt: String, imageFile: File? = null, onResult: (Result<String>) -> Unit) {
        val activeConversation = conversation
        if (!isReady || activeConversation == null) {
            onResult(Result.failure(IllegalStateException("Gemma henüz hazır değil.")))
            return
        }
        executor.execute {
            val output = StringBuilder()
            val completed = AtomicBoolean(false)
            try {
                val input = if (imageFile != null && imageFile.exists()) {
                    Contents.of(Content.ImageFile(imageFile.absolutePath), Content.Text(prompt))
                } else {
                    Contents.of(Content.Text(prompt))
                }
                activeConversation.sendMessageStream(input, object : MessageCallback {
                    override fun onMessage(message: Message) {
                        val part = message.toString()
                        if (part.isNotBlank()) output.append(part)
                    }

                    override fun onDone() {
                        if (completed.compareAndSet(false, true)) {
                            val answer = output.toString().trim()
                            mainHandler.post {
                                onResult(
                                    if (answer.isNotBlank()) Result.success(answer)
                                    else Result.failure(IllegalStateException("Gemma boş yanıt üretti."))
                                )
                            }
                        }
                    }

                    override fun onError(throwable: Throwable) {
                        if (completed.compareAndSet(false, true)) {
                            mainHandler.post { onResult(Result.failure(throwable)) }
                        }
                    }
                })
            } catch (error: Throwable) {
                if (completed.compareAndSet(false, true)) {
                    mainHandler.post { onResult(Result.failure(error)) }
                }
            }
        }
    }

    fun close() {
        isReady = false
        executor.execute {
            runCatching { conversation?.close() }
            conversation = null
            runCatching { engine?.close() }
            engine = null
        }
        executor.shutdown()
    }
}
