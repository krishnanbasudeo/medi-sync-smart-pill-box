package com.example.medsync

import android.Manifest
import android.app.*
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.firebase.database.DatabaseReference          // ← ADDED
import com.google.firebase.database.FirebaseDatabase          // ← ADDED
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.*

data class Compartment(
    val id: Int,
    var pillName: String = "",
    var pillCount: String = "",
    var condition: String = "",
    var time: String = "",
    var period: String = "AM",
    var active: Boolean = false
) {
    fun getTimeCategory(): String {
        if (!active || time.isEmpty()) return "Compartment $id"
        val hour = time.split(":")[0].toIntOrNull() ?: 0
        val adjustedHour = if (period == "PM" && hour != 12) hour + 12
        else if (period == "AM" && hour == 12) 0
        else hour
        return when (adjustedHour) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..20 -> "Evening"
            else -> "Night"
        }
    }

    fun get24Hour(): Int {
        val hour = time.split(":")[0].toIntOrNull() ?: 0
        return if (period == "PM" && hour != 12) hour + 12
        else if (period == "AM" && hour == 12) 0
        else hour
    }
}

data class HistoryLog(
    val timestamp: Long,
    val type: String,
    val details: String
)

class MainActivity : AppCompatActivity() {

    // ===== Firebase Cloud =====                              // ← ADDED
    private lateinit var firebaseRef: DatabaseReference       // ← ADDED
    private lateinit var deviceId: String                     // ← ADDED

    // UI Components
    private lateinit var btnProfile: FrameLayout
    private lateinit var btnAiAssistant: LinearLayout
    private lateinit var btnConnect: LinearLayout
    private lateinit var btnFindPillBox: LinearLayout
    private lateinit var btnHistoryLogs: LinearLayout
    private lateinit var btnScanPills: LinearLayout
    private lateinit var btnSettings: LinearLayout

    // Compartment Buttons
    private lateinit var btnCompartment1: LinearLayout
    private lateinit var btnCompartment2: LinearLayout
    private lateinit var btnCompartment3: LinearLayout
    private lateinit var btnCompartment4: LinearLayout

    // Connection Status UI Elements
    private lateinit var statusIndicator: View
    private lateinit var statusText: TextView
    private lateinit var deviceIdText: TextView
    private lateinit var syncButton: TextView
    private lateinit var connectionStatusLayout: LinearLayout

    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothGatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var notifyCharacteristic: BluetoothGattCharacteristic? = null
    private var isConnected = false
    private var isScanning = false
    private var isSyncing = false
    private val REQUEST_BLE_PERMISSIONS = 1001
    private val REQUEST_SMS_PERMISSION = 1002
    private val NOTIFICATION_CHANNEL_ID = "medisync_alarms"

    private val SERVICE_UUID = UUID.fromString("00001234-0000-1000-8000-00805f9b34fb")
    private val CHAR_UUID = UUID.fromString("0000ABCD-0000-1000-8000-00805f9b34fb")

    private lateinit var prefs: SharedPreferences
    private lateinit var compartments: MutableList<Compartment>
    private lateinit var historyLogs: MutableList<HistoryLog>

    private val TAG = "MediSync"
    private var scanHandler: Handler? = null
    private var scanRunnable: Runnable? = null
    private var foundDevice: BluetoothDevice? = null
    private var deviceAddress: String = ""

