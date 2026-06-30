package com.example.medsync

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.RingtoneManager
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.slider.Slider
import java.util.*

class SettingsActivity : AppCompatActivity() {

    private lateinit var btnAlarmTone: LinearLayout
    private lateinit var tvSelectedTone: TextView
    private lateinit var volumeSlider: Slider
    private lateinit var tvVolumePercent: TextView
    private lateinit var btnLanguage: LinearLayout
    private lateinit var tvSelectedLanguage: TextView

    private lateinit var prefs: android.content.SharedPreferences

    private val alarmTones = listOf(
        AlarmTone("Gentle Chime", "tone_1", "Soft, pleasant chime"),
        AlarmTone("Rising Sun", "tone_2", "Gradually increasing melody"),
        AlarmTone("Peaceful Bell", "tone_3", "Calm bell sound"),
        AlarmTone("Morning Birds", "tone_4", "Nature-inspired wake up"),
        AlarmTone("Classic Beep", "tone_5", "Traditional alarm sound")
    )

    private val languages = listOf(
        Language("English", "en"),
        Language("हिंदी (Hindi)", "hi"),
        Language("ଓଡ଼ିଆ (Odia)", "or"),
        Language("বাংলা (Bengali)", "bn"),
        Language("తెలుగు (Telugu)", "te")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize prefs FIRST
        prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)

        setContentView(R.layout.activity_settings)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Settings"

        initializeViews()
        loadSettings()
        setupListeners()
    }

    override fun attachBaseContext(newBase: Context) {
        val languageCode = newBase.getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
            .getString("language", "en") ?: "en"
        super.attachBaseContext(LocaleHelper.setLocale(newBase, languageCode))
    }

    private fun applySavedLanguage() {
        val savedLangCode = prefs.getString("language", "en") ?: "en"
        LocaleHelper.setLocale(this, savedLangCode)
    }

    private fun initializeViews() {
        btnAlarmTone = findViewById(R.id.btnAlarmTone)
        tvSelectedTone = findViewById(R.id.tvSelectedTone)
        volumeSlider = findViewById(R.id.volumeSlider)
        tvVolumePercent = findViewById(R.id.tvVolumePercent)
        btnLanguage = findViewById(R.id.btnLanguage)
        tvSelectedLanguage = findViewById(R.id.tvSelectedLanguage)
    }

    private fun loadSettings() {
        // Load alarm tone
        val savedToneId = prefs.getString("alarm_tone", "tone_1") ?: "tone_1"
        val savedTone = alarmTones.find { it.id == savedToneId } ?: alarmTones[0]
        tvSelectedTone.text = savedTone.name

        // Load buzzer volume (controls ALL sounds)
        val savedVolume = prefs.getInt("buzzer_volume", 80)
        volumeSlider.value = savedVolume.toFloat()
        tvVolumePercent.text = "$savedVolume%"

        // Load language
        val savedLangCode = prefs.getString("language", "en") ?: "en"
        val savedLang = languages.find { it.code == savedLangCode } ?: languages[0]
        tvSelectedLanguage.text = savedLang.name
    }

    private fun setupListeners() {
        // Alarm Tone Selection
        btnAlarmTone.setOnClickListener {
            showAlarmToneDialog()
        }

        // Buzzer Volume Slider
        volumeSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val volume = value.toInt()
                tvVolumePercent.text = "$volume%"
                prefs.edit().putInt("buzzer_volume", volume).apply()

                // Send to ESP32 - affects ALL buzzer sounds
                sendVolumeToESP32(volume)
            }
        }

        // Language Selection
        btnLanguage.setOnClickListener {
            showLanguageDialog()
        }
    }

    private fun showAlarmToneDialog() {
        val toneNames = alarmTones.map { "${it.name}\n${it.description}" }.toTypedArray()
        val currentToneId = prefs.getString("alarm_tone", "tone_1")
        val currentIndex = alarmTones.indexOfFirst { it.id == currentToneId }.takeIf { it >= 0 } ?: 0

        AlertDialog.Builder(this)
            .setTitle("🔔 Select Alarm Tone")
            .setSingleChoiceItems(toneNames, currentIndex) { dialog, which ->
                val selectedTone = alarmTones[which]

                // Save
                prefs.edit().putString("alarm_tone", selectedTone.id).apply()
                tvSelectedTone.text = selectedTone.name

                // Send to ESP32
                sendToneToESP32(selectedTone.id)

                // Play preview
                playTonePreview()

                dialog.dismiss()
                Toast.makeText(this, "✓ ${selectedTone.name} selected", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLanguageDialog() {
        val langNames = languages.map { it.name }.toTypedArray()
        val currentLangCode = prefs.getString("language", "en")
        val currentIndex = languages.indexOfFirst { it.code == currentLangCode }.takeIf { it >= 0 } ?: 0

        AlertDialog.Builder(this)
            .setTitle("🌐 Select Language")
            .setSingleChoiceItems(langNames, currentIndex) { dialog, which ->
                val selectedLang = languages[which]

                // Save selection
                prefs.edit().putString("language", selectedLang.code).apply()

                dialog.dismiss()

                // Just recreate this activity - doesn't kill BLE
                recreate()

                Toast.makeText(this, "✓ Language changed", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun playTonePreview() {
        try {
            val notification = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(applicationContext, notification)
            ringtone.play()

            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                ringtone.stop()
            }, 1000)
        } catch (e: Exception) {
            // Ignore
        }
    }

    private fun sendToneToESP32(toneId: String) {
        val intent = Intent("com.example.medsync.SEND_BLE_COMMAND")
        intent.putExtra("command", "SET_TONE:$toneId")
        sendBroadcast(intent)
    }

    private fun sendVolumeToESP32(volume: Int) {
        val intent = Intent("com.example.medsync.SEND_BLE_COMMAND")
        intent.putExtra("command", "SET_VOLUME:$volume")
        sendBroadcast(intent)
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }
}

data class AlarmTone(
    val name: String,
    val id: String,
    val description: String
)

data class Language(
    val name: String,
    val code: String
)