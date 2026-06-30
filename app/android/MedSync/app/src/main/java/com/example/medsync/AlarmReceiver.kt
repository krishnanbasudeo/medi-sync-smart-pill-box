package com.example.medsync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "medisync_alarms"
        const val TAG = "AlarmReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val compartmentId = intent.getIntExtra("compartment_id", -1)
        val pillName      = intent.getStringExtra("pill_name") ?: "Your pill"
        val pillCount     = intent.getStringExtra("pill_count") ?: ""

        Log.d(TAG, "⏰ Alarm fired! Compartment: $compartmentId | Pill: $pillName")

        if (compartmentId == -1) {
            Log.e(TAG, "❌ Invalid compartment ID")
            return
        }

        // Show notification
        showNotification(context, compartmentId, pillName, pillCount)

        // Vibrate
        vibrate(context)

        // Reschedule for tomorrow (daily repeat)
        rescheduleAlarm(context, compartmentId, pillName, pillCount)
    }

    // ==================== NOTIFICATION ====================

    private fun showNotification(
        context: Context,
        compartmentId: Int,
        pillName: String,
        pillCount: String
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create channel (safe to call repeatedly — Android ignores duplicates)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Medication Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for medication times"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500)
                setSound(soundUri, audioAttributes)
            }
            notificationManager.createNotificationChannel(channel)
        }

        // Tap notification → open MainActivity
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            compartmentId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title   = "💊 Time to take your pill!"
        val message = if (pillCount.isNotEmpty()) {
            "$pillName — $pillCount pill(s)"
        } else {
            pillName
        }

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "$message\n\nCompartment $compartmentId"
            ))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 500, 250, 500))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        // Use compartmentId as notification ID so each compartment shows its own notification
        notificationManager.notify(compartmentId, notification)

        Log.d(TAG, "✓ Notification shown for compartment $compartmentId")
    }

    // ==================== VIBRATE ====================

    private fun vibrate(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager =
                    context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                val vibrator = vibratorManager.defaultVibrator
                vibrator.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 500, 250, 500, 250, 500),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0, 500, 250, 500, 250, 500),
                            -1
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(longArrayOf(0, 500, 250, 500, 250, 500), -1)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Vibration failed: ${e.message}")
        }
    }

    // ==================== RESCHEDULE FOR TOMORROW ====================

    private fun rescheduleAlarm(
        context: Context,
        compartmentId: Int,
        pillName: String,
        pillCount: String
    ) {
        // Read saved alarm time from SharedPreferences
        val prefs = context.getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        val compartmentsJson = prefs.getString("compartments", null) ?: return

        try {
            val gson = com.google.gson.Gson()
            val type = object : com.google.gson.reflect.TypeToken<MutableList<Compartment>>() {}.type
            val compartments: MutableList<Compartment> = gson.fromJson(compartmentsJson, type)

            val compartment = compartments.find { it.id == compartmentId } ?: return

            if (!compartment.active) {
                Log.d(TAG, "Compartment $compartmentId is inactive, skipping reschedule")
                return
            }

            val alarmManager =
                context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager

            val rescheduleIntent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("compartment_id", compartmentId)
                putExtra("pill_name", pillName)
                putExtra("pill_count", pillCount)
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                compartmentId,
                rescheduleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val calendar = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, compartment.get24Hour())
                set(java.util.Calendar.MINUTE,
                    compartment.time.split(":").getOrNull(1)?.toIntOrNull() ?: 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
                add(java.util.Calendar.DAY_OF_MONTH, 1)  // tomorrow
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    android.app.AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setExact(
                    android.app.AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            }

            Log.d(TAG, "✓ Rescheduled alarm for tomorrow: C$compartmentId at ${compartment.time} ${compartment.period}")

        } catch (e: Exception) {
            Log.e(TAG, "❌ Reschedule failed: ${e.message}")
        }
    }
}