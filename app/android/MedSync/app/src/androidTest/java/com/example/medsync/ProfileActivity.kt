package com.example.medsync

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class ProfileActivity : AppCompatActivity() {

    private lateinit var etName: EditText
    private lateinit var etAge: EditText
    private lateinit var etPhone: EditText
    private lateinit var etEmergency: EditText
    private lateinit var btnSaveProfile: Button
    private lateinit var btnClearProfile: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        // Initialize views
        etName = findViewById(R.id.etName)
        etAge = findViewById(R.id.etAge)
        etPhone = findViewById(R.id.etPhone)
        etEmergency = findViewById(R.id.etEmergency)
        btnSaveProfile = findViewById(R.id.btnSaveProfile)
        btnClearProfile = findViewById(R.id.btnClearProfile)

        // Load existing profile
        loadProfile()

        // Save button
        btnSaveProfile.setOnClickListener {
            saveProfile()
        }

        // Clear button
        btnClearProfile.setOnClickListener {
            clearProfile()
        }
    }

    private fun loadProfile() {
        val prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        etName.setText(prefs.getString("profile_name", ""))
        etAge.setText(prefs.getString("profile_age", ""))
        etPhone.setText(prefs.getString("profile_phone", ""))
        etEmergency.setText(prefs.getString("emergency_contact", ""))
    }

    private fun saveProfile() {
        val name = etName.text.toString().trim()
        val age = etAge.text.toString().trim()
        val phone = etPhone.text.toString().trim()
        val emergency = etEmergency.text.toString().trim()

        if (name.isEmpty() || age.isEmpty() || phone.isEmpty() || emergency.isEmpty()) {
            Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show()
            return
        }

        // Save to preferences
        val prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("profile_name", name)
            putString("profile_age", age)
            putString("profile_phone", phone)
            putString("emergency_contact", emergency)
            apply()
        }

        // Send to ESP32 via BLE
        sendProfileToESP32(name, age, phone, emergency)

        Toast.makeText(this, "✓ Profile saved!", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun clearProfile() {
        // Clear from preferences
        val prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            remove("profile_name")
            remove("profile_age")
            remove("profile_phone")
            remove("emergency_contact")
            apply()
        }

        // Clear from ESP32
        sendClearProfileToESP32()

        // Clear UI
        etName.text.clear()
        etAge.text.clear()
        etPhone.text.clear()
        etEmergency.text.clear()

        Toast.makeText(this, "Profile cleared", Toast.LENGTH_SHORT).show()
    }

    private fun sendProfileToESP32(name: String, age: String, phone: String, emergency: String) {
        // Get BLE connection from MainActivity
        // We need to send command: SET_PROFILE:name,age,phone,emergency

        // Broadcast intent to MainActivity to send BLE command
        val intent = android.content.Intent("com.example.medsync.SEND_BLE_COMMAND")
        intent.putExtra("command", "SET_PROFILE:$name,$age,$phone,$emergency")
        sendBroadcast(intent)
    }

    private fun sendClearProfileToESP32() {
        val intent = android.content.Intent("com.example.medsync.SEND_BLE_COMMAND")
        intent.putExtra("command", "CLEAR_PROFILE")
        sendBroadcast(intent)
    }
}