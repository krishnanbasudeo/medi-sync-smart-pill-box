package com.example.medsync

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

data class PillRecord(
    val id: String,
    val pillName: String,
    val imagePath: String,
    val date: String,
    val timestamp: Long
)

class ScanPillsActivity : AppCompatActivity() {

    private lateinit var gridView: GridView
    private lateinit var btnCamera: LinearLayout
    private lateinit var btnDelete: LinearLayout
    private lateinit var tvEmpty: TextView
    private lateinit var tvDeleteLabel: TextView

    private val pillRecords = mutableListOf<PillRecord>()
    private val selectedIds = mutableSetOf<String>()
    private lateinit var adapter: PillGridAdapter

    private var currentPhotoPath = ""
    private val REQUEST_CAPTURE = 1001
    private val REQUEST_PERMISSION = 1002

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_scan_pills)

        gridView       = findViewById(R.id.gridView)
        btnCamera      = findViewById(R.id.btnCamera)
        btnDelete      = findViewById(R.id.btnDelete)
        tvEmpty        = findViewById(R.id.tvEmpty)
        tvDeleteLabel  = btnDelete.getChildAt(1) as TextView

        loadRecords()
        setupGrid()
        refreshUI()

        btnCamera.setOnClickListener { askPermissionThenShoot() }
        btnDelete.setOnClickListener {
            if (selectedIds.isEmpty()) Toast.makeText(this, "Long-press to select", Toast.LENGTH_SHORT).show()
            else confirmDelete()
        }
    }

    // ─── CAMERA ──────────────────────────────────────────────────────────────

    private fun askPermissionThenShoot() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.CAMERA), REQUEST_PERMISSION)
        } else {
            shoot()
        }
    }

    private fun shoot() {
        // Try full-res first (FileProvider), fall back to thumbnail
        val dir = File(filesDir, "pill_images").also { it.mkdirs() }
        val ts  = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val f   = File(dir, "PILL_$ts.jpg")
        currentPhotoPath = f.absolutePath

        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)

        return try {
            val uri = FileProvider.getUriForFile(this, "$packageName.provider", f)
            intent.putExtra(MediaStore.EXTRA_OUTPUT, uri)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            startActivityForResult(intent, REQUEST_CAPTURE)
        } catch (e: Exception) {
            // FileProvider not configured → thumbnail mode
            currentPhotoPath = ""
            startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE), REQUEST_CAPTURE)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CAPTURE || resultCode != Activity.RESULT_OK) return

        val full = File(currentPhotoPath)

        val savedPath: String? = when {
            // Full-res photo was written to disk
            currentPhotoPath.isNotEmpty() && full.exists() && full.length() > 0 -> {
                currentPhotoPath
            }
            // Thumbnail mode – data contains a Bitmap
            data?.extras?.get("data") is Bitmap -> {
                saveBmp(data.extras!!["data"] as Bitmap)
            }
            else -> null
        }

        if (savedPath != null) askName(savedPath)
        else Toast.makeText(this, "Could not capture image", Toast.LENGTH_SHORT).show()
    }

    private fun saveBmp(bmp: Bitmap): String? = try {
        val dir = File(filesDir, "pill_images").also { it.mkdirs() }
        val ts  = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val f   = File(dir, "PILL_$ts.jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        f.absolutePath
    } catch (e: Exception) { null }

    // ─── NAME DIALOG ─────────────────────────────────────────────────────────

    private fun askName(path: String) {
        val et = EditText(this).apply {
            hint = "Enter pill name"
            textSize = 16f
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this)
            .setTitle("💊  Name this pill")
            .setView(et)
            .setPositiveButton("Save") { _, _ ->
                val name = et.text.toString().trim()
                if (name.isEmpty()) { askName(path) }
                else saveRecord(name, path)
            }
            .setNegativeButton("Cancel") { _, _ -> File(path).delete() }
            .setCancelable(false)
            .show()
    }

    // ─── DATA ─────────────────────────────────────────────────────────────────

    private fun saveRecord(name: String, path: String) {
        val r = PillRecord(
            id          = UUID.randomUUID().toString(),
            pillName    = name,
            imagePath   = path,
            date        = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
            timestamp   = System.currentTimeMillis()
        )
        pillRecords.add(0, r)
        persist()
        refreshUI()
        adapter.notifyDataSetChanged()
        Toast.makeText(this, "✓  $name saved!", Toast.LENGTH_SHORT).show()
    }

    private fun persist() {
        getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
            .edit().putString("pill_records", Gson().toJson(pillRecords)).apply()
    }

    private fun loadRecords() {
        val json = getSharedPreferences("MediSyncPrefs", Context.MODE_PRIVATE)
            .getString("pill_records", null) ?: return
        val type = object : TypeToken<MutableList<PillRecord>>() {}.type
        pillRecords.addAll(Gson().fromJson(json, type))
    }

    // ─── GRID ─────────────────────────────────────────────────────────────────

    private fun setupGrid() {
        adapter = PillGridAdapter(this, pillRecords, selectedIds)
        gridView.adapter = adapter

        gridView.setOnItemClickListener { _, _, pos, _ ->
            if (selectedIds.isNotEmpty()) toggle(pillRecords[pos].id)
            else openFull(pillRecords[pos])
        }
        gridView.setOnItemLongClickListener { _, _, pos, _ ->
            toggle(pillRecords[pos].id); true
        }
    }

    private fun toggle(id: String) {
        if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
        updateDeleteBtn()
        adapter.notifyDataSetChanged()
    }

    private fun openFull(r: PillRecord) {
        startActivity(Intent(this, PillImageViewActivity::class.java).apply {
            putExtra("image_path", r.imagePath)
            putExtra("pill_name",  r.pillName)
            putExtra("date",       r.date)
        })
    }

    // ─── DELETE ───────────────────────────────────────────────────────────────

    private fun confirmDelete() {
        val n = selectedIds.size
        AlertDialog.Builder(this)
            .setTitle("Delete $n item${if (n > 1) "s" else ""}?")
            .setMessage("Photos will be permanently deleted.")
            .setPositiveButton("Delete") { _, _ ->
                pillRecords.filter { it.id in selectedIds }.forEach { File(it.imagePath).delete() }
                pillRecords.removeAll { it.id in selectedIds }
                selectedIds.clear()
                persist(); refreshUI()
                adapter.notifyDataSetChanged()
                updateDeleteBtn()
                Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null).show()
    }

    // ─── UI HELPERS ───────────────────────────────────────────────────────────

    private fun updateDeleteBtn() {
        btnDelete.visibility = if (selectedIds.isEmpty()) View.GONE else View.VISIBLE
        tvDeleteLabel.text   = "Delete (${selectedIds.size})"
    }

    private fun refreshUI() {
        val empty = pillRecords.isEmpty()
        tvEmpty.visibility   = if (empty) View.VISIBLE else View.GONE
        gridView.visibility  = if (empty) View.GONE    else View.VISIBLE
    }

    override fun onRequestPermissionsResult(req: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(req, perms, res)
        if (req == REQUEST_PERMISSION && res.firstOrNull() == PackageManager.PERMISSION_GRANTED)
            shoot()
        else if (req == REQUEST_PERMISSION)
            Toast.makeText(this, "Camera permission required", Toast.LENGTH_LONG).show()
    }
}

