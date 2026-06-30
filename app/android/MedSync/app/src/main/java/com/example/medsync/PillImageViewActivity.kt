package com.example.medsync

import android.net.Uri
import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class PillImageViewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pill_image_view)

        val imagePath = intent.getStringExtra("image_path") ?: ""
        val pillName = intent.getStringExtra("pill_name") ?: ""
        val date = intent.getStringExtra("date") ?: ""

        val ivFull = findViewById<ImageView>(R.id.ivFullImage)
        val tvName = findViewById<TextView>(R.id.tvPillName)
        val tvDate = findViewById<TextView>(R.id.tvDate)
        val btnBack = findViewById<android.widget.LinearLayout>(R.id.btnBack)

        tvName.text = pillName
        tvDate.text = date

        val file = File(imagePath)
        if (file.exists()) {
            ivFull.setImageURI(Uri.fromFile(file))
        }

        btnBack.setOnClickListener {
            finish()
        }
    }
}














