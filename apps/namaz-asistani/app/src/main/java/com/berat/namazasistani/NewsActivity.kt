package com.berat.namazasistani

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Html
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

private data class NewsItem(
    val title: String,
    val description: String,
    val link: String,
    val published: String
)

class NewsActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var list: LinearLayout
    private val feedUrl = "https://www.diyanethaber.com.tr/rss"
    private val cacheFile by lazy { File(filesDir, "news/diyanet_latest.xml") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            setBackgroundColor(0xFFF5F1E8.toInt())
        }
        column.addView(TextView(this).apply {
            text = "İslami Gündem"
            textSize = 25f
            setTextColor(0xFF18313B.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        status = TextView(this).apply {
            text = "Diyanet Haber akışı yükleniyor…"
            textSize = 13f
            setTextColor(0xFF687A7D.toInt())
            setPadding(0, dp(6), 0, dp(10))
        }
        column.addView(status)
        column.addView(Button(this).apply {
            text = "Haberleri yenile"
            isAllCaps = false
            setOnClickListener { loadFeed(forceNetwork = true) }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(list)
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(column) }
        setContentView(scroll)
        loadFeed(forceNetwork = false)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun loadFeed(forceNetwork: Boolean) {
        status.text = "Haber akışı kontrol ediliyor…"
        executor.execute {
            var usedCache = false
            val xml = try {
                if (!forceNetwork && cacheFile.isFile && cacheFile.length() > 100) {
                    usedCache = true
                    cacheFile.readText(Charsets.UTF_8)
                } else {
                    fetchFeed().also { raw ->
                        cacheFile.parentFile?.mkdirs()
                        cacheFile.writeText(raw, Charsets.UTF_8)
                    }
                }
            } catch (error: Exception) {
                val cached = runCatching { if (cacheFile.isFile) cacheFile.readText(Charsets.UTF_8) else null }.getOrNull()
                if (cached == null) {
                    runOnUiThread { status.text = "Haberler alınamadı. İnternet bağlantını kontrol et." }
                    return@execute
                }
                usedCache = true
                cached
            }
            val items = runCatching { parseFeed(xml) }.getOrElse { emptyList() }
            runOnUiThread {
                list.removeAllViews()
                status.text = if (usedCache) {
                    "Son kaydedilen haberler • Çevrimdışı görünüm • Kaynak: Diyanet Haber"
                } else {
                    "${items.size} haber • Kaynak: Diyanet Haber RSS"
                }
                if (items.isEmpty()) {
                    list.addView(TextView(this).apply {
                        text = "Bu akışta şu anda gösterilecek haber bulunamadı."
                        setTextColor(0xFF687A7D.toInt())
                    })
                } else {
                    items.take(40).forEach { addNewsCard(it) }
                }
            }
        }
    }

    private fun fetchFeed(): String {
        val connection = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("User-Agent", "NamazAsistaniAndroid/1.0 (RSS reader)")
            setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
        }
        try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseFeed(xml: String): List<NewsItem> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        val items = mutableListOf<NewsItem>()
        var inside = false
        var tag = ""
        var title = ""
        var description = ""
        var link = ""
        var published = ""
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    tag = parser.name.lowercase()
                    if (tag == "item") {
                        inside = true
                        title = ""
                        description = ""
                        link = ""
                        published = ""
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (inside) {
                    when (tag) {
                        "title" -> title += parser.text.orEmpty()
                        "description" -> description += parser.text.orEmpty()
                        "link" -> link += parser.text.orEmpty()
                        "pubdate" -> published += parser.text.orEmpty()
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name.equals("item", ignoreCase = true)) {
                    val cleanDescription = Html.fromHtml(description, Html.FROM_HTML_MODE_LEGACY).toString().trim()
                    if (title.isNotBlank() && link.startsWith("https://")) {
                        items.add(NewsItem(title.trim(), cleanDescription, link.trim(), published.trim()))
                    }
                    inside = false
                    tag = ""
                } else {
                    tag = ""
                }
            }
            event = parser.nextToken()
        }
        return items
    }

    private fun addNewsCard(item: NewsItem) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFFFFFCF5.toInt())
                cornerRadius = dp(14).toFloat()
            }
        }
        card.addView(TextView(this).apply {
            text = item.title
            textSize = 17f
            setTextColor(0xFF18313B.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        if (item.published.isNotBlank()) card.addView(TextView(this).apply {
            text = item.published
            textSize = 11f
            setTextColor(0xFF687A7D.toInt())
        })
        if (item.description.isNotBlank()) card.addView(TextView(this).apply {
            text = item.description.take(420)
            textSize = 14f
            setTextColor(0xFF18313B.toInt())
            setPadding(0, dp(6), 0, dp(6))
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "Haberi aç"
            isAllCaps = false
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link))) }
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        actions.addView(Button(this).apply {
            text = "Paylaş"
            isAllCaps = false
            setOnClickListener {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.link}\nKaynak: Diyanet Haber")
                }
                startActivity(Intent.createChooser(send, "Haberi paylaş"))
            }
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        card.addView(actions)
        list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
