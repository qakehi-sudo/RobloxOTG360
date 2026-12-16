package com.otg360.roblox

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvSensitivity: TextView
    private lateinit var seekSensitivity: SeekBar
    private lateinit var cbInvertY: CheckBox
    private lateinit var cbNativeCursor: CheckBox
    private lateinit var btnToggleService: Button

    private val shizukuRequestCode = 1001

    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
        if (requestCode == shizukuRequestCode) {
            updateStatusText()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvSensitivity = findViewById(R.id.tvSensitivity)
        seekSensitivity = findViewById(R.id.seekSensitivity)
        cbInvertY = findViewById(R.id.cbInvertY)
        cbNativeCursor = findViewById(R.id.cbNativeCursor)
        btnToggleService = findViewById(R.id.btnToggleService)

        val prefs = getSharedPreferences("otg_prefs", Context.MODE_PRIVATE)
        val savedSens = prefs.getFloat("sensitivity", 1.5f)
        val savedInvertY = prefs.getBoolean("invert_y", false)
        val savedNative = prefs.getBoolean("native_cursor_mode", true)

        seekSensitivity.progress = (savedSens * 10).toInt().coerceIn(2, 40)
        tvSensitivity.text = "Độ nhạy xoay (Sensitivity): %.1fx".format(savedSens)
        cbInvertY.isChecked = savedInvertY
        cbNativeCursor.isChecked = savedNative

        seekSensitivity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val sens = (progress.coerceAtLeast(2)) / 10f
                tvSensitivity.text = "Độ nhạy xoay (Sensitivity): %.1fx".format(sens)
                prefs.edit().putFloat("sensitivity", sens).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        cbInvertY.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("invert_y", isChecked).apply()
        }

        cbNativeCursor.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("native_cursor_mode", isChecked).apply()
        }

        findViewById<Button>(R.id.btnOverlayPermission).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } else {
                Toast.makeText(this, "Đã có quyền Hiển thị trên ứng dụng khác", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnShizukuPermission).setOnClickListener {
            try {
                if (!Shizuku.pingBinder()) {
                    Toast.makeText(this, "Vui lòng mở app Shizuku và khởi chạy trước!", Toast.LENGTH_LONG).show()
                } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    Shizuku.requestPermission(shizukuRequestCode)
                } else {
                    Toast.makeText(this, "Shizuku đã sẵn sàng!", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Chưa cài đặt Shizuku", Toast.LENGTH_SHORT).show()
            }
            updateStatusText()
        }

        findViewById<Button>(R.id.btnAccessibilityPermission).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnToggleService.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Cần cấp quyền Hiển thị trên ứng dụng khác trước!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intent = Intent(this, OtgOverlayService::class.java)
            if (OtgOverlayService.isRunning) {
                stopService(intent)
                btnToggleService.text = "BẬT NÚT NỔI OTG 360°"
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
                btnToggleService.text = "TẮT NÚT NỔI OTG 360°"
            }
        }

        Shizuku.addRequestPermissionResultListener(shizukuListener)
    }

    override fun onResume() {
        super.onResume()
        updateStatusText()
        btnToggleService.text = if (OtgOverlayService.isRunning) "TẮT NÚT NỔI OTG 360°" else "BẬT NÚT NỔI OTG 360°"
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(shizukuListener)
    }

    private fun updateStatusText() {
        val overlayOk = Settings.canDrawOverlays(this)
        val shizukuOk = try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            false
        }
        val accOk = OtgTouchAccessibilityService.instance != null

        tvStatus.text = buildString {
            append("• Quyền Overlay: ${if (overlayOk) "ĐÃ CẤP" else "CHƯA CẤP"}\n")
            append("• Shizuku (Khuyên dùng): ${if (shizukuOk) "SẴN SÀNG" else "CHƯA KẾT NỐI"}\n")
            append("• Trợ năng (Dự phòng): ${if (accOk) "ĐÃ BẬT" else "CHƯA BẬT"}")
        }
    }
}