    // BroadcastReceiver for profile updates
    private val bleCommandReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: android.content.Intent?) {
            if (intent?.action == "com.example.medsync.SEND_BLE_COMMAND") {
                val command = intent.getStringExtra("command")
                if (command != null) {
                    sendBleCommand(command)
                    Log.d(TAG, "Sent BLE command from broadcast: $command")
                }
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val languageCode = newBase.getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
            .getString("language", "en") ?: "en"
        super.attachBaseContext(LocaleHelper.setLocale(newBase, languageCode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)

        // ===== Initialize Firebase =====                                          // ← ADDED
        deviceId = prefs.getString("cloud_device_id", "pillbox_001") ?: "pillbox_001"  // ← ADDED
        firebaseRef = FirebaseDatabase.getInstance()                                // ← ADDED
            .getReference("devices")                                                // ← ADDED
            .child(deviceId)                                                        // ← ADDED

        loadData()
        createNotificationChannel()

        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter

        initializeViews()
        setupClickListeners()
        updateCompartmentButtons()

        updateConnectionStatus(false, "")

        // Register broadcast receiver for profile updates
        val filter = android.content.IntentFilter("com.example.medsync.SEND_BLE_COMMAND")
        registerReceiver(bleCommandReceiver, filter)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Medication Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for medication times"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500)
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun initializeViews() {
        btnProfile = findViewById(R.id.btnProfile)
        btnAiAssistant = findViewById(R.id.btnAiAssistant)
        btnConnect = findViewById(R.id.btnConnect)
        btnFindPillBox = findViewById(R.id.btnFindPillBox)
        btnHistoryLogs = findViewById(R.id.btnHistoryLogs)
        btnScanPills = findViewById(R.id.btnScanPills)
        btnSettings = findViewById(R.id.btnSettings)

        // Compartment buttons - update activity_main.xml to add these IDs
        btnCompartment1 = findViewById(R.id.btnCompartment1)
        btnCompartment2 = findViewById(R.id.btnCompartment2)
        btnCompartment3 = findViewById(R.id.btnCompartment3)
        btnCompartment4 = findViewById(R.id.btnCompartment4)

        connectionStatusLayout = findViewById(R.id.connectionStatusLayout)
        statusIndicator = findViewById(R.id.statusIndicator)
        statusText = findViewById(R.id.statusText)
        deviceIdText = findViewById(R.id.deviceIdText)
        syncButton = findViewById(R.id.syncButton)
    }

    private fun setupClickListeners() {
        btnProfile.setOnClickListener {
            val intent = Intent(this, ProfileActivity::class.java)
            startActivity(intent)
        }

        btnAiAssistant.setOnClickListener {
            val intent = Intent(this, AiAssistantActivity::class.java)
            startActivity(intent)
        }

        btnConnect.setOnClickListener {
            if (isConnected) {
                disconnectBle()
            } else {
                startBleScan()
            }
        }

        btnConnect.setOnLongClickListener {
            showDebugInfo()
            true
        }

        btnFindPillBox.setOnClickListener {
            findPillBox()
        }

        btnHistoryLogs.setOnClickListener {
            val intent = Intent(this, HistoryLogsActivity::class.java)
            startActivity(intent)
        }

        btnScanPills.setOnClickListener {
            val intent = Intent(this, ScanPillsActivity::class.java)
            startActivity(intent)
        }

        btnSettings.setOnClickListener {
            val intent = Intent(this, SettingsActivity::class.java)
            startActivity(intent)
        }

        syncButton.setOnClickListener {
            handleSyncClick()
        }

        connectionStatusLayout.setOnClickListener {
            if (isConnected) {
                showConnectionDetails()
            } else {
                Toast.makeText(this, "Tap Connect button to pair", Toast.LENGTH_SHORT).show()
            }
        }

        // Each button opens dialog for its specific compartment
        btnCompartment1.setOnClickListener { showAlarmDialog(compartments[0]) }
        btnCompartment2.setOnClickListener { showAlarmDialog(compartments[1]) }
        btnCompartment3.setOnClickListener { showAlarmDialog(compartments[2]) }
        btnCompartment4.setOnClickListener { showAlarmDialog(compartments[3]) }
    }

    // ==================== ALARM FUNCTIONS ====================

    private fun showAlarmDialog(compartment: Compartment) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_compartment, null)

        val etPillName = dialogView.findViewById<EditText>(R.id.etPillName)
        val etPillCount = dialogView.findViewById<EditText>(R.id.etPillCount)
        val etCondition = dialogView.findViewById<EditText>(R.id.etCondition)
        val etTime = dialogView.findViewById<EditText>(R.id.etTime)
        val rgPeriod = dialogView.findViewById<RadioGroup>(R.id.rgPeriod)
        val rbAM = dialogView.findViewById<RadioButton>(R.id.rbAM)
        val rbPM = dialogView.findViewById<RadioButton>(R.id.rbPM)
        val btnSave = dialogView.findViewById<Button>(R.id.btnSave)
        val btnClear = dialogView.findViewById<Button>(R.id.btnClear)

        // Pre-fill if compartment has data
        if (compartment.active) {
            etPillName.setText(compartment.pillName)
            etPillCount.setText(compartment.pillCount)
            etCondition.setText(compartment.condition)
            etTime.setText(compartment.time)
            if (compartment.period == "PM") rbPM.isChecked = true else rbAM.isChecked = true
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Set Alarm - Compartment ${compartment.id}")
            .setView(dialogView)
            .setCancelable(true)
            .create()

        btnClear.setOnClickListener {
            // Clear from app memory immediately
            compartment.active = false
            compartment.pillName = ""
            compartment.pillCount = ""
            compartment.condition = ""
            compartment.time = ""
            compartment.period = "AM"

            // Cancel Android alarm
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val cancelIntent = Intent(this, AlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                this,
                compartment.id,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)

            // Save cleared state
            saveData()

            // Send to ESP32 - clears OLED reminders
            sendBleCommand("CLEAR_ALARM:${compartment.id}")

            // ===== Remove alarm from Firebase cloud =====  // ← ADDED
            firebaseRef                                       // ← ADDED
                .child("alarms")                              // ← ADDED
                .child("compartment_${compartment.id}")       // ← ADDED
                .removeValue()                                // ← ADDED
                .addOnSuccessListener {                        // ← ADDED
                    Log.d(TAG, "✓ Alarm cleared from CLOUD: compartment_${compartment.id}") // ← ADDED
                }                                             // ← ADDED
                .addOnFailureListener { e ->                  // ← ADDED
                    Log.e(TAG, "❌ Cloud clear failed: ${e.message}") // ← ADDED
                }                                             // ← ADDED

            // Update buttons
            updateCompartmentButtons()

            Toast.makeText(this, "Cleared!", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val pillName = etPillName.text.toString().trim()
            val pillCount = etPillCount.text.toString().trim()
            val condition = etCondition.text.toString().trim()
            val timeStr = etTime.text.toString().trim()
            val period = if (rbPM.isChecked) "PM" else "AM"

            // Validation
            if (pillName.isEmpty() || pillCount.isEmpty() || timeStr.isEmpty()) {
                Toast.makeText(this, "Please fill pill name, count, and time", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Validate time format HH:MM
            val timeParts = timeStr.split(":")
            if (timeParts.size != 2) {
                Toast.makeText(this, "Invalid time format. Use HH:MM", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val hour = timeParts[0].toIntOrNull()
            val minute = timeParts[1].toIntOrNull()

            if (hour == null || minute == null || hour < 1 || hour > 12 || minute < 0 || minute > 59) {
                Toast.makeText(this, "Invalid time. Hour: 1-12, Minute: 0-59", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Update compartment
            compartment.pillName = pillName
            compartment.pillCount = pillCount
            compartment.condition = condition
            compartment.time = String.format("%02d:%02d", hour, minute)
            compartment.period = period
            compartment.active = true

            saveData()
            updateCompartmentButtons()  // Update all buttons
            scheduleAlarm(compartment)
            sendAlarmToESP32(compartment)
            sendAlarmToCloud(compartment)   // ← ADDED

            dialog.dismiss()

            val timeCategory = compartment.getTimeCategory()
            Toast.makeText(this, "✓ Alarm saved! ($timeCategory)", Toast.LENGTH_SHORT).show()
        }

        dialog.show()
    }

    private fun scheduleAlarm(compartment: Compartment) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(this, AlarmReceiver::class.java).apply {
            putExtra("compartment_id", compartment.id)
            putExtra("pill_name", compartment.pillName)
            putExtra("pill_count", compartment.pillCount)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            this,
            compartment.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance().apply {
            val hour24 = compartment.get24Hour()
            val minute = compartment.time.split(":")[1].toInt()

            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            if (before(Calendar.getInstance())) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        } else {
            alarmManager.setExact(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        }

        Log.d(TAG, "✓ Alarm scheduled: C${compartment.id} at ${compartment.time} ${compartment.period}")
    }

    private fun sendAlarmToESP32(compartment: Compartment) {
        if (!isConnected) {
            Log.w(TAG, "Not connected, alarm will sync when connected")
            return
        }

        val hour24 = compartment.get24Hour()
        val minute = compartment.time.split(":")[1].toInt()

        val command = "SET_ALARM:${compartment.id},$hour24,$minute,${compartment.pillName},${compartment.pillCount},true"
        sendBleCommand(command)

        Log.d(TAG, "✓ Sent alarm to ESP32: $command")
    }

    private fun updateCompartmentButtons() {
        updateCompartmentButton(btnCompartment1, compartments[0])
        updateCompartmentButton(btnCompartment2, compartments[1])
        updateCompartmentButton(btnCompartment3, compartments[2])
        updateCompartmentButton(btnCompartment4, compartments[3])
    }

    private fun updateCompartmentButton(button: LinearLayout, compartment: Compartment) {
        // Child 0 = FrameLayout (icon)
        // Child 1 = First TextView (title)
        // Child 2 = Second TextView (info line 1)
        // Child 3 = Third TextView (info line 2)
        val titleView = button.getChildAt(1) as? TextView
        val line1View = button.getChildAt(2) as? TextView
        val line2View = button.getChildAt(3) as? TextView

        if (compartment.active) {
            // After saving - show full details
            // Line 1: Pill Name
            titleView?.text = compartment.pillName

            // Line 2: Pill Count
            line1View?.text = "${compartment.pillCount} pills"

            // Line 3: Time Category + Actual Time
            val timeCategory = compartment.getTimeCategory()
            line2View?.text = "$timeCategory • ${compartment.time} ${compartment.period}"
        } else {
            // Initially - show only compartment name
            titleView?.text = "Compartment ${compartment.id}"
            line1View?.text = ""
            line2View?.text = ""
        }
    }

    // ==================== EXISTING CODE (NO CHANGES) ====================

    private fun handleSyncClick() {
        if (!isConnected) {
            Toast.makeText(this, "Connect to PillBox first", Toast.LENGTH_SHORT).show()
            return
        }

        if (isSyncing) {
            return
        }

        syncWithDevice()
    }

    private fun syncWithDevice() {
        isSyncing = true
        animateSyncButton()

        sendBleCommand("REQUEST_SYNC")
        syncTimeWithDevice()

        // Sync active alarms
        compartments.filter { it.active }.forEach { sendAlarmToESP32(it) }

        // Sync cleared alarms - send CLEAR for inactive ones
        compartments.filter { !it.active }.forEach {
            sendBleCommand("CLEAR_ALARM:${it.id}")
        }

        Handler(Looper.getMainLooper()).postDelayed({
            isSyncing = false
        }, 3000)
    }

    private fun animateSyncButton() {
        syncButton.animate()
            .rotationBy(360f)
            .setDuration(1000)
            .start()
    }

    private fun showConnectionDetails() {
        val details = """
            Status: Connected
            Device: SmartPillBox
            Address: $deviceAddress
            Signal: Strong
            Last Sync: Just now
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Connection Details")
            .setMessage(details)
            .setPositiveButton("OK", null)
            .setNegativeButton("Disconnect") { _, _ ->
                disconnectBle()
            }
            .show()
    }

    private fun updateConnectionStatus(connected: Boolean, address: String) {
        isConnected = connected
        deviceAddress = address

        runOnUiThread {
            if (connected) {
                statusIndicator.setBackgroundResource(R.drawable.bg_green_circle)
                statusText.text = "Connected"
                statusText.setTextColor(ContextCompat.getColor(this, android.R.color.black))
                deviceIdText.text = "PillBox #${address.takeLast(5)}"
                connectionStatusLayout.setBackgroundResource(R.drawable.bg_light_green)
                syncButton.visibility = View.VISIBLE

                val btnConnectText = btnConnect.findViewById<TextView>(R.id.btnConnectText)
                btnConnectText?.text = "🔴 Disconnect"

            } else {
                statusIndicator.setBackgroundResource(R.drawable.bg_red_circle)
                statusText.text = "Disconnected"
                statusText.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))
                deviceIdText.text = "No device"
                connectionStatusLayout.setBackgroundResource(R.drawable.bg_light_gray)
                syncButton.visibility = View.GONE

                val btnConnectText = btnConnect.findViewById<TextView>(R.id.btnConnectText)
                btnConnectText?.text = "🔵 Connect"
            }
        }
    }

    private fun loadData() {
        val gson = Gson()

        val compartmentsJson = prefs.getString("compartments", null)
        compartments = if (compartmentsJson != null) {
            val type = object : TypeToken<MutableList<Compartment>>() {}.type
            gson.fromJson(compartmentsJson, type)
        } else {
            mutableListOf(
                Compartment(1), Compartment(2), Compartment(3), Compartment(4)
            )
        }

        val historyJson = prefs.getString("history_logs", null)
        historyLogs = if (historyJson != null) {
            val type = object : TypeToken<MutableList<HistoryLog>>() {}.type
            gson.fromJson(historyJson, type)
        } else {
            mutableListOf()
        }
    }

    private fun saveData() {
        val gson = Gson()
        prefs.edit().apply {
            putString("compartments", gson.toJson(compartments))
            putString("history_logs", gson.toJson(historyLogs))
            apply()
        }
    }

    private fun showDebugInfo() {
        val info = """
            Bluetooth: ${bluetoothAdapter?.isEnabled}
            Connected: $isConnected
            
            Compartment 1: ${if (compartments[0].active) "${compartments[0].pillName} ${compartments[0].time}${compartments[0].period}" else "Not set"}
            Compartment 2: ${if (compartments[1].active) "${compartments[1].pillName} ${compartments[1].time}${compartments[1].period}" else "Not set"}
            Compartment 3: ${if (compartments[2].active) "${compartments[2].pillName} ${compartments[2].time}${compartments[2].period}" else "Not set"}
            Compartment 4: ${if (compartments[3].active) "${compartments[3].pillName} ${compartments[3].time}${compartments[3].period}" else "Not set"}
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Debug Info")
            .setMessage(info)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    private fun startBleScan() {
        if (isScanning) return
        if (!checkPermissions()) {
            requestBlePermissions()
            return
        }
        if (bluetoothAdapter == null || !bluetoothAdapter!!.isEnabled) {
            Toast.makeText(this, "❌ Enable Bluetooth", Toast.LENGTH_LONG).show()
            return
        }
        if (!isLocationEnabled()) {
            Toast.makeText(this, "❌ Enable Location/GPS", Toast.LENGTH_LONG).show()
            return
        }

        isScanning = true
        foundDevice = null

        val scanSettings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            isScanning = false
            Toast.makeText(this, "❌ BLE not available", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            scanner.startScan(null, scanSettings, leScanCallback)
            scanHandler = Handler(Looper.getMainLooper())
            scanRunnable = Runnable {
                stopBleScan()
                if (foundDevice == null) {
                    Toast.makeText(this, "❌ Device not found", Toast.LENGTH_LONG).show()
                }
            }
            scanHandler?.postDelayed(scanRunnable!!, 30000)
        } catch (e: SecurityException) {
            isScanning = false
        }
    }

    private fun stopBleScan() {
        if (!isScanning) return
        isScanning = false
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(leScanCallback)
            scanHandler?.removeCallbacks(scanRunnable!!)
        } catch (e: SecurityException) {}
    }

    private val leScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            if (ActivityCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            ) return

            val deviceName = device.name ?: result.scanRecord?.deviceName
            val serviceUuids = result.scanRecord?.serviceUuids

            val matches = deviceName == "SmartPillBox" ||
                    deviceName == "MediSync_PillBox" ||
                    serviceUuids?.any { it.uuid.toString().equals(SERVICE_UUID.toString(), ignoreCase = true) } == true

            if (matches) {
                foundDevice = device
                stopBleScan()
                Handler(Looper.getMainLooper()).postDelayed({
                    connectToDevice(device)
                }, 500)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
        }
    }

    private fun connectToDevice(device: BluetoothDevice) {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) return

        bluetoothGatt?.close()
        bluetoothGatt = null
        bluetoothGatt = device.connectGatt(this, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                if (ActivityCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ) return

                runOnUiThread {
                    updateConnectionStatus(true, gatt.device.address)
                    addHistoryLog("connected", "Connected")
                    Toast.makeText(this@MainActivity, "✅ Connected", Toast.LENGTH_SHORT).show()
                }

                Handler(Looper.getMainLooper()).postDelayed({
                    if (ActivityCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.BLUETOOTH_CONNECT
                        ) == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    ) {
                        gatt.discoverServices()
                    }
                }, 600)

            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                runOnUiThread {
                    updateConnectionStatus(false, "")
                    addHistoryLog("disconnected", "Disconnected")
                    Toast.makeText(this@MainActivity, "Disconnected", Toast.LENGTH_SHORT).show()
                }
                bluetoothGatt?.close()
                bluetoothGatt = null
                writeCharacteristic = null
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(SERVICE_UUID) ?: return
                writeCharacteristic = service.getCharacteristic(CHAR_UUID) ?: return
                notifyCharacteristic = writeCharacteristic

                if (ActivityCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ) return

                gatt.requestMtu(512)
                notifyCharacteristic?.let { char ->
                    gatt.setCharacteristicNotification(char, true)
                    val descriptor = char.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                    if (descriptor != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            gatt.writeDescriptor(descriptor)
                        }
                    }
                }

                runOnUiThread {
                    Handler(Looper.getMainLooper()).postDelayed({
                        syncTimeWithDevice()
                        Handler(Looper.getMainLooper()).postDelayed({
                            syncWithDevice()
                        }, 500)
                    }, 1000)
                }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                characteristic.value?.let { String(it) } ?: ""
            } else {
                @Suppress("DEPRECATION")
                characteristic.value?.let { String(it) } ?: ""
            }
            runOnUiThread { handleIncomingData(data) }
        }
    }

    private fun handleIncomingData(data: String) {
        val parts = data.split(":")
        if (parts.size < 2) return

        when (parts[0]) {
            "BOX_OPENED" -> addHistoryLog("box_opened", "Box opened")
            "BOX_CLOSED" -> addHistoryLog("box_closed", "Box closed")
            "PILL_TAKEN" -> {
                val id = parts[1].toIntOrNull() ?: return
                val comp = compartments.find { it.id == id }
                addHistoryLog("pill_taken", "Taken: ${comp?.pillName ?: "Unknown"}")
            }
            "PILL_MISSED" -> {
                val id = parts[1].toIntOrNull() ?: return
                val comp = compartments.find { it.id == id }
                addHistoryLog("pill_missed", "Missed: ${comp?.pillName ?: "Unknown"}")
                sendMissedPillSMS(comp)
            }
            "SYNC_DATA" -> {
                val offlineData = parts.getOrNull(1) ?: return
                parseOfflineData(offlineData)
            }
        }
    }

    private fun parseOfflineData(data: String) {
        val entries = data.split(";")
        entries.forEach { entry ->
            val parts = entry.split(",")
            if (parts.size >= 3) {
                val timestamp = parts[0].toLongOrNull() ?: System.currentTimeMillis()
                historyLogs.add(HistoryLog(timestamp, parts[1], parts[2]))
            }
        }
        saveData()
    }

    private fun syncTimeWithDevice() {
        val cal = Calendar.getInstance()
        sendBleCommand("SET_TIME:${cal.get(Calendar.HOUR_OF_DAY)}:${cal.get(Calendar.MINUTE)}:${cal.get(Calendar.SECOND)}")
    }

    private fun findPillBox() {
        if (!isConnected) {
            Toast.makeText(this, "❌ Connect first", Toast.LENGTH_SHORT).show()
            return
        }
        if (writeCharacteristic == null) {
            Toast.makeText(this, "❌ Not ready", Toast.LENGTH_SHORT).show()
            return
        }

        sendBleCommand("FIND_BOX")
        btnFindPillBox.isEnabled = false
        btnFindPillBox.alpha = 0.5f

        Handler(Looper.getMainLooper()).postDelayed({
            btnFindPillBox.isEnabled = true
            btnFindPillBox.alpha = 1.0f
        }, 5500)
    }

    private fun sendBleCommand(command: String): Boolean {
        if (!isConnected || writeCharacteristic == null || bluetoothGatt == null) return false
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) return false

        return try {
            val commandBytes = command.toByteArray(Charsets.UTF_8)
            val writeResult = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                bluetoothGatt?.writeCharacteristic(
                    writeCharacteristic!!,
                    commandBytes,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                )
            } else {
                @Suppress("DEPRECATION")
                writeCharacteristic!!.value = commandBytes
                @Suppress("DEPRECATION")
                writeCharacteristic!!.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                bluetoothGatt?.writeCharacteristic(writeCharacteristic!!)
            }
            writeResult == true
        } catch (e: Exception) {
            false
        }
    }

    private fun disconnectBle() {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) return
        bluetoothGatt?.disconnect()
    }

    private fun addHistoryLog(type: String, details: String) {
        historyLogs.add(0, HistoryLog(System.currentTimeMillis(), type, details))
        if (historyLogs.size > 100) {
            historyLogs = historyLogs.take(100).toMutableList()
        }
        saveData()
    }

    private fun sendMissedPillSMS(compartment: Compartment?) {
        Log.d(TAG, "=== SENDING MISSED PILL SMS ===")
        Log.d(TAG, "Compartment: ${compartment?.pillName}")

        // Check SMS permission
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.SEND_SMS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "❌ SMS permission not granted!")
            Toast.makeText(this, "SMS permission required to send alerts", Toast.LENGTH_LONG).show()
            return
        }

        val emergencyContact = prefs.getString("emergency_contact", null)
        Log.d(TAG, "Emergency contact: $emergencyContact")

        if (emergencyContact.isNullOrEmpty()) {
            Log.e(TAG, "❌ No emergency contact saved!")
            Toast.makeText(this, "Set emergency contact in Profile", Toast.LENGTH_LONG).show()
            return
        }

        if (compartment == null) {
            Log.e(TAG, "❌ Compartment is null!")
            return
        }

        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                this.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }

            val message = "⚠️ PILL MISSED\n${compartment.pillName}\n${compartment.time} ${compartment.period}\n- MediSync"

            smsManager.sendTextMessage(
                emergencyContact,
                null,
                message,
                null,
                null
            )

            Log.d(TAG, "✓ SMS sent to $emergencyContact")
            Toast.makeText(this, "Alert SMS sent", Toast.LENGTH_SHORT).show()

        } catch (e: Exception) {
            Log.e(TAG, "❌ SMS send failed: ${e.message}")
            Toast.makeText(this, "Failed to send SMS: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun checkPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                    ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                    ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else {
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestBlePermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.SEND_SMS
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.SEND_SMS)
        }
        ActivityCompat.requestPermissions(this, perms, REQUEST_BLE_PERMISSIONS)
    }

    override fun onPause() {
        super.onPause()
        // DO NOT disconnect BLE when going to another activity
        // Just stop scanning
        stopBleScan()
    }

    override fun onResume() {
        super.onResume()
        // Update UI when coming back from another activity
        updateCompartmentButtons()
        // If was connected, update status
        if (isConnected) {
            updateConnectionStatus(true, deviceAddress)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopBleScan()

        // Unregister broadcast receiver
        try {
            unregisterReceiver(bleCommandReceiver)
        } catch (e: Exception) {
            Log.e(TAG, "Error unregistering receiver: ${e.message}")
        }

        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        ) {
            bluetoothGatt?.close()
        }
    }

    // ================= FIREBASE CLOUD SYNC =================  // ← ADDED

    private fun sendAlarmToCloud(compartment: Compartment) {                    // ← ADDED
        val hour24 = compartment.get24Hour()                                    // ← ADDED
        val minute = compartment.time.split(":")[1].toInt()                     // ← ADDED

        val alarmData = hashMapOf(                                              // ← ADDED
            "compartmentId" to compartment.id,                                  // ← ADDED
            "pillName"      to compartment.pillName,                            // ← ADDED
            "pillCount"     to compartment.pillCount,                           // ← ADDED
            "condition"     to compartment.condition,                           // ← ADDED
            "hour"          to hour24,                                          // ← ADDED
            "minute"        to minute,                                          // ← ADDED
            "period"        to compartment.period,                              // ← ADDED
            "active"        to compartment.active,                              // ← ADDED
            "timestamp"     to System.currentTimeMillis()                       // ← ADDED
        )                                                                       // ← ADDED

        firebaseRef                                                             // ← ADDED
            .child("alarms")                                                    // ← ADDED
            .child("compartment_${compartment.id}")                             // ← ADDED
            .setValue(alarmData)                                                // ← ADDED
            .addOnSuccessListener {                                              // ← ADDED
                Log.d(TAG, "✓ Alarm synced to CLOUD: compartment_${compartment.id}") // ← ADDED
            }                                                                   // ← ADDED
            .addOnFailureListener { e ->                                        // ← ADDED
                Log.e(TAG, "❌ Cloud sync failed: ${e.message}")                // ← ADDED
            }                                                                   // ← ADDED
    }                                                                           // ← ADDED
}