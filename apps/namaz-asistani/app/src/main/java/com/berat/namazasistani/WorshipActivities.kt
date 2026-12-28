package com.berat.namazasistani

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast

private const val BG = 0xFFF5F1E8.toInt()
private const val CARD = 0xFFFFFCF5.toInt()
private const val INK = 0xFF18313B.toInt()
private const val GOLD = 0xFFE5B85C.toInt()
private const val MUTED = 0xFF687A7D.toInt()

private fun Activity.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
private fun Activity.label(text: String, size: Float, color: Int, bold: Boolean = false) =
    TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(4), dp(7), dp(4), dp(7))
    }
private fun Activity.actionButton(text: String, action: () -> Unit) =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 15f
        setTextColor(INK)
        setBackgroundTintList(android.content.res.ColorStateList.valueOf(GOLD))
        setOnClickListener { action() }
    }
private fun Activity.rootColumn(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(18), dp(18), dp(18), dp(24))
    setBackgroundColor(BG)
}
private fun Activity.page(title: String): Pair<ScrollView, LinearLayout> {
    val column = rootColumn()
    column.addView(label(title, 25f, INK, true))
    val scroll = ScrollView(this).apply { isFillViewport = true }
    scroll.addView(column)
    return scroll to column
}

class WorshipHubActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (scroll, column) = page(getString(R.string.worship_hub))
        column.addView(label(getString(R.string.worship_subtitle), 14f, MUTED))
        column.addView(actionButton("📖  Kur’an-ı Kerim ve meal") {
            startActivity(android.content.Intent(this, QuranReaderActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(18) })
        column.addView(actionButton("تَسْبِيح  Zikirmatik ve tesbihat") {
            startActivity(android.content.Intent(this, TasbihActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(10) })
        column.addView(actionButton("ﷲ  Allah’ın 99 güzel ismi") {
            startActivity(android.content.Intent(this, NamesActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(10) })
        column.addView(actionButton("Hadisler ve güzel sözler") {
            startActivity(android.content.Intent(this, HadithActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(10) })
        column.addView(actionButton("İslami gündem ve Diyanet haberleri") {
            startActivity(android.content.Intent(this, NewsActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(10) })
        column.addView(actionButton("Günün güzel sözü") {
            startActivity(android.content.Intent(this, DailyReminderActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(10) })
        column.addView(label(
            "Kur’an metni ve meal indirildikten sonra çevrimdışı okunabilir. Sesli tilavet internet bağlantısı gerektirir.",
            13f, MUTED
        ).apply { setPadding(dp(4), dp(22), dp(4), dp(8)) })
        setContentView(scroll)
    }
}

class TasbihActivity : Activity() {
    private val choices = listOf(
        "سُبْحَانَ اللّٰهِ  •  Sübhânallah",
        "الْحَمْدُ لِلّٰهِ  •  Elhamdülillah",
        "اللّٰهُ أَكْبَرُ  •  Allahuekber",
        "لَا إِلٰهَ إِلَّا اللّٰهُ  •  Lâ ilâhe illallah",
        "أَسْتَغْفِرُ اللّٰهَ  •  Estağfirullah",
        "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللّٰهِ  •  Lâ havle...",
        "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ  •  Allahümme salli alâ Muhammed",
        "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ  •  Sübhânallahi ve bihamdih",
        "سُبْحَانَ اللَّهِ الْعَظِيمِ  •  Sübhânallahil azîm",
        "رَبِّ اغْفِرْ لِي  •  Rabbiğfir lî",
        "حَسْبِيَ اللَّهُ وَنِعْمَ الْوَكِيلُ  •  Hasbiyallahu ve ni’mel vekîl"
    )
    private lateinit var countView: TextView
    private lateinit var goalView: TextView
    private lateinit var spinner: Spinner
    private var count = 0
    private var goal = 33
    private val prefs by lazy { getSharedPreferences("tasbih", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        count = prefs.getInt("count", 0).coerceAtLeast(0)
        goal = prefs.getInt("goal", 33).coerceIn(1, 1000)
        val (scroll, column) = page("Zikirmatik")
        column.addView(label("Zikri seç, dokunarak sayacı ilerlet. Sayaç cihazında saklanır.", 14f, MUTED))
        spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@TasbihActivity, android.R.layout.simple_spinner_dropdown_item, choices)
            setSelection(prefs.getInt("choice", 0).coerceIn(choices.indices))
        }
        column.addView(spinner, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(18) })
        goalView = label("", 14f, MUTED).apply { gravity = Gravity.CENTER }
        column.addView(goalView, LinearLayout.LayoutParams(-1, dp(34)))
        countView = label(count.toString(), 64f, INK, true).apply { gravity = Gravity.CENTER }
        column.addView(countView, LinearLayout.LayoutParams(-1, dp(150)))
        column.addView(actionButton("SAY  +1") { increment() }, LinearLayout.LayoutParams(-1, dp(76)))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(actionButton("33 hedef") { setGoal(33) }, LinearLayout.LayoutParams(0, dp(52), 1f))
        row.addView(actionButton("100 hedef") { setGoal(100) }, LinearLayout.LayoutParams(0, dp(52), 1f))
        row.addView(actionButton("Özel hedef") { chooseCustomGoal() }, LinearLayout.LayoutParams(0, dp(52), 1f))
        column.addView(row, LinearLayout.LayoutParams(-1, dp(60)).apply { topMargin = dp(12) })
        column.addView(actionButton("Sayacı sıfırla") { reset() }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(5) })
        column.addView(actionButton("Namaz sonrası tesbihat rehberi") { showTasbihatGuide() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putInt("choice", position).apply()
            }
        }
        update()
        setContentView(scroll)
    }

    private fun increment() {
        count = if (count == Int.MAX_VALUE) 0 else count + 1
        prefs.edit().putInt("count", count).apply()
        update()
        if (count == goal) Toast.makeText(this, "Belirlediğin zikir hedefine ulaştın.", Toast.LENGTH_SHORT).show()
    }
    private fun setGoal(value: Int) {
        goal = value
        prefs.edit().putInt("goal", goal).apply()
        update()
    }
    private fun chooseCustomGoal() {
        val picker = android.widget.NumberPicker(this).apply {
            minValue = 1
            maxValue = 1000
            value = goal.coerceIn(1, 1000)
        }
        AlertDialog.Builder(this)
            .setTitle("Zikir hedefi belirle")
            .setView(picker)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Kaydet") { _, _ -> setGoal(picker.value) }
            .show()
    }

    private fun showTasbihatGuide() {
        val guide = """
            Namazlardan sonra yaygın olarak okunan tesbihat:
            
            1. 33 defa Sübhânallah
            2. 33 defa Elhamdülillah
            3. 33 defa Allahu Ekber
            
            Ardından tehlil zikri ve dua okunabilir.
            Uygulamadaki sayaç bir takip aracıdır; zikirlerin kabulü veya sevabı hakkında hüküm vermez.
        """.trimIndent()
        AlertDialog.Builder(this)
            .setTitle("Tesbihat rehberi")
            .setMessage(guide)
            .setPositiveButton("Anladım", null)
            .show()
    }

    private fun reset() {
        AlertDialog.Builder(this)
            .setMessage("Zikir sayacı sıfırlansın mı?")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sıfırla") { _, _ ->
                count = 0
                prefs.edit().putInt("count", 0).apply()
                update()
            }.show()
    }
    private fun update() {
        countView.text = count.toString()
        goalView.text = "Hedef: $goal   •   Kalan: ${(goal - count).coerceAtLeast(0)}"
    }
}

private data class BeautifulName(val arabic: String, val latin: String, val meaning: String)

class NamesActivity : Activity() {
    private val names = listOf(
        BeautifulName("اللّٰه", "Allah", "Eşi benzeri olmayan tek ilah"),
        BeautifulName("الرَّحْمَٰن", "Er-Rahmân", "Rahmeti bütün varlıkları kuşatan"),
        BeautifulName("الرَّحِيم", "Er-Rahîm", "Çok merhamet eden"),
        BeautifulName("الْمَلِك", "El-Melik", "Mülkün gerçek sahibi"),
        BeautifulName("الْقُدُّوس", "El-Kuddûs", "Her türlü eksiklikten uzak"),
        BeautifulName("السَّلَام", "Es-Selâm", "Esenlik ve selamet veren"),
        BeautifulName("الْمُؤْمِن", "El-Mü’min", "Güven veren"),
        BeautifulName("الْمُهَيْمِن", "El-Müheymin", "Gözetip koruyan"),
        BeautifulName("الْعَزِيز", "El-Azîz", "Mutlak izzet ve güç sahibi"),
        BeautifulName("الْجَبَّار", "El-Cebbâr", "Kudreti üstün olan"),
        BeautifulName("الْمُتَكَبِّر", "El-Mütekebbir", "Azamet sahibi"),
        BeautifulName("الْخَالِق", "El-Hâlık", "Yaratan"),
        BeautifulName("الْبَارِئ", "El-Bâri", "Kusursuzca var eden"),
        BeautifulName("الْمُصَوِّر", "El-Musavvir", "Varlıklara şekil veren"),
        BeautifulName("الْغَفَّار", "El-Gaffâr", "Çok bağışlayan"),
        BeautifulName("الْقَهَّار", "El-Kahhâr", "Her şeye hükmü geçen"),
        BeautifulName("الْوَهَّاب", "El-Vehhâb", "Karşılıksız veren"),
        BeautifulName("الرَّزَّاق", "Er-Rezzâk", "Rızık veren"),
        BeautifulName("الْفَتَّاح", "El-Fettâh", "Hayır kapılarını açan"),
        BeautifulName("الْعَلِيم", "El-Alîm", "Her şeyi bilen"),
        BeautifulName("الْقَابِض", "El-Kâbıd", "Dilediğinde daraltan"),
        BeautifulName("الْبَاسِط", "El-Bâsıt", "Dilediğinde genişleten"),
        BeautifulName("الْخَافِض", "El-Hâfıd", "Alçaltan"),
        BeautifulName("الرَّافِع", "Er-Râfi", "Yükselten"),
        BeautifulName("الْمُعِزّ", "El-Muiz", "İzzet veren"),
        BeautifulName("الْمُذِلّ", "El-Müzil", "Dilediğini alçaltan"),
        BeautifulName("السَّمِيع", "Es-Semî", "Her şeyi işiten"),
        BeautifulName("الْبَصِير", "El-Basîr", "Her şeyi gören"),
        BeautifulName("الْحَكَم", "El-Hakem", "Hükmeden"),
        BeautifulName("الْعَدْل", "El-Adl", "Mutlak adalet sahibi"),
        BeautifulName("اللَّطِيف", "El-Latîf", "Lütfu ve ihsanı bol"),
        BeautifulName("الْخَبِير", "El-Habîr", "Her şeyden haberdar"),
        BeautifulName("الْحَلِيم", "El-Halîm", "Hilm sahibi, acele cezalandırmayan"),
        BeautifulName("الْعَظِيم", "El-Azîm", "Pek yüce"),
        BeautifulName("الْغَفُور", "El-Gafûr", "Çok bağışlayan"),
        BeautifulName("الشَّكُور", "Eş-Şekûr", "Az iyiliğe çok karşılık veren"),
        BeautifulName("الْعَلِيّ", "El-Aliyy", "Yüceler yücesi"),
        BeautifulName("الْكَبِير", "El-Kebîr", "Çok büyük"),
        BeautifulName("الْحَفِيظ", "El-Hafîz", "Koruyup gözeten"),
        BeautifulName("الْمُقِيت", "El-Mukît", "Rızık ve güç veren"),
        BeautifulName("الْحَسِيب", "El-Hasîb", "Hesaba çeken, kullarına yeten"),
        BeautifulName("الْجَلِيل", "El-Celîl", "Ululuk sahibi"),
        BeautifulName("الْكَرِيم", "El-Kerîm", "Cömertliği bol"),
        BeautifulName("الرَّقِيب", "Er-Rakîb", "Gözetleyen"),
        BeautifulName("الْمُجِيب", "El-Mücîb", "Dualara karşılık veren"),
        BeautifulName("الْوَاسِع", "El-Vâsi", "İlmi ve rahmeti geniş"),
        BeautifulName("الْحَكِيم", "El-Hakîm", "Hikmet sahibi"),
        BeautifulName("الْوَدُود", "El-Vedûd", "Çok seven"),
        BeautifulName("الْمَجِيد", "El-Mecîd", "Şanı yüce"),
        BeautifulName("الْبَاعِث", "El-Bâis", "Ölüleri diriltip kaldıran"),
        BeautifulName("الشَّهِيد", "Eş-Şehîd", "Her şeye şahit"),
        BeautifulName("الْحَقّ", "El-Hakk", "Varlığı ve sözü gerçek olan"),
        BeautifulName("الْوَكِيل", "El-Vekîl", "Kendisine dayanılıp güvenilen"),
        BeautifulName("الْقَوِيّ", "El-Kaviyy", "Kuvveti sonsuz"),
        BeautifulName("الْمَتِين", "El-Metîn", "Kudreti sarsılmaz"),
        BeautifulName("الْوَلِيّ", "El-Veliyy", "Dost ve yardımcı"),
        BeautifulName("الْحَمِيد", "El-Hamîd", "Övülmeye layık"),
        BeautifulName("الْمُحْصِي", "El-Muhsî", "Her şeyi sayıp bilen"),
        BeautifulName("الْمُبْدِئ", "El-Mübdi", "İlk kez yaratan"),
        BeautifulName("الْمُعِيد", "El-Muîd", "Yeniden yaratan"),
        BeautifulName("الْمُحْيِي", "El-Muhyî", "Hayat veren"),
        BeautifulName("الْمُمِيت", "El-Mümît", "Ölümü yaratan"),
        BeautifulName("الْحَيّ", "El-Hayy", "Diri ve hayat sahibi"),
        BeautifulName("الْقَيُّوم", "El-Kayyûm", "Her şeyi ayakta tutan"),
        BeautifulName("الْوَاجِد", "El-Vâcid", "Hiçbir şeyden yoksun olmayan"),
        BeautifulName("الْمَاجِد", "El-Mâcid", "Şanı ve keremi yüce"),
        BeautifulName("الْوَاحِد", "El-Vâhid", "Bir ve tek olan"),
        BeautifulName("الصَّمَد", "Es-Samed", "Her şeyin kendisine muhtaç olduğu"),
        BeautifulName("الْقَادِر", "El-Kâdir", "Her şeye gücü yeten"),
        BeautifulName("الْمُقْتَدِر", "El-Muktedir", "Kudreti sonsuz"),
        BeautifulName("الْمُقَدِّم", "El-Mukaddim", "Dilediğini öne alan"),
        BeautifulName("الْمُؤَخِّر", "El-Muahhir", "Dilediğini geri bırakan"),
        BeautifulName("الْأَوَّل", "El-Evvel", "Başlangıcı olmayan ilk"),
        BeautifulName("الْآخِر", "El-Âhir", "Sonu olmayan"),
        BeautifulName("الظَّاهِر", "Ez-Zâhir", "Varlığı apaçık"),
        BeautifulName("الْبَاطِن", "El-Bâtın", "Mahiyeti duyularla kavranamayan"),
        BeautifulName("الْوَالِي", "El-Vâlî", "Kâinatı yöneten"),
        BeautifulName("الْمُتَعَالِي", "El-Müteâlî", "Her şeyden yüce"),
        BeautifulName("الْبَرّ", "El-Berr", "İyiliği ve ihsanı bol"),
        BeautifulName("التَّوَّاب", "Et-Tevvâb", "Tövbeleri kabul eden"),
        BeautifulName("الْمُنْتَقِم", "El-Müntakim", "Adaletiyle karşılık veren"),
        BeautifulName("الْعَفُوّ", "El-Afüvv", "Affı çok olan"),
        BeautifulName("الرَّؤُوف", "Er-Raûf", "Çok şefkatli"),
        BeautifulName("مَالِكُ الْمُلْك", "Mâlikü’l-Mülk", "Mülkün gerçek sahibi"),
        BeautifulName("ذُو الْجَلَالِ وَالْإِكْرَام", "Zü’l-Celâli ve’l-İkrâm", "Celal ve ikram sahibi"),
        BeautifulName("الْمُقْسِط", "El-Muksit", "Adaletle hükmeden"),
        BeautifulName("الْجَامِع", "El-Câmi", "Bir araya toplayan"),
        BeautifulName("الْغَنِيّ", "El-Ganî", "Hiçbir şeye muhtaç olmayan"),
        BeautifulName("الْمُغْنِي", "El-Muğnî", "Zengin kılan"),
        BeautifulName("الْمَانِع", "El-Mâni", "Dilediğini engelleyen"),
        BeautifulName("الضَّارّ", "Ed-Dârr", "Zarar ve sıkıntıyı da hikmetiyle yaratan"),
        BeautifulName("النَّافِع", "En-Nâfi", "Fayda veren"),
        BeautifulName("النُّور", "En-Nûr", "Nurlandıran"),
        BeautifulName("الْهَادِي", "El-Hâdî", "Hidayet veren"),
        BeautifulName("الْبَدِيع", "El-Bedî", "Eşsiz ve örneksiz yaratan"),
        BeautifulName("الْبَاقِي", "El-Bâkî", "Varlığının sonu olmayan"),
        BeautifulName("الْوَارِث", "El-Vâris", "Her şeyin gerçek varisi"),
        BeautifulName("الرَّشِيد", "Er-Reşîd", "Doğru yolu gösteren"),
        BeautifulName("الصَّبُور", "Es-Sabûr", "Çok sabırlı")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (scroll, column) = page("Allah’ın Güzel İsimleri")
        column.addView(label(
            "Diyanet Din İşleri Yüksek Kurulu yayınında aktarılan yaygın 99 isim listesi esas alınmıştır. İsimlerin Allah’ın bütün isimlerini 99 ile sınırlamadığı da aynı kaynakta belirtilir.",
            13f, MUTED
        ))
        if (names.size != 99) {
            Toast.makeText(this, "İsim listesi doğrulama hatası.", Toast.LENGTH_LONG).show()
        }
        names.forEachIndexed { index, item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(CARD)
                    cornerRadius = dp(14).toFloat()
                }
            }
            card.addView(label("${index + 1}.  ${item.arabic}", 24f, INK, true).apply {
                gravity = Gravity.END
            })
            card.addView(label(item.latin, 15f, GOLD, true))
            card.addView(label(item.meaning, 14f, INK))
            card.addView(actionButton("Bu ismi paylaş") {
                val shareText = "${item.arabic}\\n${item.latin}\\nAnlamı: ${item.meaning}\\nKaynak: Diyanet İşleri Başkanlığı"
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                }
                startActivity(android.content.Intent.createChooser(send, "Allah’ın ismini paylaş"))
            })
            column.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        column.addView(label("Kaynak: Diyanet İşleri Başkanlığı, Din İşleri Yüksek Kurulu, Fatwas of High Board of Religious Affairs (2022), s. 55–57.", 11f, MUTED))
        setContentView(scroll)
    }
}

class HadithActivity : Activity() {
    private data class Hadith(val text: String, val source: String, val url: String)
    private val hadiths = listOf(
        Hadith("Ameller niyetlere göredir; herkese niyet ettiğinin karşılığı vardır.", "Sahih al-Bukhari 1", "https://sunnah.com/bukhari:1"),
        Hadith("Müslüman, insanların elinden ve dilinden güvende olduğu kimsedir.", "Riyâzü’s-Sâlihîn 1565 (Buhârî ve Müslim rivayeti)", "https://sunnah.com/riyadussalihin:1565"),
        Hadith("Kolaylaştırın, zorlaştırmayın; müjdeleyin, nefret ettirmeyin.", "Sahih al-Bukhari 6125; Riyâzü’s-Sâlihîn 636", "https://sunnah.com/bukhari:6125"),
        Hadith("Kişi kendisi için sevdiğini kardeşi için de sevmedikçe gerçek anlamda iman etmiş olmaz.", "Sahih al-Bukhari 13; Sahih Muslim 45a (Nevevî, 40 Hadis 13)", "https://sunnah.com/nawawi40:13"),
        Hadith("Güzel söz sadakadır.", "Sahih al-Bukhari 2891; Riyâzü’s-Sâlihîn 693", "https://sunnah.com/bukhari:2891"),
        Hadith("Temizlik imanın yarısıdır.", "Sahih Muslim 223", "https://sunnah.com/muslim:223")
    )
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (scroll, column) = page("Hadisler ve güzel sözler")
        column.addView(label("Aşağıdaki hadislerin kısa Türkçe anlamları ve kaynak künyeleri birlikte verilmiştir.", 13f, MUTED))
        hadiths.forEachIndexed { i, item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(CARD)
                    cornerRadius = dp(14).toFloat()
                }
            }
            card.addView(label("Hadis ${i + 1}", 13f, GOLD, true))
            card.addView(label("“${item.text}”", 17f, INK, true))
            card.addView(label(item.source, 12f, MUTED))
            val share = actionButton("Paylaş") {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, "“${item.text}”\nKaynak: ${item.source}")
                }
                startActivity(android.content.Intent.createChooser(send, "Hadisi paylaş"))
            }
            card.addView(share)
            card.addView(actionButton("Kaynağı görüntüle") {
                startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(item.url)))
            })
            column.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
        setContentView(scroll)
    }
}
