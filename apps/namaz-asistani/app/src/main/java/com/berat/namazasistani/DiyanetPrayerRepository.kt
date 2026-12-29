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

    // Diyanet'in Türkiye il kayıtları: /api/Place/States/2 listesiyle eşleşen ID'ler.
    // Türkiye dışındaki ülke/eyalet seçenekleri bu sabit listede hiçbir zaman gösterilmez.
    private val turkeyProvinces = listOf(
        "ADANA", "ADIYAMAN", "AFYONKARAHİSAR", "AĞRI", "AKSARAY", "AMASYA",
        "ANKARA", "ANTALYA", "ARDAHAN", "ARTVİN", "AYDIN", "BALIKESİR",
        "BARTIN", "BATMAN", "BAYBURT", "BİLECİK", "BİNGÖL", "BİTLİS",
        "BOLU", "BURDUR", "BURSA", "ÇANAKKALE", "ÇANKIRI", "ÇORUM",
        "DENİZLİ", "DİYARBAKIR", "DÜZCE", "EDİRNE", "ELAZIĞ", "ERZİNCAN",
        "ERZURUM", "ESKİŞEHİR", "GAZİANTEP", "GİRESUN", "GÜMÜŞHANE",
        "HAKKARİ", "HATAY", "IĞDIR", "ISPARTA", "İSTANBUL", "İZMİR",
        "KAHRAMANMARAŞ", "KARABÜK", "KARAMAN", "KARS", "KASTAMONU",
        "KAYSERİ", "KİLİS", "KIRIKKALE", "KIRKLARELİ", "KIRŞEHİR",
        "KOCAELİ", "KONYA", "KÜTAHYA", "MALATYA", "MANİSA", "MARDİN",
        "MERSİN", "MUĞLA", "MUŞ", "NEVŞEHİR", "NİĞDE", "ORDU",
        "OSMANİYE", "RİZE", "SAKARYA", "SAMSUN", "ŞANLIURFA", "SİİRT",
        "SİNOP", "ŞIRNAK", "SİVAS", "TEKİRDAĞ", "TOKAT", "TRABZON",
        "TUNCELİ", "UŞAK", "VAN", "YALOVA", "YOZGAT", "ZONGULDAK"
    )

    fun chooseCities(callback: (List<District>?, String?) -> Unit) {
        io.execute {
            try {
                check(turkeyProvinces.size == 81) { "Türkiye il listesi doğrulanamadı" }
                val cities = turkeyProvinces.mapIndexed { index, name ->
                    val id = 500 + index
                    District(name, id.toString())
                }
                main.post { callback(cities, null) }
            } catch (e: Exception) {
                main.post { callback(null, e.localizedMessage ?: "Türkiye il listesi alınamadı") }
            }
        }
    }

    private fun diyanetSlug(value: String): String {
        val normalized = value.lowercase(tr)
            .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u')
            .replace('ş', 's').replace('ö', 'o').replace('ç', 'c')
        return normalized.replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }

    fun chooseDistricts(city: District, callback: (List<District>?, String?) -> Unit) {
        io.execute {
            try {
                // Bu uç yalnızca Diyanet kayıtlarının ilçe adını ve ID'sini listeler.
                // Namaz vakitlerinin kendisi aşağıda doğrudan Diyanet resmî sitesinden alınır.
                val cityId = city.url.toIntOrNull() ?: error("Geçersiz Diyanet il kimliği")
                val jsonText = Jsoup.connect("https://namazvakti.mtopal.dev/ilceler/$cityId")
                    .ignoreContentType(true)
                    .userAgent("Mozilla/5.0 NamazAsistani/1.0")
                    .timeout(25000).execute().body()
                val array = JSONArray(jsonText)
                val found = linkedMapOf<String, District>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("IlceID").trim()
                    val name = item.optString("IlceAdi").trim()
                    if (id.isBlank() || name.isBlank()) continue
                    val url = "https://namazvakitleri.diyanet.gov.tr/tr-TR/$id/${diyanetSlug(name)}-icin-namaz-vakti"
                    found[id] = District(name, url)
                }
                if (found.isEmpty()) error("${city.name} için ilçe listesi alınamadı")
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
