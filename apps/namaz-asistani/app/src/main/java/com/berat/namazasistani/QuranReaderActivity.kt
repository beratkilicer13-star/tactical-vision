package com.berat.namazasistani

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.MediaPlayer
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
import android.widget.EditText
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
    private lateinit var audioButton: Button
    private lateinit var favoriteButton: Button
    private lateinit var reciterButton: Button
    private var player: MediaPlayer? = null
    private var audioLoading = false
    private var backgroundPlaybackRequested = false
    private var backgroundPlaybackPaused = false
    private lateinit var readerScroll: ScrollView
    private var pendingVerse = 0
    private var audioUrls: List<String> = emptyList()
    private var audioIndex = 0
    private var playbackGeneration = 0
    private val reciters = listOf(
        "ar.alafasy" to "Mişari Raşid el-Afasi",
        "ar.husary" to "Mahmud Halil el-Husari",
        "ar.minshawi" to "Muhammed Sıddık el-Minşavi",
        "ar.sudais" to "Abdurrahman es-Sudeys",
        "ar.shuraim" to "Suud eş-Şureym",
        "ar.abdulbasit" to "Abdülbasit Abdüssamed",
        "ar.ajamy" to "Ahmed el-Acemi",
        "ar.muhammadayoub" to "Muhammed Eyyub"
    )
    private val selectedReciter: String
        get() = readerPrefs.getString("reciter", "ar.alafasy") ?: "ar.alafasy"
    private fun reciterName(id: String) = reciters.firstOrNull { it.first == id }?.second ?: "Mişari Raşid el-Afasi"
    private var currentSurah = 1
    private val readerPrefs by lazy { getSharedPreferences("quran_reader", MODE_PRIVATE) }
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
            setBackgroundColor(0xFF101613.toInt())
        }
        column.addView(TextView(this).apply {
            text = "Kur’an-ı Kerim"
            textSize = 25f
            setTextColor(0xFFE7EDE8.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })
        status = TextView(this).apply {
            text = "Arapça metin ve Diyanet meali yükleniyor…"
            textSize = 13f
            setTextColor(0xFF9AA89F.toInt())
            setPadding(0, dp(6), 0, dp(8))
        }
        column.addView(status)
        val navigation = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        navigation.addView(Button(this).apply {
            text = "Önceki"
            isAllCaps = false
            setOnClickListener { loadSurah((currentSurah - 1).coerceAtLeast(1)) }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        chooseButton = Button(this).apply {
            text = "Sure seç"
            isAllCaps = false
            setOnClickListener { chooseSurah() }
        }
        navigation.addView(chooseButton, LinearLayout.LayoutParams(0, dp(46), 1f))
        navigation.addView(Button(this).apply {
            text = "Sonraki"
            isAllCaps = false
            setOnClickListener { loadSurah((currentSurah + 1).coerceAtMost(114)) }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        column.addView(navigation)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        audioButton = Button(this).apply {
            text = "Dinle"
            isAllCaps = false
            setOnClickListener { playSurah() }
        }
        actions.addView(audioButton, LinearLayout.LayoutParams(0, dp(46), 1f))
        actions.addView(Button(this).apply {
            text = "Paylaş"
            isAllCaps = false
            setOnClickListener { shareSurah() }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        favoriteButton = Button(this).apply {
            isAllCaps = false
            setOnClickListener { toggleFavorite() }
        }
        actions.addView(favoriteButton, LinearLayout.LayoutParams(0, dp(46), 1f))
        column.addView(actions)
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val searchInput = EditText(this).apply { hint = "Sure ara: Kehf, Yasin veya 18"; setSingleLine(true); textSize = 14f }
        searchRow.addView(searchInput, LinearLayout.LayoutParams(0, dp(52), 1f))
        searchRow.addView(Button(this).apply { text = "Ara"; isAllCaps = false; setOnClickListener { searchQuran(searchInput.text.toString()) } }, LinearLayout.LayoutParams(dp(76), dp(52)))
        column.addView(searchRow)
        reciterButton = Button(this).apply {
            isAllCaps = false
            setOnClickListener { chooseReciter() }
        }
        column.addView(reciterButton, LinearLayout.LayoutParams(-1, dp(46)))
        updateReciterLabel()
        column.addView(Button(this).apply {
            text = "Tüm Kur’an’ı baştan sona dinle"
            isAllCaps = false
            setOnClickListener {
                val intent = Intent(this@QuranReaderActivity, QuranAudioService::class.java)
                    .setAction(QuranAudioService.ACTION_PLAY_ALL)
                    .putExtra(QuranAudioService.EXTRA_RECITER_ID, selectedReciter)
                    .putExtra(QuranAudioService.EXTRA_RECITER, reciterName(selectedReciter))
                try {
                    startForegroundService(intent)
                    backgroundPlaybackRequested = true
                    backgroundPlaybackPaused = false
                    audioButton.text = "Duraklat"
                    status.text = "Kur’an Fâtiha’dan Nâs’a kadar sırayla çalacak. Ekranı kapatabilirsin."
                } catch (error: Exception) {
                    status.text = "Tam Kur’an dinletisi başlatılamadı: ${error.message}"
                }
            }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(6) })
        column.addView(Button(this).apply {
            text = "Favori surelerim"
            isAllCaps = false
            setOnClickListener { showFavorites() }
        }, LinearLayout.LayoutParams(-1, dp(44)))
        column.addView(Button(this).apply {
            text = "Tüm Kur’an metnini ve meali indir (çevrimdışı)"
            isAllCaps = false
            setOnClickListener { downloadAll() }
        }, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(8) })
        surahTitle = TextView(this).apply {
            textSize = 20f
            setTextColor(0xFFE7EDE8.toInt())
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(14))
        }
        column.addView(surahTitle)
        verses = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFFE7EDE8.toInt())
            setLineSpacing(dp(5).toFloat(), 1f)
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            setTextIsSelectable(true)
            setPadding(dp(8), dp(8), dp(8), dp(20))
        }
        column.addView(verses)
        column.addView(TextView(this).apply {
            text = "Metin/meâl kaynağı: AlQuran Cloud API. Arapça metin için Tanzil Project kaynak gösterimi ve lisansı. Meâl: Diyanet İşleri Başkanlığı (tr.diyanet)."
            textSize = 11f
            setTextColor(0xFF9AA89F.toInt())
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
        currentSurah = readerPrefs.getInt("last_surah", 1).coerceIn(1, 114)
        loadSurah(currentSurah)
        if (intent.getBooleanExtra("auto_play_recitation", false)) {
            playSurah()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun searchQuran(query: String) {
        val value = query.trim()
        if (value.isEmpty()) return
        val number = value.toIntOrNull()
        if (number != null && number in 1..114) { loadSurah(number); return }
        val matches = surahNames.mapIndexedNotNull { index, name -> if (name.contains(value, true)) index + 1 else null }
        if (matches.isEmpty()) { android.widget.Toast.makeText(this, "Sure bulunamadı.", android.widget.Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle("Bulunan sureler").setItems(matches.map { "${it}. ${surahNames[it - 1]}" }.toTypedArray()) { _, which -> loadSurah(matches[which]) }.setNegativeButton("Kapat", null).show()
    }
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
        readerPrefs.edit().putInt("last_surah", currentSurah).apply()
        stopAudio()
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
        updateFavoriteLabel()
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

    private fun updateReciterLabel() {
        if (::reciterButton.isInitialized) reciterButton.text = "Kâri: ${reciterName(selectedReciter)}  •  Değiştir"
    }

    private fun chooseReciter() {
        val labels = reciters.map { it.second }.toTypedArray()
        val selected = reciters.indexOfFirst { it.first == selectedReciter }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Kur’an okuyucusu seç")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                readerPrefs.edit().putString("reciter", reciters[which].first).apply()
                updateReciterLabel()
                stopAudio()
                status.text = "${reciterName(selectedReciter)} seçildi. Dinle düğmesine basabilirsin."
                dialog.dismiss()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun playSurah() {
        if (audioLoading) return
        if (backgroundPlaybackRequested) {
            backgroundPlaybackPaused = !backgroundPlaybackPaused
            startService(Intent(this, QuranAudioService::class.java).setAction(QuranAudioService.ACTION_TOGGLE))
            audioButton.text = if (backgroundPlaybackPaused) "Devam et" else "Duraklat"
            status.text = if (backgroundPlaybackPaused) "Tilavet duraklatıldı." else "Tilavet sürüyor."
            return
        }
        val existing = player
        if (existing != null) {
            runCatching {
                if (existing.isPlaying) {
                    existing.pause()
                    audioButton.text = "Devam et"
                    status.text = "Tilavet duraklatıldı."
                } else {
                    existing.start()
                    audioButton.text = "Duraklat"
                    status.text = "Tilavet sürüyor."
                }
            }.onFailure {
                releaseAudio()
                status.text = "Oynatıcı yeniden başlatılamadı. Tekrar Dinle'ye bas."
            }
            return
        }
        val edition = selectedReciter
        val surah = currentSurah
        val generation = ++playbackGeneration
        audioLoading = true
        audioButton.isEnabled = false
        audioButton.text = "Bağlanıyor…"
        status.text = "${reciterName(edition)} • ${surahNames[surah - 1]} tilaveti hazırlanıyor…"
        executor.execute {
            try {
                val endpoint = "https://api.alquran.cloud/v1/surah/$surah/$edition"
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 25000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "NamazAsistaniAndroid/1.0")
                }
                val root = try {
                    if (connection.responseCode !in 200..299) {
                        throw IllegalStateException("Ses API HTTP ${connection.responseCode}")
                    }
                    JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                } finally {
                    connection.disconnect()
                }
                if (root.optInt("code") != 200) throw IllegalStateException("Okuyucu kaydı bulunamadı")
                val ayahs = root.getJSONObject("data").getJSONArray("ayahs")
                val urls = (0 until ayahs.length()).mapNotNull { index ->
                    ayahs.getJSONObject(index).optString("audio").takeIf { it.startsWith("https://") }
                }
                if (urls.isEmpty()) throw IllegalStateException("Bu okuyucu için ses kaydı bulunamadı")
                runOnUiThread {
                    if (isFinishing || isDestroyed || generation != playbackGeneration || surah != currentSurah) return@runOnUiThread
                    audioUrls = urls
                    audioIndex = 0
                    audioLoading = false
                    startAudioTrack(generation, edition, surah)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (generation != playbackGeneration) return@runOnUiThread
                    audioLoading = false
                    audioButton.isEnabled = true
                    audioButton.text = "Tekrar dene"
                    status.text = "Tilavet yüklenemedi: ${error.message ?: "bağlantı hatası"}. İnterneti kontrol et veya başka kâri seç."
                }
            }
        }
    }

    private fun startAudioTrack(generation: Int, edition: String, surah: Int) {
        if (generation != playbackGeneration || audioUrls.isEmpty()) return
        try {
            val intent = Intent(this, QuranAudioService::class.java)
                .setAction(QuranAudioService.ACTION_PLAY)
                .putStringArrayListExtra(QuranAudioService.EXTRA_URLS, ArrayList(audioUrls))
                .putExtra(QuranAudioService.EXTRA_RECITER, reciterName(edition))
                .putExtra(QuranAudioService.EXTRA_SURAH, surahNames[surah - 1])
            startForegroundService(intent)
            backgroundPlaybackRequested = true
            audioButton.isEnabled = true
            audioButton.text = "Duraklat"
            backgroundPlaybackPaused = false
            status.text = "Arka planda çalıyor: ${reciterName(edition)} • ${surahNames[surah - 1]}. Bildirimden duraklatabilirsin."
        } catch (error: Exception) {
            backgroundPlaybackRequested = false
            audioButton.isEnabled = true
            audioButton.text = "Tekrar dene"
            status.text = "Arka plan oynatımı başlatılamadı: ${error.message}"
        }
    }
    private fun stopAudio() {
        playbackGeneration++
        backgroundPlaybackRequested = false
        backgroundPlaybackPaused = false
        runCatching { startService(Intent(this, QuranAudioService::class.java).setAction(QuranAudioService.ACTION_STOP)) }
        audioLoading = false
        audioUrls = emptyList()
        audioIndex = 0
        releaseAudio()
        if (::audioButton.isInitialized) {
            audioButton.isEnabled = true
            audioButton.text = "Dinle"
        }
    }

    private fun releaseAudio() {
        val active = player
        player = null
        if (active != null) runCatching { active.release() }
        if (::audioButton.isInitialized) {
            audioButton.isEnabled = true
            audioButton.text = "Dinle"
        }
    }

    private fun favoriteSet(): MutableSet<String> =
        readerPrefs.getStringSet("favorite_surahs", emptySet()).orEmpty().toMutableSet()

    private fun toggleFavorite() {
        val favorites = favoriteSet()
        val key = currentSurah.toString()
        if (!favorites.add(key)) favorites.remove(key)
        readerPrefs.edit().putStringSet("favorite_surahs", favorites).apply()
        updateFavoriteLabel()
    }

    private fun updateFavoriteLabel() {
        if (!::favoriteButton.isInitialized) return
        favoriteButton.text = if (favoriteSet().contains(currentSurah.toString())) "Favoriden çıkar" else "Favorile"
    }

    private fun showFavorites() {
        val favorites = favoriteSet().mapNotNull { it.toIntOrNull() }.filter { it in 1..114 }.sorted()
        if (favorites.isEmpty()) {
            android.widget.Toast.makeText(this, "Henüz favori sure eklemedin.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val labels = favorites.map { "$it. ${surahNames[it - 1]}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Favori surelerim")
            .setItems(labels) { _, which -> loadSurah(favorites[which]) }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun shareSurah() {
        if (currentPlainText.isBlank()) return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${surahNames[currentSurah - 1]}\n\n$currentPlainText\nKaynak: AlQuran Cloud / Tanzil / Diyanet")
        }
        startActivity(Intent.createChooser(send, "Sureyi paylaş"))
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
