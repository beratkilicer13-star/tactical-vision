package com.berat.namazasistani

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

class DailyReminderActivity : Activity() {
    private data class Reflection(val text: String, val note: String)
    private val reflections = listOf(
        Reflection("Güzel bir söz, bazen bir insanın gününü değiştirebilir.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Dua ederken yalnızca istediğini değil, şükrettiğini de hatırla.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("İyilik küçük görünse bile kıymetsiz değildir.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Bir işi hayırla başlat, sabırla sürdür.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Kalbini kırdığın biri varsa gönlünü almayı erteleme.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Bugün kendine de başkalarına da merhametli davran.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Şükür, sahip olduklarının kıymetini fark etmektir.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Bilmediğin konuda hüküm vermeden önce araştır.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Sabır, doğru bildiğin iyilikte sebat etmektir.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Bir insanı dinlemek de ona verilen bir değerdir.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Bugün bir iyiliği karşılık beklemeden yap.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Vaktini koru; geçen zaman geri gelmez.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Affetmek, her zaman unutmak değil; yükünü hafifletmektir.", "Günlük hatırlatma • Uygulama notu"),
        Reflection("Kendini başkalarıyla değil, dünkü hâlinle kıyasla.", "Günlük hatırlatma • Uygulama notu")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val item = reflections[(day - 1) % reflections.size]
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(24))
            setBackgroundColor(0xFF101613.toInt())
        }
        column.addView(TextView(this).apply {
            text = "Günün güzel sözü"
            textSize = 24f
            setTextColor(0xFFE7EDE8.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
        })
        column.addView(TextView(this).apply {
            text = "“${item.text}”"
            textSize = 25f
            setTextColor(0xFFE7EDE8.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(30), dp(8), dp(22))
        })
        column.addView(TextView(this).apply {
            text = item.note + "\nBu cümle hadis veya ayet değildir; uygulama içi bir hatırlatmadır."
            textSize = 13f
            setTextColor(0xFF9AA89F.toInt())
            gravity = Gravity.CENTER
        })
        column.addView(Button(this).apply {
            text = "Paylaş"
            isAllCaps = false
            setOnClickListener {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "“${item.text}”\n${item.note}\nNot: Ayet veya hadis değildir.")
                }
                startActivity(Intent.createChooser(send, "Güzel sözü paylaş"))
            }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(24) })
        setContentView(column)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
