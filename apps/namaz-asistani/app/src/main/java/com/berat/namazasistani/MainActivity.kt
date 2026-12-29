package com.berat.namazasistani

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var locationLabel: TextView
    private lateinit var permissionStatus: TextView
    private lateinit var nextPrayerName: TextView
    private lateinit var nextPrayerTime: TextView
    private lateinit var countdown: TextView
    private lateinit var prayerRows: LinearLayout
    private var nextPrayerDate: Date? = null
    private val prayerCountdownViews = mutableListOf<Pair<TextView, Date>>()

    private val prayerKeys = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    private val prayerNameResources = listOf(
        R.string.prayer_fajr, R.string.prayer_dhuhr, R.string.prayer_asr,
        R.string.prayer_maghrib, R.string.prayer_isha
    )
    private val arabicPrayerResources = listOf(
        R.string.prayer_arabic_fajr, R.string.prayer_arabic_dhuhr, R.string.prayer_arabic_asr,
        R.string.prayer_arabic_maghrib, R.string.prayer_arabic_isha
    )
    private val methodCodes = listOf(
        "TURKEY", "MWL", "EGYPT", "KARACHI", "UMM_AL_QURA",
        "DUBAI", "QATAR", "KUWAIT", "MOONSIGHT", "SINGAPORE", "NORTH_AMERICA"
    )
    private val methodNameResources = listOf(
        R.string.method_turkey, R.string.method_mwl, R.string.method_egypt,
        R.string.method_karachi, R.string.method_umm, R.string.method_dubai,
        R.string.method_qatar, R.string.method_kuwait, R.string.method_moonsight,
        R.string.method_singapore, R.string.method_north_america
    )
    private val reminderValues = listOf(0, 5, 10, 15, 30, 45, 60)

    private val countdownTicker = object : Runnable {
        override fun run() {
            updateCountdown()
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!prefs.getBoolean("turkey_method_migration_v1", false)) {
            val previousMethod = prefs.getString("method", null)
            if (previousMethod == null || previousMethod == "MWL" || previousMethod == "TURKEY_APPROX") {
                prefs.edit().putString("method", "TURKEY").apply()
            }
            prefs.edit().putBoolean("turkey_method_migration_v1", true).apply()
        }
        PrayerNotifications.createChannels(this)
        buildUi()
        requestInitialPermissions()
        refreshAndSchedule()
        refreshDiyanetIfNeeded(force = true)
    }

    override fun onResume() {
        super.onResume()
        refreshAndSchedule()
        refreshDiyanetIfNeeded()
        updatePermissionStatus()
        handler.removeCallbacks(countdownTicker)
        handler.post(countdownTicker)
    }

    override fun onPause() {
        handler.removeCallbacks(countdownTicker)
        super.onPause()
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(COLOR_BACKGROUND)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }
        scroll.addView(content)

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }
        brand.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            contentDescription = getString(R.string.app_title)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(112), dp(112)))
        brand.addView(label(getString(R.string.app_title), 27f, COLOR_PRIMARY, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.10f
        }, margins(-1, -2, top = dp(4)))
        brand.addView(label(getString(R.string.app_subtitle), 13f, COLOR_MUTED).apply {
            gravity = Gravity.CENTER
        }, margins(-1, -2, top = dp(5)))
        content.addView(brand, margins(-1, -2, bottom = dp(10)))

        locationLabel = label(getString(R.string.location_unknown), 13f, COLOR_PRIMARY, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = rounded(COLOR_CARD_ALT, dp(14))
        }
        content.addView(locationLabel, margins(-1, -2, top = dp(8), bottom = dp(14)))

        permissionStatus = label("", 13f, COLOR_WARNING).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(COLOR_WARNING_BG, dp(12))
        }
        content.addView(permissionStatus, margins(-1, -2, bottom = dp(16)))

        val hero = card(COLOR_CARD_HERO, dp(20))
        hero.addView(label(getString(R.string.next_prayer), 11f, COLOR_ACCENT, true), wrap())
        nextPrayerName = label(getString(R.string.no_upcoming), 25f, 0xFFE7EDE8.toInt(), true)
        hero.addView(nextPrayerName, margins(-1, -2, top = dp(10)))
        nextPrayerTime = label("--:--", 37f, COLOR_ACCENT, true)
        hero.addView(nextPrayerTime, margins(-1, -2, top = dp(2)))
        countdown = label("", 14f, 0xFF9AA89F.toInt())
        hero.addView(countdown, margins(-1, -2, top = dp(6)))
        content.addView(hero, margins(-1, -2, bottom = dp(18)))

        val timesCard = card(COLOR_CARD, dp(16))
        timesCard.addView(label(getString(R.string.today_schedule), 11f, COLOR_ACCENT, true), wrap())
        prayerRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        timesCard.addView(prayerRows, margins(-1, -2, top = dp(8)))
        content.addView(timesCard, margins(-1, -2, bottom = dp(18)))

        content.addView(
            primaryButton("Diyanet il ve ilçe seç") { showDiyanetDistrictPicker() },
            margins(-1, dp(52), bottom = dp(10))
        )

        val actionButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actionButtons.addView(
            secondaryButton(getString(R.string.test_adhan)) { testAdhan() },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) }
        )
        actionButtons.addView(
            secondaryButton(getString(R.string.permissions)) { configurePermissions() },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) }
        )
        content.addView(actionButtons, margins(-1, -2, bottom = dp(8)))
        content.addView(
            stopButton(getString(R.string.stop_adhan)) { stopAdhan() },
            margins(-1, dp(46), bottom = dp(18))
        )

        val settings = card(COLOR_CARD, dp(16))
        settings.addView(label(getString(R.string.settings_title), 11f, COLOR_ACCENT, true), wrap())

        settings.addView(Switch(this).apply {
            text = getString(R.string.voice_enabled)
            textSize = 14f
            setTextColor(COLOR_PRIMARY)
            isChecked = prefs.getBoolean("enabled", true)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("enabled", checked).apply()
                refreshAndSchedule()
            }
        }, margins(-1, dp(54), top = dp(8)))

        settings.addView(
            label("Diyanet resmî takvimi", 13f, COLOR_MUTED, true),
            margins(-1, -2, top = dp(12), bottom = dp(4))
        )
        settings.addView(
            label("Seçili bölge: ${DiyanetPrayerRepository.selectedName(this)}", 13f, COLOR_PRIMARY),
            margins(-1, -2, bottom = dp(8))
        )
        settings.addView(
            secondaryButton("İl / ilçe değiştir") { showDiyanetDistrictPicker() },
            margins(-1, dp(46), bottom = dp(8))
        )

        val reminderSpinner = spinner(listOf(
            getString(R.string.reminder_none),
            getString(R.string.reminder_minutes, 5),
            getString(R.string.reminder_minutes, 10),
            getString(R.string.reminder_minutes, 15),
            getString(R.string.reminder_minutes, 30),
            getString(R.string.reminder_minutes, 45),
            getString(R.string.reminder_minutes, 60)
        ))
        reminderSpinner.setSelection(reminderValues.indexOf(prefs.getInt("reminder_minutes", 45)).coerceAtLeast(0))
        reminderSpinner.onItemSelectedListener = itemSelected { position ->
            val selected = reminderValues[position]
            if (prefs.getInt("reminder_minutes", 0) != selected) {
                prefs.edit().putInt("reminder_minutes", selected).apply()
                refreshAndSchedule()
            }
        }
        addSetting(settings, getString(R.string.reminder_before), reminderSpinner)

        settings.addView(
            label(getString(R.string.prayer_alerts_title), 11f, COLOR_MUTED, true),
            margins(-1, -2, top = dp(16), bottom = dp(4))
        )
        prayerKeys.forEachIndexed { index, key ->
            settings.addView(Switch(this).apply {
                text = getString(prayerNameResources[index])
                textSize = 14f
                setTextColor(COLOR_PRIMARY)
                isChecked = prefs.getBoolean("prayer_$key", true)
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean("prayer_$key", checked).apply()
                    refreshAndSchedule()
                }
            }, margins(-1, dp(48)))
        }

        content.addView(settings, margins(-1, -2, bottom = dp(18)))
        content.addView(
            secondaryButton(getString(R.string.battery_help)) { showBatteryHelp() },
            margins(-1, dp(48), bottom = dp(14))
        )
        content.addView(
            secondaryButton(getString(R.string.worship_hub)) {
                startActivity(Intent(this, WorshipHubActivity::class.java))
            },
            margins(-1, dp(52), bottom = dp(14))
        )
        content.addView(label(getString(R.string.privacy_note), 12f, COLOR_MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(8))
        }, wrap())
        content.addView(label(getString(R.string.accuracy_note), 11f, COLOR_MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(4), dp(12), dp(8))
        }, wrap())

        setContentView(scroll)
    }

    private fun addSetting(parent: LinearLayout, title: String, control: Spinner) {
        val group = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        group.addView(label(title, 13f, COLOR_MUTED), wrap())
        group.addView(control, margins(-1, dp(48), top = dp(3)))
        parent.addView(group, wrap())
    }

    private fun spinner(values: List<String>): Spinner = Spinner(this).apply {
        val adapter = object : ArrayAdapter<String>(
            this@MainActivity, android.R.layout.simple_spinner_item, values
        ) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(COLOR_PRIMARY)
                    textSize = 14f
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                }

            override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                (super.getDropDownView(position, convertView, parent) as TextView).apply {
                    setTextColor(COLOR_PRIMARY)
                    setBackgroundColor(COLOR_CARD)
                    textSize = 14f
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                }
        }
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        this.adapter = adapter
        backgroundTintList = ColorStateList.valueOf(COLOR_ACCENT)
    }

    private fun itemSelected(action: (Int) -> Unit): AdapterView.OnItemSelectedListener =
        object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?, view: View?, position: Int, id: Long
            ) = action(position)

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

    private fun refreshDiyanetIfNeeded(force: Boolean = false) {
        val last = prefs.getLong("diyanet_cache_time", 0L)
        if (!force && System.currentTimeMillis() - last < 6 * 60 * 60 * 1000L) return
        DiyanetPrayerRepository.refresh(this) { success, error ->
            if (success) {
                locationLabel.text = "Diyanet • ${DiyanetPrayerRepository.selectedName(this)}"
                refreshAndSchedule()
                Toast.makeText(this, "Diyanet vakitleri güncellendi.", Toast.LENGTH_SHORT).show()
            } else if (DiyanetPrayerRepository.day(this, Calendar.getInstance()) == null) {
                permissionStatus.text = "Diyanet vakitleri alınamadı: ${error ?: "Bağlantıyı kontrol edin"}"
                permissionStatus.setTextColor(COLOR_WARNING)
            }
        }
    }

    private fun showDiyanetDistrictPicker() {
        Toast.makeText(this, "81 ilin listesi yükleniyor…", Toast.LENGTH_SHORT).show()
        DiyanetPrayerRepository.chooseCities { cities, cityError ->
            if (cities.isNullOrEmpty()) {
                Toast.makeText(this, cityError ?: "İl listesi alınamadı", Toast.LENGTH_LONG).show()
                return@chooseCities
            }
            AlertDialog.Builder(this)
                .setTitle("İl seç")
                .setItems(cities.map { it.name }.toTypedArray()) { _, cityIndex ->
                    val city = cities[cityIndex]
                    Toast.makeText(this, "${city.name} ilçeleri yükleniyor…", Toast.LENGTH_SHORT).show()
                    DiyanetPrayerRepository.chooseDistricts(city) { districts, districtError ->
                        if (districts.isNullOrEmpty()) {
                            Toast.makeText(this, districtError ?: "İlçe listesi alınamadı", Toast.LENGTH_LONG).show()
                            return@chooseDistricts
                        }
                        AlertDialog.Builder(this)
                            .setTitle("${city.name} • İlçe seç")
                            .setItems(districts.map { it.name }.toTypedArray()) { _, districtIndex ->
                                val selected = districts[districtIndex]
                                Toast.makeText(this, "${selected.name} vakitleri indiriliyor…", Toast.LENGTH_SHORT).show()
                                DiyanetPrayerRepository.select(this, selected) { success, message ->
                                    if (success) {
                                        locationLabel.text = "Diyanet • ${selected.name}"
                                        refreshAndSchedule()
                                    } else {
                                        Toast.makeText(this, message ?: "Vakitler alınamadı", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                            .setNegativeButton(R.string.cancel, null)
                            .show()
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun refreshAndSchedule() {
        if (!::prayerRows.isInitialized) return
        val todayTimes = DiyanetPrayerRepository.day(this, Calendar.getInstance())
        if (todayTimes == null) {
            locationLabel.text = "Diyanet • ${DiyanetPrayerRepository.selectedName(this)}"
            prayerRows.removeAllViews()
            nextPrayerName.text = getString(R.string.no_upcoming)
            nextPrayerTime.text = "--:--"
            countdown.text = "Resmî vakitler indiriliyor…"
            nextPrayerDate = null
            AlarmScheduler.scheduleUpcoming(this)
            updatePermissionStatus()
            return
        }

        locationLabel.text = "Diyanet • ${DiyanetPrayerRepository.selectedName(this)}"
        prayerRows.removeAllViews()
        prayerCountdownViews.clear()
        val now = System.currentTimeMillis()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val tomorrowTimes = DiyanetPrayerRepository.day(this, tomorrow)?.toMap().orEmpty()
        val activeIndex = todayTimes.indexOfLast { it.second.time <= now }.let { if (it < 0) 4 else it }
        todayTimes.forEachIndexed { index, (key, time) ->
            val target = if (time.time > now) time else tomorrowTimes[key] ?: time
            prayerRows.addView(prayerRow(key, time, target, index == activeIndex))
        }
        val upcoming = todayTimes.firstOrNull { it.second.time > now } ?: tomorrowTimes.entries
            .firstOrNull()?.let { it.key to it.value }
        if (upcoming != null) {
            val index = prayerKeys.indexOf(upcoming.first).coerceAtLeast(0)
            nextPrayerName.text = getString(prayerNameResources[index])
            nextPrayerTime.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(upcoming.second)
            nextPrayerDate = upcoming.second
            updateCountdown()
        } else {
            nextPrayerName.text = getString(R.string.no_upcoming)
            nextPrayerTime.text = "--:--"
            countdown.text = ""
            nextPrayerDate = null
        }
        AlarmScheduler.scheduleUpcoming(this)
        updatePermissionStatus()
    }

    private fun prayerRow(key: String, time: Date, target: Date, active: Boolean): View {
        val index = prayerKeys.indexOf(key).coerceAtLeast(0)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(if (active) COLOR_ACCENT else COLOR_CARD_ALT, dp(12))
        }
        val names = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        names.addView(label(getString(arabicPrayerResources[index]), 15f, COLOR_PRIMARY, true), wrap())
        names.addView(label(getString(prayerNameResources[index]), 12f, COLOR_MUTED), margins(-1, -2, top = dp(1)))
        row.addView(names, LinearLayout.LayoutParams(0, dp(48), 1f))
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        }
        details.addView(label(SimpleDateFormat("HH:mm", Locale.getDefault()).format(time), 16f, COLOR_PRIMARY, true).apply {
            gravity = Gravity.END
        }, wrap())
        val remaining = label("", 11f, COLOR_MUTED).apply { gravity = Gravity.END }
        details.addView(remaining, wrap())
        prayerCountdownViews.add(remaining to target)
        row.addView(details, LinearLayout.LayoutParams(dp(112), dp(48)))
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(3), 0, dp(3))
            addView(row, wrap())
        }
    }

    private fun updateCountdown() {
        val now = System.currentTimeMillis()
        prayerCountdownViews.forEach { (view, target) ->
            val secondsLeft = ((target.time - now).coerceAtLeast(0L)) / 1000L
            val hoursLeft = secondsLeft / 3600L
            val minutesLeft = (secondsLeft % 3600L) / 60L
            val secondsPart = secondsLeft % 60L
            view.text = String.format(Locale.getDefault(), "%02d:%02d:%02d", hoursLeft, minutesLeft, secondsPart)
        }
        val target = nextPrayerDate ?: return
        val difference = target.time - System.currentTimeMillis()
        if (difference <= 0L) {
            refreshAndSchedule()
            return
        }
        val totalSeconds = difference / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        countdown.text = getString(
            R.string.remaining_format,
            String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
        )
    }

    private fun requestInitialPermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_PERMISSIONS)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            refreshAndSchedule()
            updatePermissionStatus()
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestCurrentLocation() {
        if (!hasLocationPermission()) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                REQUEST_PERMISSIONS
            )
            return
        }

        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        val knownLocation = runCatching {
            manager.getProviders(true)
                .mapNotNull { provider ->
                    runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                }
                .maxByOrNull { it.time }
        }.getOrNull()

        if (knownLocation != null && System.currentTimeMillis() - knownLocation.time <= 6 * 60 * 60 * 1000L) {
            saveLocation(knownLocation)
        }

        val fineGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val gpsEnabled = fineGranted && runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
        val networkEnabled = runCatching {
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
        val provider = when {
            gpsEnabled -> LocationManager.GPS_PROVIDER
            networkEnabled -> LocationManager.NETWORK_PROVIDER
            else -> null
        }

        if (provider == null) {
            if (knownLocation == null) {
                Toast.makeText(this, R.string.location_error, Toast.LENGTH_LONG).show()
            }
            refreshAndSchedule()
            return
        }

        try {
            manager.requestSingleUpdate(provider, object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    saveLocation(location)
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, R.string.location_saved, Toast.LENGTH_SHORT).show()
                        refreshAndSchedule()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }, Looper.getMainLooper())
        } catch (_: SecurityException) {
            Toast.makeText(this, R.string.status_location_permission, Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            if (knownLocation == null) Toast.makeText(this, R.string.location_error, Toast.LENGTH_LONG).show()
        }
        refreshAndSchedule()
    }

    private fun saveLocation(location: Location) {
        prefs.edit()
            .putString("latitude", location.latitude.toString())
            .putString("longitude", location.longitude.toString())
            .putBoolean("manual_location", false)
            .apply()
    }

    private fun showManualLocationDialog() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(12), dp(22), 0)
        }
        val latitudeInput = EditText(this).apply {
            hint = getString(R.string.latitude)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            setSingleLine(true)
            setText(prefs.getString("latitude", ""))
        }
        val longitudeInput = EditText(this).apply {
            hint = getString(R.string.longitude)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            setSingleLine(true)
            setText(prefs.getString("longitude", ""))
        }
        panel.addView(latitudeInput, wrap())
        panel.addView(longitudeInput, margins(-1, -2, top = dp(8)))

        AlertDialog.Builder(this)
            .setTitle(R.string.coordinates_title)
            .setView(panel)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val latitude = latitudeInput.text.toString().trim().replace(',', '.').toDoubleOrNull()
                val longitude = longitudeInput.text.toString().trim().replace(',', '.').toDoubleOrNull()
                if (latitude == null || longitude == null ||
                    !latitude.isFinite() || latitude !in -90.0..90.0 ||
                    !longitude.isFinite() || longitude !in -180.0..180.0
                ) {
                    Toast.makeText(this, R.string.invalid_coordinates, Toast.LENGTH_LONG).show()
                } else {
                    prefs.edit()
                        .putString("latitude", latitude.toString())
                        .putString("longitude", longitude.toString())
                        .putBoolean("manual_location", true)
                        .apply()
                    refreshAndSchedule()
                    Toast.makeText(this, R.string.location_saved, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun configurePermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_PERMISSIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(AlarmManager::class.java)
            if (!alarmManager.canScheduleExactAlarms()) {
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            .setData(android.net.Uri.parse("package:$packageName"))
                    )
                }
            }
        }
        updatePermissionStatus()
    }

    private fun updatePermissionStatus() {
        if (!::permissionStatus.isInitialized) return
        val hasCoordinates = DiyanetPrayerRepository.day(this, Calendar.getInstance()) != null
        val hasNotifications = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val hasExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        val ready = hasCoordinates && hasExact && hasNotifications

        permissionStatus.text = when {
            !hasCoordinates -> "Diyanet vakitleri bekleniyor"
            !hasExact -> getString(R.string.status_exact_missing)
            !hasNotifications -> getString(R.string.status_notification_missing)
            else -> getString(R.string.status_ready)
        }
        permissionStatus.setTextColor(if (ready) COLOR_SUCCESS else COLOR_WARNING)
        permissionStatus.background = rounded(if (ready) COLOR_SUCCESS_BG else COLOR_WARNING_BG, dp(12))
    }

    private fun testAdhan() {
        val intent = Intent(this, SpeechService::class.java).putExtra("test_adhan", true)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, intent)
            } else {
                startService(intent)
            }
            Toast.makeText(this, "Titreşim başladı. Ezan 1,8 saniye sonra başlayacak.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, R.string.service_voice_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun stopAdhan() {
        val intent = Intent(this, SpeechService::class.java).setAction(SpeechService.ACTION_STOP)
        runCatching { startService(intent) }
    }

    private fun showBatteryHelp() {
        AlertDialog.Builder(this)
            .setTitle(R.string.battery_dialog_title)
            .setMessage(R.string.battery_dialog_message)
            .setPositiveButton(R.string.ok) { _, _ ->
                runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun primaryButton(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        textSize = 13f
        isAllCaps = false
        setTextColor(COLOR_PRIMARY)
        backgroundTintList = ColorStateList.valueOf(COLOR_ACCENT)
        setOnClickListener { action() }
    }

    private fun stopButton(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        textSize = 14f
        isAllCaps = false
        setTextColor(0xFFE7EDE8.toInt())
        backgroundTintList = ColorStateList.valueOf(0xFF25332B.toInt())
        setOnClickListener { action() }
    }

    private fun secondaryButton(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        textSize = 13f
        isAllCaps = false
        setTextColor(COLOR_ACCENT)
        backgroundTintList = ColorStateList.valueOf(COLOR_CARD_ALT)
        setOnClickListener { action() }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    private fun card(color: Int, padding: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(padding, padding, padding, padding)
        background = rounded(color, dp(20))
    }

    private fun rounded(color: Int, radius: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun wrap() = LinearLayout.LayoutParams(-1, -2)

    private fun margins(width: Int, height: Int, top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(width, height).apply {
            topMargin = top
            bottomMargin = bottom
        }

    companion object {
        private const val REQUEST_PERMISSIONS = 100
        private const val COLOR_BACKGROUND = 0xFF101613.toInt()
        private const val COLOR_CARD = 0xFF1B241F.toInt()
        private const val COLOR_CARD_ALT = 0xFF25332B.toInt()
        private const val COLOR_CARD_HERO = 0xFF1C3026.toInt()
        private const val COLOR_ACCENT = 0xFF83A98F.toInt()
        private const val COLOR_GOLD = 0xFF83A98F.toInt()
        private const val COLOR_PRIMARY = 0xFFE7EDE8.toInt()
        private const val COLOR_MUTED = 0xFF9AA89F.toInt()
        private const val COLOR_DIVIDER = 0xFF334239.toInt()
        private const val COLOR_WARNING = 0xFFB89B69.toInt()
        private const val COLOR_WARNING_BG = 0xFF302B20.toInt()
        private const val COLOR_SUCCESS = 0xFF83A98F.toInt()
        private const val COLOR_SUCCESS_BG = 0xFF263A30.toInt()
    }
}
