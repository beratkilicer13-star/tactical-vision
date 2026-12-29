package com.berat.namazasistani

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object DiyanetPrayerRepository {
    data class District(val name: String, val url: String)
    private data class Day(val date: String, val times: List<String>)

    private const val PREFS = "settings"
    private const val KEY_URL = "diyanet_page_url"
    private const val KEY_NAME = "diyanet_district_name"
    private const val KEY_CACHE = "diyanet_year_cache"
    private const val HOME_URL = "https://namazvakitleri.diyanet.gov.tr/tr-TR"
    private const val DEFAULT_URL = "https://namazvakitleri.diyanet.gov.tr/tr-TR/9930/van-icin-namaz-vakti"
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val tr = Locale("tr", "TR")

    fun selectedName(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NAME, "Van (Merkez)") ?: "Van (Merkez)"

    private fun selectedUrl(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URL, DEFAULT_URL) ?: DEFAULT_URL

    fun chooseCities(callback: (List<District>?, String?) -> Unit) {
        io.execute {
            try {
                val doc = Jsoup.connect(HOME_URL).userAgent("Mozilla/5.0 NamazAsistani/1.0")
                    .timeout(25000).get()
                val cityOptions = doc.select("select").map { select ->
                    select.select("option").mapNotNull { option ->
                        val id = option.attr("value").trim()
                        val name = option.text().trim()
                        if (id.matches(Regex("\\d{2,6}")) && name.isNotBlank() &&
                            !name.contains("seç", true) && !name.contains("ülke", true)
                        ) id to name else null
                    }.distinctBy { it.first }
                }.maxByOrNull { it.size }.orEmpty()
                val found = linkedMapOf<String, District>()
                cityOptions.forEach { (id, name) ->
                    val url = "https://namazvakitleri.diyanet.gov.tr/tr-TR/$id"
                    found[id] = District(name, url)
                }
                if (found.isEmpty()) error("Diyanet il listesi okunamadı")
                main.post { callback(found.values.sortedBy { it.name.lowercase(tr) }, null) }
            } catch (e: Exception) {
                main.post { callback(null, e.localizedMessage ?: "Diyanet il listesi alınamadı") }
            }
        }
    }

    fun chooseDistricts(city: District, callback: (List<District>?, String?) -> Unit) {
        io.execute {
            try {
                val doc = Jsoup.connect(city.url).userAgent("Mozilla/5.0 NamazAsistani/1.0")
                    .timeout(25000).get()
                val found = linkedMapOf<String, District>()
                val cityId = Regex("/tr-TR/(\\d+)").find(city.url)?.groupValues?.get(1)
                if (cityId != null) found[cityId] = city
                doc.select("a[href]").forEach { a ->
                    val href = a.absUrl("href")
                    val match = Regex("/tr-TR/(\\d+)(?:/|$)").find(href) ?: return@forEach
                    val label = a.text().trim()
                    if (label.contains("Namaz Vakitleri", true)) {
                        val name = label.replace(Regex("\\s*Namaz Vakitleri.*", RegexOption.IGNORE_CASE), "").trim()
                        if (name.isNotBlank()) found[match.groupValues[1]] = District(name, href)
                    }
                }
                if (found.isEmpty()) error("Bu il için ilçe listesi bulunamadı")
                main.post { callback(found.values.sortedBy { it.name.lowercase(tr) }, null) }
            } catch (e: Exception) {
                main.post { callback(null, e.localizedMessage ?: "Diyanet ilçe listesi alınamadı") }
            }
        }
    }

    fun select(context: Context, district: District, callback: (Boolean, String?) -> Unit) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_URL, district.url)
            .putString(KEY_NAME, district.name)
            .apply()
        refresh(context, callback)
    }

    fun refresh(context: Context, callback: (Boolean, String?) -> Unit = { _, _ -> }) {
        val url = selectedUrl(context)
        io.execute {
            try {
                val doc = Jsoup.connect(url).userAgent("Mozilla/5.0 NamazAsistani/1.0")
                    .timeout(25000).get()
                val days = parseDays(doc)
                if (days.isEmpty()) error("Diyanet sayfasındaki vakit tablosu okunamadı")
                val json = JSONArray()
                days.sortedBy { it.date }.forEach { day ->
                    json.put(JSONObject().put("date", day.date).put("times", JSONArray(day.times)))
                }
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_CACHE, json.toString())
                    .putLong("diyanet_cache_time", System.currentTimeMillis())
                    .apply()
                main.post { callback(true, null) }
            } catch (e: Exception) {
                main.post { callback(false, e.localizedMessage ?: "Diyanet vakitleri alınamadı") }
            }
        }
    }

    private fun parseDays(doc: org.jsoup.nodes.Document): List<Day> {
        val out = linkedMapOf<String, Day>()
        val dateFormat = SimpleDateFormat("d MMMM yyyy", tr).apply { isLenient = false }
        val datePattern = Regex("(\\d{1,2}\\s+\\p{L}+\\s+\\d{4})", RegexOption.IGNORE_CASE)
        val timePattern = Regex("\\b\\d{1,2}:\\d{2}\\b")
        doc.select("table tr").forEach { row ->
            val cells = row.select("th,td").map { it.text().trim() }
            if (cells.size < 8) return@forEach
            val dateMatch = datePattern.find(cells.take(2).joinToString(" ")) ?: return@forEach
            val parsed = runCatching { dateFormat.parse(dateMatch.value) }.getOrNull() ?: return@forEach
            val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parsed)
            val allTimes = cells.drop(1).flatMap { cell -> timePattern.findAll(cell).map { it.value }.toList() }
            if (allTimes.size < 6) return@forEach
            out[dateKey] = Day(dateKey, allTimes.take(6))
        }
        return out.values.toList()
    }

    fun day(context: Context, calendar: Calendar): List<Pair<String, Date>>? {
        val jsonText = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CACHE, null) ?: return null
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
        val array = runCatching { JSONArray(jsonText) }.getOrNull() ?: return null
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("date") != dateKey) continue
            val times = item.optJSONArray("times") ?: return null
            val keys = listOf("fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha")
            val result = mutableListOf<Pair<String, Date>>()
            for (j in keys.indices) {
                val parts = times.optString(j).split(":")
                if (parts.size != 2) return null
                val date = (calendar.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, parts[0].toInt())
                    set(Calendar.MINUTE, parts[1].toInt())
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.time
                if (j != 1) result += keys[j] to date
            }
            return result
        }
        return null
    }

    fun cachedDays(context: Context, start: Calendar, count: Int): List<Pair<Calendar, List<Pair<String, Date>>>> =
        (0 until count).mapNotNull { offset ->
            val day = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            day(context, day)?.let { day to it }
        }
}
