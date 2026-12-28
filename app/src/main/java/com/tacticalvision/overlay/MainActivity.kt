package com.tacticalvision.overlay

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.os.StatFs
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.database.Cursor

class MainActivity : Activity() {

    private lateinit var projectionManager: MediaProjectionManager
    private lateinit var statusText: TextView

    companion object {
        private const val REQUEST_OVERLAY = 4101
        private const val REQUEST_CAPTURE = 4102
        private const val REQUEST_MICROPHONE = 4103
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        if (::statusText.isInitialized) refreshStatus()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(22))
            setBackgroundColor(0xFF090D0B.toInt())
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        scroll.addView(content)
        content.addView(label("TACTICAL VISION", 26f, 0xFFE8F4EB.toInt(), true, 18))
        content.addView(label("AI COMPANION  /  VOICE FOUNDATION", 11f, 0xFF8DFF6A.toInt(), true, 22))

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(0xFF121A15.toInt(), dp(16).toFloat(), 0xFF26392C.toInt())
        }
        panel.addView(label("SİSTEM DURUMU", 12f, 0xFF8DFF6A.toInt(), true, 8))
        statusText = label("İzinler kontrol ediliyor…", 14f, 0xFFDDE8DF.toInt(), false, 0)
        panel.addView(statusText)
        content.addView(panel, matchWidth().apply { bottomMargin = dp(20) })

        content.addView(actionButton("GEMMA 4 E2B MODELİNİ İNDİR · 2.58 GB") { startGemmaDownload() })
        content.addView(actionButton("OVERLAY İZNİNİ AÇ") { requestOverlayPermission() }, spaced())
        content.addView(actionButton("CANLI ANALİZ + SESLİ ASİSTANI BAŞLAT") { startCaptureFlow() }, spaced())
        content.addView(actionButton("MAÇ KAYDINI ANALİZ ET") {
            startActivity(Intent(this, RecordingAnalysisActivity::class.java))
        }, spaced())
        content.addView(actionButton("SİSTEMİ DURDUR", danger = true) { stopOverlay() }, spaced())
        content.addView(actionButton("SHIZUKU KOMUTUNU KOPYALA") { copyShizukuCommand() }, spaced())
        content.addView(actionButton("SHIZUKU'YU AÇ / İNDİR") { openShizuku() }, spaced())

        val info = label(
            "YENİ: Türkçe mikrofon girişi ve oyun üstü sesli asistan temeli.\n" +
                "• Canlı ekran analizi ve oyun HUD yazıları için cihaz içi OCR.\n" +
                "• Mikrofonla Türkçe konuşma; yanıt bitince otomatik yeniden dinleme.\n" +
                "• NEXORA Workers AI, sorunu ve metinsel oyun bağlamını yanıtlar.\n\n" +
                "Gizlilik: Ekran görüntüsü ve ham mikrofon kaydı NEXORA’ya gönderilmez. Tanınan konuşma metni ve kısa HUD özeti gönderilebilir; sunucu sohbet geçmişini saklayabilir. Görünmeyen rakip konumu çıkarılmaz.",
            13f, 0xFFAAB8AE.toInt(), false, 20
        )
        content.addView(info)
        setContentView(scroll)
        refreshStatus()
    }

    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            toast("Overlay izni zaten açık")
            refreshStatus()
            return
        }
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        startActivityForResult(intent, REQUEST_OVERLAY)
    }

    private fun startCaptureFlow() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Önce overlay iznini aç")
            requestOverlayPermission()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MICROPHONE)
            return
        }
        requestCaptureConsent()
    }

    private fun requestCaptureConsent() {
        startActivityForResult(projectionManager.createScreenCaptureIntent(), REQUEST_CAPTURE)
    }

    @Deprecated("Runtime permission callback retained for broad Android compatibility")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MICROPHONE) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                toast("Mikrofon izni verildi")
            } else {
                toast("Mikrofon izni verilmedi; canlı analiz sesli sohbet olmadan başlayacak")
            }
            requestCaptureConsent()
        }
    }

    @Deprecated("Activity result callback retained for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_OVERLAY -> {
                toast(if (Settings.canDrawOverlays(this)) "Overlay izni verildi" else "Overlay izni verilmedi")
                refreshStatus()
            }
            REQUEST_CAPTURE -> {
                if (resultCode == RESULT_OK && data != null) {
                    val serviceIntent = Intent(this, OverlayService::class.java).apply {
                        putExtra(EXTRA_RESULT_CODE, resultCode)
                        putExtra(EXTRA_RESULT_DATA, data)
                    }
                    startForegroundService(serviceIntent)
                    toast("Canlı analiz başlatılıyor")
                } else toast("Ekran yakalama izni verilmedi")
            }
        }
    }

    private fun stopOverlay() {
        stopService(Intent(this, OverlayService::class.java))
        toast("Tactical Vision durduruldu")
    }

    private fun copyShizukuCommand() {
        val command = "appops set $packageName SYSTEM_ALERT_WINDOW allow"
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Tactical Vision overlay permission", command))
        toast("Komut kopyalandı. Shizuku rish terminalinde çalıştır.")
    }

    private fun openShizuku() {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
        }.onFailure { toast("Shizuku sayfası açılamadı") }
    }

    private fun refreshStatus() {
        val overlay = if (Settings.canDrawOverlays(this)) "VERİLDİ" else "GEREKLİ"
        val mic = if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "VERİLDİ" else "BAŞLATIRKEN İSTENECEK"
        val shizuku = if (packageInstalled("moe.shizuku.privileged.api")) "KURULU" else "KURULU DEĞİL (İSTEĞE BAĞLI)"
        statusText.text = "Overlay: $overlay\nMikrofon: $mic\nShizuku: $shizuku\nGemma 4: ${gemmaDownloadStatus()}\nCanlı analiz: servis başlatılınca aktif"
    }

    private fun startGemmaDownload() {
        if (GemmaLocalEngine.isModelDownloaded(this)) {
            toast("Gemma modeli zaten indirilmiş")
            refreshStatus()
            return
        }
        val target = GemmaLocalEngine.modelFile(this)
        val parent = target.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val availableBytes = StatFs((getExternalFilesDir(null) ?: filesDir).absolutePath).availableBytes
        if (availableBytes < 3_000_000_000L) {
            toast("Gemma için en az 3 GB boş depolama alanı gerekli")
            return
        }
        val request = DownloadManager.Request(Uri.parse(GemmaLocalEngine.MODEL_URL))
            .setTitle("Gemma 4 E2B")
            .setDescription("Çevrimdışı yapay zekâ modeli indiriliyor · yaklaşık 2.58 GB")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedOverMetered(false)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(this, null, GemmaLocalEngine.MODEL_FILE_NAME)
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = manager.enqueue(request)
        getSharedPreferences("tactical_vision_ai", Context.MODE_PRIVATE)
            .edit().putLong("gemma_download_id", id).apply()
        toast("Gemma indiriliyor. Wi-Fi bağlantısı açık kalmalı.")
        refreshStatus()
    }

    private fun gemmaDownloadStatus(): String {
        if (GemmaLocalEngine.isModelDownloaded(this)) return "İNDİRİLDİ · çevrimdışı hazır"
        val id = getSharedPreferences("tactical_vision_ai", Context.MODE_PRIVATE)
            .getLong("gemma_download_id", -1L)
        if (id < 0L) return "İNDİRİLMEDİ"
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor: Cursor = manager.query(DownloadManager.Query().setFilterById(id))
        cursor.use {
            if (!it.moveToFirst()) return "İNDİRME KAYDI BULUNAMADI"
            return when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_PENDING -> "SIRADA"
                DownloadManager.STATUS_RUNNING -> {
                    val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    if (total > 0L) "İNDİRİLİYOR · ${(downloaded * 100 / total).coerceIn(0, 100)}%"
                    else "İNDİRİLİYOR"
                }
                DownloadManager.STATUS_PAUSED -> "DURAKLATILDI · Wi-Fi bekleniyor"
                DownloadManager.STATUS_SUCCESSFUL -> "DOSYA DOĞRULAMASI BEKLENİYOR"
                DownloadManager.STATUS_FAILED -> "İNDİRME HATASI · kod ${it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))}"
                else -> "DURUM BİLİNMİYOR"
            }
        }
    }

    private fun packageInstalled(name: String): Boolean = try {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(name, 0)
        true
    } catch (_: Exception) { false }

    private fun actionButton(text: String, danger: Boolean = false, action: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 14f
            setTextColor(if (danger) 0xFFFFDADA.toInt() else 0xFF09110B.toInt())
            background = rounded(if (danger) 0xFF6B2727.toInt() else 0xFF8DFF6A.toInt(), dp(12).toFloat())
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { action() }
            layoutParams = matchWidth()
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean, bottom: Int): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.START
            setLineSpacing(dp(3).toFloat(), 1f)
            if (bottom > 0) setPadding(0, 0, 0, dp(bottom))
        }
    }

    private fun rounded(color: Int, radius: Float, stroke: Int? = null) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )
    private fun spaced() = matchWidth().apply { topMargin = dp(10) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}