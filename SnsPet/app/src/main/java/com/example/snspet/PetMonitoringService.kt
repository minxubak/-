package com.example.snspet

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import java.util.Calendar
import java.util.Random

class PetMonitoringService : Service() {

    private lateinit var windowManager: WindowManager
    private val poopList = mutableListOf<PoopData>()
    private val handler = Handler(Looper.getMainLooper())
    private val CHANNEL_ID = "PetServiceChannel"
    private val random = Random()

    private val monitoredPackages = listOf(
        "com.google.android.youtube",
        "com.instagram.android",
        "com.zhiliaoapp.musically"
    )

    data class PoopData(val view: TextView, var params: WindowManager.LayoutParams)

    private val monitorRunnable = object : Runnable {
        override fun run() {
            checkUsageAndUpdatePoops()
            handler.postDelayed(this, 1000)
        }
    }

    private val movePoopRunnable = object : Runnable {
        override fun run() {
            moveAllPoops()
            handler.postDelayed(this, 5000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SetPet 멀티 감시 중")
            .setContentText("SNS 사용량을 합산하여 감시하고 있습니다. 💩")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        
        startForeground(1, notification)
        handler.post(monitorRunnable)
        handler.post(movePoopRunnable)
        return START_STICKY
    }

    private fun checkUsageAndUpdatePoops() {
        // [추가] 현재 우리 앱이 포그라운드(화면 상단)에 있는지 확인
        if (isMyAppInForeground()) {
            updatePoopCount(0) // 우리 앱을 쓰고 있으면 똥을 모두 없앰
            return
        }

        val totalUsageTime = getTotalUsageTime()
        val targetPoopCount = if (totalUsageTime >= 0) {
            (totalUsageTime.toInt() + 1).coerceAtMost(15)
        } else 0

        updatePoopCount(targetPoopCount)
    }

    // 현재 어떤 앱이 화면에 떠 있는지 확인하는 함수
    private fun isMyAppInForeground(): Boolean {
        val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 1000 * 60 // 최근 1분간의 이벤트 조회
        val events = usageStatsManager.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()
        var lastPackage: String? = null
        
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                lastPackage = event.packageName
            }
        }
        return lastPackage == packageName
    }

    private fun getTotalUsageTime(): Long {
        val prefs = getSharedPreferences("SetPetPrefs", MODE_PRIVATE)
        var totalTime = 0L
        monitoredPackages.forEach { pkg ->
            if (prefs.getBoolean(pkg, false)) {
                totalTime += getAppUsageTime(pkg)
            }
        }
        return totalTime
    }

    private fun getAppUsageTime(targetPackage: String): Long {
        val usm = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, calendar.timeInMillis, System.currentTimeMillis())
        var time = 0L
        stats?.forEach { if (it.packageName == targetPackage) time = it.totalTimeInForeground }
        return time / 60000
    }

    private fun updatePoopCount(count: Int) {
        while (poopList.size < count) addPoop()
        while (poopList.size > count) removeLastPoop()
    }

    private fun addPoop() {
        val textView = TextView(this).apply {
            text = "💩"
            textSize = 80f
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val metrics = getDisplayMetrics()
            x = random.nextInt(metrics.widthPixels.coerceAtLeast(100))
            y = random.nextInt(metrics.heightPixels.coerceAtLeast(100))
        }

        try {
            windowManager.addView(textView, params)
            poopList.add(PoopData(textView, params))
        } catch (e: Exception) {}
    }

    private fun removeLastPoop() {
        if (poopList.isNotEmpty()) {
            val poop = poopList.removeAt(poopList.size - 1)
            try {
                windowManager.removeView(poop.view)
            } catch (e: Exception) {}
        }
    }

    private fun moveAllPoops() {
        if (isMyAppInForeground()) return // 우리 앱 사용 중엔 위치 이동도 안 함

        val displayMetrics = getDisplayMetrics()
        val maxX = displayMetrics.widthPixels - 200
        val maxY = displayMetrics.heightPixels - 200

        poopList.forEach { poop ->
            poop.params.x = random.nextInt(maxX.coerceAtLeast(1))
            poop.params.y = random.nextInt(maxY.coerceAtLeast(1))
            try {
                windowManager.updateViewLayout(poop.view, poop.params)
            } catch (e: Exception) {}
        }
    }

    private fun getDisplayMetrics(): DisplayMetrics {
        val displayMetrics = DisplayMetrics()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            displayMetrics.widthPixels = bounds.width()
            displayMetrics.heightPixels = bounds.height()
        } else {
            windowManager.defaultDisplay.getMetrics(displayMetrics)
        }
        return displayMetrics
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID, "SetPet Service Channel", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(serviceChannel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(monitorRunnable)
        handler.removeCallbacks(movePoopRunnable)
        poopList.forEach { try { windowManager.removeView(it.view) } catch (e: Exception) {} }
        poopList.clear()
    }
}