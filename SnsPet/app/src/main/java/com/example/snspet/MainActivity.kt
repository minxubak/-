package com.example.snspet

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var layoutSetup: LinearLayout
    private lateinit var layoutMonitoring: LinearLayout
    private lateinit var tvUsageDetail: TextView
    private lateinit var tvPetStatus: TextView
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button
    private lateinit var btnMenu: ImageButton
    private lateinit var cbYoutube: CheckBox
    private lateinit var cbInstagram: CheckBox
    private lateinit var cbTiktok: CheckBox

    private val packageMap = mapOf(
        "YouTube" to "com.google.android.youtube",
        "Instagram" to "com.instagram.android",
        "TikTok" to "com.zhiliaoapp.musically"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        findViewById<View>(R.id.main)?.let { mainLayout ->
            ViewCompat.setOnApplyWindowInsetsListener(mainLayout) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
                insets
            }
        }

        // 뷰 연결
        layoutSetup = findViewById(R.id.layoutSetup)
        layoutMonitoring = findViewById(R.id.layoutMonitoring)
        tvUsageDetail = findViewById(R.id.tvUsageDetail)
        tvPetStatus = findViewById(R.id.tvPetStatus)
        btnStart = findViewById(R.id.btnStart)
        btnStop = findViewById(R.id.btnStop)
        btnMenu = findViewById(R.id.btnMenu)
        cbYoutube = findViewById(R.id.cbYoutube)
        cbInstagram = findViewById(R.id.cbInstagram)
        cbTiktok = findViewById(R.id.cbTiktok)

        loadSavedSettings()

        btnStart.setOnClickListener {
            saveSettings()
            checkPermissionsAndStart()
        }

        btnStop.setOnClickListener {
            stopMonitoring()
        }
        
        btnMenu.setOnClickListener {
            Toast.makeText(this, "준비 중인 메뉴입니다!", Toast.LENGTH_SHORT).show()
        }

        updateUIBasedOnService()
    }

    private fun updateUIBasedOnService() {
        if (isServiceRunning(PetMonitoringService::class.java)) {
            layoutSetup.visibility = View.GONE
            layoutMonitoring.visibility = View.VISIBLE
            updateMonitoringInfo()
        } else {
            layoutSetup.visibility = View.VISIBLE
            layoutMonitoring.visibility = View.GONE
        }
    }

    private fun updateMonitoringInfo() {
        val totalMinutes = getTotalUsageTime()
        tvUsageDetail.text = "SNS 사용 시간: ${totalMinutes}분"
        
        when {
            totalMinutes < 10 -> tvPetStatus.text = "🐣"
            totalMinutes < 60 -> tvPetStatus.text = "🐥"
            else -> tvPetStatus.text = "🤮"
        }
    }

    private fun stopMonitoring() {
        val intent = Intent(this, PetMonitoringService::class.java)
        stopService(intent)
        updateUIBasedOnService()
        Toast.makeText(this, "알이 다시 잠들었습니다.", Toast.LENGTH_SHORT).show()
    }

    private fun checkPermissionsAndStart() {
        if (!hasUsageStatsPermission()) {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivity(intent)
            return
        }

        val serviceIntent = Intent(this, PetMonitoringService::class.java)
        startForegroundService(serviceIntent)
        updateUIBasedOnService()
        Toast.makeText(this, "감시 시작!", Toast.LENGTH_SHORT).show()
    }

    private fun isServiceRunning(serviceClass: Class<*>): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        for (service in manager.getRunningServices(Int.MAX_VALUE)) {
            if (serviceClass.name == service.service.className) return true
        }
        return false
    }

    private fun loadSavedSettings() {
        val prefs = getSharedPreferences("SetPetPrefs", MODE_PRIVATE)
        cbYoutube.isChecked = prefs.getBoolean("com.google.android.youtube", true)
        cbInstagram.isChecked = prefs.getBoolean("com.instagram.android", false)
        cbTiktok.isChecked = prefs.getBoolean("com.zhiliaoapp.musically", false)
    }

    private fun saveSettings() {
        val prefs = getSharedPreferences("SetPetPrefs", MODE_PRIVATE).edit()
        prefs.putBoolean("com.google.android.youtube", cbYoutube.isChecked)
        prefs.putBoolean("com.instagram.android", cbInstagram.isChecked)
        prefs.putBoolean("com.zhiliaoapp.musically", cbTiktok.isChecked)
        prefs.apply()
    }

    private fun getTotalUsageTime(): Long {
        val prefs = getSharedPreferences("SetPetPrefs", MODE_PRIVATE)
        var totalTime = 0L
        packageMap.values.forEach { pkg ->
            if (prefs.getBoolean(pkg, false)) totalTime += getAppUsageTime(pkg)
        }
        return totalTime
    }

    private fun getAppUsageTime(targetPackage: String): Long {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, calendar.timeInMillis, System.currentTimeMillis())
        var time = 0L
        stats?.forEach { if (it.packageName == targetPackage) time = it.totalTimeInForeground }
        return time / 60000
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    override fun onResume() {
        super.onResume()
        updateUIBasedOnService()
    }
}