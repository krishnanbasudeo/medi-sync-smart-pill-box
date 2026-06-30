package com.example.medsync

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.URL

class AiAssistantActivity : AppCompatActivity() {

    private lateinit var recyclerViewPills: RecyclerView
    private lateinit var btnSearch: Button
    private lateinit var resultTextView: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmpty: TextView

    private val selectedPills = mutableListOf<String>()
    private val savedPills = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_assistant)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "AI Medication Assistant"

        recyclerViewPills = findViewById(R.id.recyclerViewPills)
        btnSearch = findViewById(R.id.btnSearch)
        resultTextView = findViewById(R.id.resultTextView)
        progressBar = findViewById(R.id.progressBar)
        tvEmpty = findViewById(R.id.tvEmpty)

        // Load saved pills from compartments
        loadSavedPills()

        if (savedPills.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            recyclerViewPills.visibility = View.GONE
            btnSearch.visibility = View.GONE
        } else {
            tvEmpty.visibility = View.GONE
            recyclerViewPills.visibility = View.VISIBLE
            btnSearch.visibility = View.VISIBLE

            recyclerViewPills.layoutManager = LinearLayoutManager(this)
            val adapter = PillSelectionAdapter(savedPills) { pill, isChecked ->
                if (isChecked) selectedPills.add(pill)
                else selectedPills.remove(pill)
            }
            recyclerViewPills.adapter = adapter
        }

        btnSearch.setOnClickListener {
            if (selectedPills.isEmpty()) {
                Toast.makeText(this, "Please select at least one medication", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            searchMedicationInfo()
        }
    }

    private fun loadSavedPills() {
        val prefs = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
        val json = prefs.getString("compartments", null) ?: return

        val type = object : TypeToken<List<CompartmentData>>() {}.type
        val compartments: List<CompartmentData> = Gson().fromJson(json, type)

        // Get unique pill names from active compartments
        savedPills.addAll(
            compartments
                .filter { it.active && it.pillName.isNotEmpty() }
                .map { it.pillName }
                .distinct()
        )
    }

    private fun searchMedicationInfo() {
        progressBar.visibility = View.VISIBLE
        resultTextView.text = ""
        btnSearch.isEnabled = false

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val results = StringBuilder()

                for (pill in selectedPills) {
                    val info = fetchWikipediaInfo(pill)
                    results.append("━━━━━━━━━━━━━━━━━━━━━━\n")
                    results.append("💊 $pill\n")
                    results.append("━━━━━━━━━━━━━━━━━━━━━━\n\n")
                    results.append(info)
                    results.append("\n\n")
                }

                withContext(Dispatchers.Main) {
                    resultTextView.text = results.toString()
                    progressBar.visibility = View.GONE
                    btnSearch.isEnabled = true
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    resultTextView.text = "Error fetching information. Please check your internet connection."
                    progressBar.visibility = View.GONE
                    btnSearch.isEnabled = true
                }
            }
        }
    }

    private fun fetchWikipediaInfo(medication: String): String {
        return try {
            val encodedMedication = java.net.URLEncoder.encode(medication, "UTF-8")
            val apiUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$encodedMedication"

            val response = URL(apiUrl).readText()
            val json = JSONObject(response)

            val extract = json.optString("extract", "No information available")
            val description = json.optString("description", "")

            buildString {
                if (description.isNotEmpty()) {
                    append("Type: $description\n\n")
                }
                append(extract)
            }
        } catch (e: Exception) {
            "Information not available for $medication. Please consult with your healthcare provider for medication details."
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }
}

// Data class for loading compartments
data class CompartmentData(
    val id: Int,
    var pillName: String = "",
    var pillCount: String = "",
    var condition: String = "",
    var time: String = "",
    var period: String = "AM",
    var active: Boolean = false
)

class PillSelectionAdapter(
    private val pills: List<String>,
    private val onSelectionChanged: (String, Boolean) -> Unit
) : RecyclerView.Adapter<PillSelectionAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val checkBox: CheckBox = view.findViewById(R.id.pillCheckBox)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_pill_selection, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val pill = pills[position]
        holder.checkBox.text = pill
        holder.checkBox.setOnCheckedChangeListener { _, isChecked ->
            onSelectionChanged(pill, isChecked)
        }
    }

    override fun getItemCount() = pills.size
}