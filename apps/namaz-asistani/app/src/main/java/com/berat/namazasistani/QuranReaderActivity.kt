package com.berat.namazasistani

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class QuranReaderActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var surahTitle: TextView
    private lateinit var verses: TextView
    private lateinit var chooseButton: Button
    private var currentSurah = 1
    private var currentPlainText = ""
    private val surahNames = listOf(
        "Fâtiha", "Bakara", "Âl-i İmrân", "Nisâ", "Mâide", "En’âm", "A’râf", "Enfâl", "Tevbe", "Yûnus",
        "Hûd", "Yûsuf", "Ra’d", "İbrâhîm", "Hicr", "Nahl", "İsrâ", "Kehf", "Meryem", "Tâhâ",
        "Enbiyâ", "Hac", "Mü’minûn", "Nûr", "Furkân", "Şuarâ", "Neml", "Kasas", "Ankebût", "Rûm",
        "Lokmân", "Secde", "Ahzâb", "Sebe", "Fâtır", "Yâsîn", "Sâffât", "Sâd", "Zümer", "Mü’min",
        "Fussilet", "Şûrâ", "Zuhruf", "Duhân", "Câsiye", "Ahkâf", "Muhammed", "Fetih", "Hucurât", "Kâf",
        "Zâriyât", "Tûr", "Necm", "Kamer", "Rahmân", "Vâkıa", "Hadîd", "Mücâdele", "Haşr", "Mümtehine",
        "Saf", "Cum’a", "Münâfikûn", "Teğâbün", "Talâk", "Tahrîm", "Mülk", "Kalem", "Hâkka", "Meâric",
        "Nûh", "Cin", "Müzzemmil", "Müddessir", "Kıyâmet", "İnsân", "Mürselât", "Nebe", "Nâziât", "Abese",
        "Tekvîr", "İnfitâr", "Mutaffifîn", "İnşikâk", "Burûc", "Târık", "A’lâ", "Gâşiye", "Fecr", "Beled",
        "Şems", "Leyl", "Duhâ", "İnşirâh", "Tîn", "Alak", "Kadr", "Beyyine", "Zilzâl", "Âdiyât",
        "Kâria", "Tekâsür", "Asr", "Hümeze", "Fîl", "Kureyş", "Mâûn", "Kevser", "Kâfirûn", "Nasr",
        "Tebbet", "İhlâs", "Felak", "Nâs"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            setBackgroundColor(0xFFF5F1E8.toInt())
        }
        column.addView(TextView(this).apply {
            text = "Kur’an-ı Kerim"
            textSize = 25f
            setTextColor(0xFF18313B.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })
        status = TextView(this).apply {
            text = "Arapça metin ve Diyanet meali yükleniyor…"
            textSize = 13f
            setTextColor(0xFF687A7D.toInt())
            setPadding(0, dp(6), 0, dp(8))
        }
        column.addView(status)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        chooseButton = Button(this).apply {
            text = "Sure seç"
            isAllCaps = false
            setOnClickListener { chooseSurah() }
        }
        controls.addView(chooseButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        controls.addView(Button(this).apply {
            text = "Dinle"
            isAllCaps = false
            setOnClickListener { playSurah() }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        controls.addView(Button(this).apply {
            text = "Paylaş"
            isAllCaps = false
            setOnClickListener { shareSurah() }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        column.addView(controls)
        column.addView(Button(this).apply {
            text = "Tüm Kur’an metnini ve meali indir (çevrimdışı)"
            isAllCaps = false
            setOnClickListener { downloadAll() }
        }, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(8) })
        surahTitle = TextView(this).apply {
            textSize = 20f
            setTextColor(0xFF18313B.toInt())
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(14))
        }
        column.addView(surahTitle)
        verses = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFF18313B.toInt())
            setLineSpacing(dp(5).toFloat(), 1f)
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            setTextIsSelectable(true)
            setPadding(dp(8), dp(8), dp(8), dp(20))
        }
        column.addView(verses)
        column.addView(TextView(this).apply {
            text = "Metin/meâl kaynağı: AlQuran Cloud API. Arapça metin için Tanzil Project kaynak gösterimi ve lisansı. Meâl: Diyanet İşleri Başkanlığı (tr.diyanet)."
            textSize = 11f
            setTextColor(0xFF687A7D.toInt())
            setPadding(dp(4), dp(16), dp(4), dp(4))
        })
        column.addView(Button(this).apply {
            text = "Kaynak ve lisans bilgileri"
            isAllCaps = false
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tanzil.net/docs/Text_License")))
            }
        })
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(column)
        }
        setContentView(scroll)
        loadSurah(1)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun chooseSurah() {
        val picker = NumberPicker(this).apply {
            minValue = 1
            maxValue = 114
            value = currentSurah
            displayedValues = Array(114) { i -> "${i + 1}. ${surahNames[i]}" }
        }
        AlertDialog.Builder(this)
            .setTitle("Sure seç")
            .setView(picker)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Aç") { _, _ -> loadSurah(picker.value) }
            .show()
    }

    private fun cacheFile(number: Int) = File(File(filesDir, "quran_cache"), "surah_${number}.json")

    private fun loadSurah(number: Int) {
        currentSurah = number.coerceIn(1, 114)
        surahTitle.text = "${currentSurah}. ${surahNames[currentSurah - 1]}"
        status.text = "Kayıtlı içerik kontrol ediliyor…"
        verses.text = ""
        executor.execute {
            val file = cacheFile(currentSurah)
            val (json, wasCached) = try {
                if (file.isFile && file.length() > 50) {
                    file.readText(Charsets.UTF_8) to true
                } else {
                    fetchAndCache(currentSurah) to false
                }
            } catch (error: Exception) {
                runOnUiThread { status.text = "İçerik alınamadı: ${error.message ?: "bağlantı hatası"}" }
                return@execute
            }
            runOnUiThread {
                try {
                    renderSurah(JSONObject(json), wasCached)
                } catch (error: Exception) {
                    status.text = "İçerik okunamadı. Bağlantıyı kontrol edip tekrar dene."
                }
            }
        }
    }

    private fun fetchAndCache(number: Int): String {
        val endpoint = "https://api.alquran.cloud/v1/surah/${number}/editions/quran-uthmani,tr.diyanet"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20000
            readTimeout = 30000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "NamazAsistaniAndroid/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("Sunucu HTTP ${connection.responseCode}")
            val raw = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val file = cacheFile(number)
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(raw, Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                file.writeText(raw, Charsets.UTF_8)
                temp.delete()
            }
            return raw
        } finally {
            connection.disconnect()
        }
    }

    private fun renderSurah(root: JSONObject, cached: Boolean) {
        if (root.optInt("code", 0) != 200) throw IllegalStateException("API response not OK")
        val data = root.get("data")
        val editions = when (data) {
            is JSONArray -> data
            is JSONObject -> JSONArray().put(data)
            else -> throw IllegalStateException("Invalid response")
        }
        var arabic: JSONObject? = null
        var translation: JSONObject? = null
        for (i in 0 until editions.length()) {
            val edition = editions.getJSONObject(i)
            when (edition.optString("edition").let { if (it.isBlank()) edition.optString("identifier") else it }) {
                "quran-uthmani" -> arabic = edition
                "tr.diyanet" -> translation = edition
            }
        }
        val ar = arabic ?: editions.optJSONObject(0) ?: throw IllegalStateException("Arabic text missing")
        val tr = translation ?: editions.optJSONObject(1)
        val ayahsAr = ar.getJSONArray("ayahs")
        val ayahsTr = tr?.optJSONArray("ayahs")
        val builder = SpannableStringBuilder()
        for (i in 0 until ayahsAr.length()) {
            val arabicAyah = ayahsAr.getJSONObject(i)
            val number = arabicAyah.optInt("numberInSurah", i + 1)
            val arabicText = arabicAyah.optString("text")
            val start = builder.length
            builder.append("$arabicText  ﴿$number﴾\n")
            builder.setSpan(RelativeSizeSpan(1.28f), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(AlignmentSpan.Standard(android.text.Layout.Alignment.ALIGN_OPPOSITE), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (ayahsTr != null && i < ayahsTr.length()) {
                val translationText = ayahsTr.getJSONObject(i).optString("text")
                val trStart = builder.length
                builder.append(translationText).append("\n\n")
                builder.setSpan(RelativeSizeSpan(0.92f), trStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                builder.append("\n")
            }
        }
        currentPlainText = builder.toString()
        verses.text = builder
        val officialName = ar.optString("englishName", surahNames[currentSurah - 1])
        val count = ar.optInt("numberOfAyahs", ayahsAr.length())
        surahTitle.text = "${currentSurah}. ${surahNames[currentSurah - 1]}  •  $officialName"
        status.text = "$count ayet • ${if (cached) "Cihazdan çevrimdışı açıldı" else "İnternetten indirildi ve cihazda saklandı"}"
    }

    private fun downloadAll() {
        AlertDialog.Builder(this)
            .setTitle("Kur’an’ı çevrimdışı indir")
            .setMessage("114 surenin Arapça metni ve Diyanet meali cihazına kaydedilecek. Ses dosyaları bu indirmeye dahil değildir ve dinlemek için internet gerekir.")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("İndir") { _, _ ->
                status.text = "İndirme hazırlanıyor…"
                executor.execute {
                    var success = 0
                    var failed = 0
                    for (number in 1..114) {
                        val file = cacheFile(number)
                        try {
                            if (file.isFile && file.length() > 50) {
                                success++
                            } else {
                                fetchAndCache(number)
                                success++
                            }
                        } catch (_: Exception) {
                            failed++
                        }
                        val done = number
                        runOnUiThread { status.text = "Çevrimdışı indirme: $done / 114 • Hata: $failed" }
                    }
                    runOnUiThread {
                        status.text = if (failed == 0) {
                            "Tamamlandı: 114 surenin Arapça metni ve meali çevrimdışı hazır."
                        } else {
                            "İndirme tamamlandı. Başarılı: $success • Başarısız: $failed. Eksik sureleri sonra tekrar indir."
                        }
                    }
                }
            }.show()
    }

    private fun playSurah() {
        val audioUrl = "https://cdn.islamic.network/quran/audio-surah/128/ar.alafasy/$currentSurah.mp3"
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(audioUrl)))
        }.onFailure {
            status.text = "Ses kaydı açılamadı. İnternet bağlantısını kontrol et."
        }
    }

    private fun shareSurah() {
        if (currentPlainText.isBlank()) return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${surahNames[currentSurah - 1]}\n\n$currentPlainText\nKaynak: AlQuran Cloud / Tanzil / Diyanet")
        }
        startActivity(Intent.createChooser(send, "Sureyi paylaş"))
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
