package com.example.medsync

import android.content.Context
import androidx.appcompat.app.AppCompatActivity

open class BaseActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        val languageCode = newBase
            .getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
            .getString("language", "en") ?: "en"

        super.attachBaseContext(LocaleHelper.setLocale(newBase, languageCode))
    }
}