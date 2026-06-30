package com.example.medsync

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.*

class HistoryLogsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: HistoryLogsAdapter
    private lateinit var historyLogs: MutableList<HistoryLog>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history_logs)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "History Logs"

        loadHistoryLogs()

        recyclerView = findViewById(R.id.recyclerViewHistory)
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = HistoryLogsAdapter(historyLogs)
        recyclerView.adapter = adapter
    }

    private fun loadHistoryLogs() {
        val prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        val gson = Gson()
        val historyJson = prefs.getString("history_logs", null)

        historyLogs = if (historyJson != null) {
            val type = object : TypeToken<MutableList<HistoryLog>>() {}.type
            gson.fromJson(historyJson, type)
        } else {
            mutableListOf()
        }

        historyLogs.sortByDescending { it.timestamp }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }
}

class HistoryLogsAdapter(private val logs: List<HistoryLog>) : RecyclerView.Adapter<HistoryLogsAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val iconView: ImageView = view.findViewById(R.id.logIcon)
        val typeView: TextView = view.findViewById(R.id.logType)
        val detailsView: TextView = view.findViewById(R.id.logDetails)
        val timestampView: TextView = view.findViewById(R.id.logTimestamp)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history_log, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val log = logs[position]
        val context = holder.itemView.context

        when (log.type) {
            "pill_taken" -> {
                holder.iconView.setImageResource(android.R.drawable.checkbox_on_background)
                holder.iconView.setColorFilter(context.getColor(R.color.green))
                holder.typeView.text = "Pill Taken"
                holder.typeView.setTextColor(context.getColor(R.color.green))
            }
            "pill_missed" -> {
                holder.iconView.setImageResource(android.R.drawable.ic_dialog_alert)
                holder.iconView.setColorFilter(context.getColor(R.color.red))
                holder.typeView.text = "Pill Missed"
                holder.typeView.setTextColor(context.getColor(R.color.red))
            }
            "alarm_set" -> {
                holder.iconView.setImageResource(android.R.drawable.ic_lock_idle_alarm)
                holder.iconView.setColorFilter(context.getColor(R.color.blue))
                holder.typeView.text = "Alarm Set"
                holder.typeView.setTextColor(context.getColor(R.color.blue))
            }
            "box_opened" -> {
                holder.iconView.setImageResource(android.R.drawable.ic_menu_upload)
                holder.iconView.setColorFilter(context.getColor(R.color.orange))
                holder.typeView.text = "Box Opened"
                holder.typeView.setTextColor(context.getColor(R.color.orange))
            }
            "box_closed" -> {
                holder.iconView.setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                holder.iconView.setColorFilter(context.getColor(R.color.gray))
                holder.typeView.text = "Box Closed"
                holder.typeView.setTextColor(context.getColor(R.color.gray))
            }
            "connected" -> {
                holder.iconView.setImageResource(android.R.drawable.stat_sys_data_bluetooth)
                holder.iconView.setColorFilter(context.getColor(R.color.green))
                holder.typeView.text = "Connected"
                holder.typeView.setTextColor(context.getColor(R.color.green))
            }
            "disconnected" -> {
                holder.iconView.setImageResource(android.R.drawable.stat_sys_data_bluetooth)
                holder.iconView.setColorFilter(context.getColor(R.color.gray))
                holder.typeView.text = "Disconnected"
                holder.typeView.setTextColor(context.getColor(R.color.gray))
            }
            "power_off_missed" -> {
                holder.iconView.setImageResource(android.R.drawable.ic_delete)
                holder.iconView.setColorFilter(context.getColor(R.color.red))
                holder.typeView.text = "Power Off - Missed"
                holder.typeView.setTextColor(context.getColor(R.color.red))
            }
            else -> {
                holder.iconView.setImageResource(android.R.drawable.ic_dialog_info)
                holder.iconView.setColorFilter(context.getColor(R.color.gray))
                holder.typeView.text = log.type
                holder.typeView.setTextColor(context.getColor(R.color.gray))
            }
        }

        holder.detailsView.text = log.details

        val dateFormat = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
        holder.timestampView.text = dateFormat.format(Date(log.timestamp))
    }

    override fun getItemCount() = logs.size
}