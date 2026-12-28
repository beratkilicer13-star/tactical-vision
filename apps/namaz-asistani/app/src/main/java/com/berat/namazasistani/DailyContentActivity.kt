package com.berat.namazasistani

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

private data class DailyHadith(val text: String, val source: String, val url: String)
private data class DailyVerse(val arabic: String, val translation: String, val reference: String)

class DailyContentActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var verseText: TextView
    private lateinit var verseArabic: TextView
    private lateinit var verseReference: TextView
    private lateinit var hadithText: TextView
    private lateinit var hadithSource: TextView
    private lateinit var quoteText: TextView
    private lateinit var refreshButton: Button
    private var currentVerse: DailyVerse? = null
    private var currentHadith: DailyHadith? = null
    private var currentQuote = ""
    private val prefs by lazy { getSharedPreferences("daily_content", MODE_PRIVATE) }
    private val cacheFile by lazy { File(filesDir, "daily_content/verse.json") }

    private val hadiths = listOf(
        DailyHadith("Ameller niyetlere göredir; herkese niyet ettiğinin karşılığı vardır.", "Sahih al-Bukhari 1", "https://sunnah.com/bukhari:1"),
        DailyHadith("Müslüman, insanların elinden ve dilinden güvende olduğu kimsedir.", "Sahih al-Bukhari 10", "https://sunnah.com/bukhari:10"),
        DailyHadith("Kolaylaştırın, zorlaştırmayın; müjdeleyin, nefret ettirmeyin.", "Sahih al-Bukhari 6125", "https://sunnah.com/bukhari:6125"),
        DailyHadith("Kişi kendisi için sevdiğini kardeşi için de sevmedikçe gerçek anlamda iman etmiş olmaz.", "Sahih al-Bukhari 13", "https://sunnah.com/bukhari:13"),
        DailyHadith("Güzel söz sadakadır.", "Sahih al-Bukhari 2989", "https://sunnah.com/bukhari:2989"),
        DailyHadith("Temizlik imanın yarısıdır.", "Sahih Muslim 223", "https://sunnah.com/muslim:223"),
        DailyHadith("Kim Allah'a ve ahiret gününe inanıyorsa ya hayır söylesin ya da sussun.", "Sahih al-Bukhari 6018", "https://sunnah.com/bukhari:6018"),
        DailyHadith("Allah katında amellerin en sevimlisi, az da olsa devamlı olanıdır.", "Sahih al-Bukhari 6464", "https://sunnah.com/bukhari:6464"),
        DailyHadith("Gerçek güçlü, öfke anında kendisine hâkim olabilendir.", "Sahih al-Bukhari 6114", "https://sunnah.com/bukhari:6114"),
        DailyHadith("Allah sizin görünüşlerinize ve mallarınıza değil, kalplerinize ve amellerinize bakar.", "Sahih Muslim 2564", "https://sunnah.com/muslim:2564"),
        DailyHadith("Kim bir müminin dünya sıkıntılarından birini giderirse Allah da onun kıyamet sıkıntılarından birini giderir.", "Sahih Muslim 2699", "https://sunnah.com/muslim:2699"),
        DailyHadith("Merhamet etmeyene merhamet olunmaz.", "Sahih al-Bukhari 5997", "https://sunnah.com/bukhari:5997")
    )

    // Bu bölümdeki cümleler uygulama için özgün hatırlatmalardır; ayet veya hadis değildir.
    private val quotes = listOf(
        "Bugün bir iyiliği karşılık beklemeden yap.",
        "Kalbini güzelleştiren şey, davranışlarına da yansısın.",
        "Şükür, sahip olduklarının kıymetini fark etmektir.",
        "Sabır, iyilikte sebat edebilmektir.",
        "Bir gönül kazanmak, bazen büyük bir iş başarmaktan daha değerlidir.",
        "Vaktini hayırla değerlendir; geçen zaman geri gelmez.",
        "Bilmediğin konuda hüküm vermeden önce araştır.",
        "Affetmek, kalpteki yükü hafifletmenin yollarından biridir.",
        "Güzel ahlak, insanın en değerli süsüdür.",
        "Bugün sözlerinle değil, davranışlarınla da iyilik yap.",
        "Dua ederken şükretmeyi de unutma.",
        "Küçük bir iyilik, bir başkasının gününü değiştirebilir.",
        "Öfkelendiğinde susmak, bazen en doğru cevaptır.",
        "İnsanlara gösterdiğin merhameti kendine de göster.",
        "Her yeni gün, daha iyisini denemek için bir fırsattır.",
        "Kalp kırmamak, güzel söz söylemek kadar önemlidir.",
        "İyilikte yarış; gösterişte değil, samimiyette derinleş.",
        "Öğrendiğin güzel bir bilgiyi faydalı olacak şekilde paylaş.",
        "Huzuru yalnızca aramakla kalma, davranışlarınla da çoğalt.",
        "Güzel bir niyet, güzel bir başlangıcın kapısını açar."
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF101613.toInt()
        window.navigationBarColor = 0xFF101613.toInt()
        window.decorView.systemUiVisibility = 0
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(26))
            setBackgroundColor(BG)
        }
        column.addView(TextView(this).apply {
            text = "Günün ayeti, hadisi ve güzel sözü"
            textSize = 23f
            setTextColor(INK)
            setTypeface(typeface, Typeface.BOLD)
        })
        status = label("Güncel içerikler kontrol ediliyor…", 12f, MUTED)
        column.addView(status)
        refreshButton = Button(this).apply {
            text = "İçerikleri yenile"
            isAllCaps = false
            setTextColor(0xFF101613.toInt())
            backgroundTintList = android.content.res.ColorStateList.valueOf(0xFF83A98F.toInt())
            setOnClickListener { loadContent(force = true) }
        }
        column.addView(refreshButton, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })

        column.addView(sectionTitle("GÜNÜN AYETİ"))
        verseArabic = label("", 23f, INK, true).apply {
            gravity = Gravity.CENTER
            textDirection = android.view.View.TEXT_DIRECTION_RTL
            setPadding(dp(4), dp(12), dp(4), dp(12))
        }
        column.addView(verseArabic)
        verseText = label("Ayet yükleniyor…", 16f, INK)
        column.addView(verseText)
        verseReference = label("", 12f, MUTED, true)
        column.addView(verseReference)
        column.addView(action("Ayetin kaynağını aç") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://alquran.cloud/")))
        })

        column.addView(sectionTitle("GÜNÜN HADİSİ"))
        hadithText = label("", 17f, INK, true)
        column.addView(hadithText)
        hadithSource = label("", 12f, MUTED)
        column.addView(hadithSource)
        column.addView(action("Hadisin kaynağını görüntüle") {
            currentHadith?.let { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.url))) }
        })

        column.addView(sectionTitle("GÜNÜN GÜZEL SÖZÜ"))
        quoteText = label("", 18f, INK, true)
        column.addView(quoteText)
        column.addView(label("Bu sözler uygulama için hazırlanmıştır; hadis veya ayet olarak aktarılmaz.", 11f, MUTED))
        column.addView(action("İçeriği paylaş") { shareCurrent() })
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(column) })
        loadContent(force = false)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(4), dp(6), dp(4), dp(6))
    }
    private fun sectionTitle(text: String) = label(text, 12f, GOLD, true).apply {
        setPadding(dp(4), dp(22), dp(4), dp(6))
    }
    private fun action(text: String, click: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(0xFF101613.toInt())
        backgroundTintList = android.content.res.ColorStateList.valueOf(0xFF83A98F.toInt())
        setOnClickListener { click() }
    }

    private fun loadContent(force: Boolean) {
        refreshButton.isEnabled = false
        status.text = "İçerikler güncelleniyor…"
        executor.execute {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            var verse: DailyVerse? = null
            var online = false
            try {
                val cachedDate = prefs.getString("verse_date", "")
                if (!force && cachedDate == today && cacheFile.isFile) {
                    verse = parseVerse(cacheFile.readText(Charsets.UTF_8))
                } else {
                    verse = fetchRandomVerse()
                    saveVerse(verse)
                    prefs.edit().putString("verse_date", today).apply()
                    online = true
                }
            } catch (_: Exception) {
                verse = runCatching { if (cacheFile.isFile) parseVerse(cacheFile.readText(Charsets.UTF_8)) else null }.getOrNull()
            }
            val hadith = hadiths.random()
            val quote = quotes.random()
            val resultVerse = verse
            runOnUiThread {
                currentVerse = resultVerse
                currentHadith = hadith
                currentQuote = quote
                if (resultVerse != null) {
                    verseArabic.text = resultVerse.arabic
                    verseText.text = resultVerse.translation
                    verseReference.text = resultVerse.reference
                } else {
                    verseArabic.text = "Ayet bağlantısı kurulamadı."
                    verseText.text = "İnternet bağlantısı sağlandığında tekrar yenileyebilirsin."
                    verseReference.text = ""
                }
                hadithText.text = "“" + hadith.text + "”"
                hadithSource.text = "Kaynak: " + hadith.source
                quoteText.text = "“" + quote + "”"
                val time = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
                status.text = if (online) "Ayet internetten yenilendi • $time" else "Kayıtlı ayet / seçilmiş hadis ve söz • $time"
                refreshButton.isEnabled = true
            }
        }
    }

    private fun fetchRandomVerse(): DailyVerse {
        val endpoint = "https://api.alquran.cloud/v1/ayah/random/editions/quran-uthmani,tr.diyanet"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "NamazAsistaniAndroid/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP " + connection.responseCode)
            return parseVerse(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun parseVerse(raw: String): DailyVerse {
        val root = JSONObject(raw)
        if (root.optInt("code") != 200) throw IllegalStateException("Ayet servisi yanıt vermedi")
        val data = root.getJSONArray("data")
        val arabic = data.getJSONObject(0)
        val translation = data.getJSONObject(1)
        val surah = translation.getJSONObject("surah")
        val reference = surah.optString("englishName") + " • " + surah.optInt("number") + ": " + translation.optInt("numberInSurah")
        return DailyVerse(arabic.optString("text"), translation.optString("text"), reference)
    }

    private fun saveVerse(verse: DailyVerse) {
        val parts = verse.reference.substringAfter(" • ").split(":")
        val json = JSONObject()
            .put("code", 200)
            .put("data", JSONArray()
                .put(JSONObject().put("text", verse.arabic))
                .put(JSONObject().put("text", verse.translation)
                    .put("surah", JSONObject().put("englishName", verse.reference.substringBefore(" • ")).put("number", parts.getOrNull(0)?.toIntOrNull() ?: 0))
                    .put("numberInSurah", parts.getOrNull(1)?.toIntOrNull() ?: 0)))
        cacheFile.parentFile?.mkdirs()
        val temp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
        temp.writeText(json.toString(), Charsets.UTF_8)
        if (!temp.renameTo(cacheFile)) {
            cacheFile.writeText(json.toString(), Charsets.UTF_8)
            temp.delete()
        }
    }

    private fun shareCurrent() {
        val verse = currentVerse
        val hadith = currentHadith
        val content = buildString {
            if (verse != null) append("Günün ayeti\n" + verse.arabic + "\n" + verse.translation + "\n" + verse.reference + "\n\n")
            if (hadith != null) append("Günün hadisi\n" + hadith.text + "\nKaynak: " + hadith.source + "\n\n")
            append("Günün güzel sözü\n" + currentQuote + "\nNot: Uygulama için hazırlanmış özgün sözdür.")
        }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, content)
        }, "Günün içeriğini paylaş"))
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val BG = 0xFF101613.toInt()
        private const val INK = 0xFFE7EDE8.toInt()
        private const val MUTED = 0xFF9AA89F.toInt()
        private const val GOLD = 0xFF83A98F.toInt()
    }
}