// ─── ADAPTER ──────────────────────────────────────────────────────────────────

class PillGridAdapter(
    private val ctx: Context,
    private val list: MutableList<PillRecord>,
    private val sel:  Set<String>
) : BaseAdapter() {

    override fun getCount()              = list.size
    override fun getItem(p: Int)         = list[p]
    override fun getItemId(p: Int)       = p.toLong()

    override fun getView(pos: Int, cv: View?, parent: ViewGroup): View {
        val r    = list[pos]
        val view = cv ?: LayoutInflater.from(ctx).inflate(R.layout.item_pill_grid, parent, false)

        val iv      = view.findViewById<ImageView>(R.id.ivPill)
        val tvName  = view.findViewById<TextView>(R.id.tvPillName)
        val tvDate  = view.findViewById<TextView>(R.id.tvPillDate)
        val overlay = view.findViewById<View>(R.id.selectedOverlay)
        val check   = view.findViewById<TextView>(R.id.checkOverlay)

        // Load image with safe downsampling
        val f = File(r.imagePath)
        if (f.exists()) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp  = BitmapFactory.decodeFile(r.imagePath, opts)
            iv.setImageBitmap(bmp ?: return view)
        } else {
            iv.setImageResource(android.R.drawable.ic_menu_camera)
        }

        tvName.text = r.pillName
        tvDate.text = r.date

        val isSel = r.id in sel
        overlay.visibility = if (isSel)          View.VISIBLE else View.GONE
        check.visibility   = if (sel.isNotEmpty()) View.VISIBLE else View.GONE

        return view
    }
}