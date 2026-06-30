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
    private lateinit var etBloodGroup: EditText
    private lateinit var etMedicalCondition: EditText
    private lateinit var etEmergency: EditText
    private lateinit var btnSaveProfile: Button
    private lateinit var btnClearProfile: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        etName = findViewById(R.id.etName)
        etAge = findViewById(R.id.etAge)
        etBloodGroup = findViewById(R.id.etBloodGroup)
        etMedicalCondition = findViewById(R.id.etMedicalCondition)
        etEmergency = findViewById(R.id.etEmergency)
        btnSaveProfile = findViewById(R.id.btnSaveProfile)
        btnClearProfile = findViewById(R.id.btnClearProfile)

        loadProfile()

        btnSaveProfile.setOnClickListener { saveProfile() }
        btnClearProfile.setOnClickListener { clearProfile() }
    }

    private fun loadProfile() {
        val prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        etName.setText(prefs.getString("profile_name", ""))
        etAge.setText(prefs.getString("profile_age", ""))
        etBloodGroup.setText(prefs.getString("profile_blood_group", ""))
        etMedicalCondition.setText(prefs.getString("profile_medical_condition", ""))
        etEmergency.setText(prefs.getString("emergency_contact", ""))
    }

    private fun saveProfile() {
        val name = etName.text.toString().trim()
        val age = etAge.text.toString().trim()
        val bloodGroup = etBloodGroup.text.toString().trim()
        val medicalCondition = etMedicalCondition.text.toString().trim()
        val emergency = etEmergency.text.toString().trim()

        if (name.isEmpty() || age.isEmpty() || bloodGroup.isEmpty() ||
            medicalCondition.isEmpty() || emergency.isEmpty()) {
            Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show()
            return
        }

        val prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("profile_name", name)
            putString("profile_age", age)
            putString("profile_blood_group", bloodGroup)
            putString("profile_medical_condition", medicalCondition)
            putString("emergency_contact", emergency)
            apply()
        }

        sendProfileToESP32(name, age, bloodGroup, medicalCondition, emergency)

        Toast.makeText(this, "✓ Profile saved!", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun clearProfile() {
        val prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            remove("profile_name")
            remove("profile_age")
            remove("profile_blood_group")
            remove("profile_medical_condition")
            remove("emergency_contact")
            apply()
        }

        sendClearProfileToESP32()

        etName.text.clear()
        etAge.text.clear()
        etBloodGroup.text.clear()
        etMedicalCondition.text.clear()
        etEmergency.text.clear()

        Toast.makeText(this, "Profile cleared", Toast.LENGTH_SHORT).show()
    }

    private fun sendProfileToESP32(name: String, age: String, bloodGroup: String,
                                   medicalCondition: String, emergency: String) {
        val intent = android.content.Intent("com.example.medsync.SEND_BLE_COMMAND")
        intent.putExtra("command", "SET_PROFILE:$name,$age,$bloodGroup,$medicalCondition,$emergency")
        sendBroadcast(intent)
    }

    private fun sendClearProfileToESP32() {
        val intent = android.content.Intent("com.example.medsync.SEND_BLE_COMMAND")
        intent.putExtra("command", "CLEAR_PROFILE")
        sendBroadcast(intent)
    }
}
