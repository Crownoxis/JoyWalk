package com.ralph.joywalk

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class OverlayService : Service() {

    companion object {
        const val PREFS = "joywalk"
        private const val CHANNEL = "joywalk"
        private const val TICK_MS = 200L
        private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

        // name to metres per second
        private val PRESETS = listOf(
            "Walk" to 1.4,    // ~5 km/h
            "Jog" to 2.8,     // ~10 km/h
            "Bike" to 5.5,    // ~20 km/h
            "Car" to 13.9     // ~50 km/h
        )
    }

    private lateinit var lm: LocationManager
    private lateinit var wm: WindowManager
    private var overlay: View? = null
    private val handler = Handler(Looper.getMainLooper())

    private var lat = 52.3731
    private var lon = 4.8926
    private var speed = PRESETS[0].second
    private var joyX = 0f
    private var joyY = 0f
    private var bearing = 0f
    private val presetViews = mutableListOf<TextView>()
    private lateinit var info: TextView

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        lm = getSystemService(LOCATION_SERVICE) as LocationManager
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        intent?.let {
            lat = it.getDoubleExtra("lat", lat)
            lon = it.getDoubleExtra("lon", lon)
        }
        setupProviders()
        if (overlay == null) showOverlay()
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    // Moves the location from the joystick and pushes it to the mock providers

    private val tick = object : Runnable {
        override fun run() {
            val mag = min(1f, hypot(joyX, joyY))
            if (mag > 0.05f) {
                // Joystick up = north. atan2(x, -y) gives a compass bearing.
                bearing = ((Math.toDegrees(atan2(joyX.toDouble(), -joyY.toDouble())) + 360) % 360).toFloat()
                val dist = speed * mag * TICK_MS / 1000.0
                val rad = Math.toRadians(bearing.toDouble())
                lat += dist * cos(rad) / 111_320.0
                lon += dist * sin(rad) / (111_320.0 * cos(Math.toRadians(lat)))
            }
            val currentSpeed = (speed * mag).toFloat()
            pushLocation(currentSpeed)
            info.text = "%.5f, %.5f  •  %.1f km/h".format(lat, lon, currentSpeed * 3.6)
            handler.postDelayed(this, TICK_MS)
        }
    }

    @Suppress("DEPRECATION")
    private fun setupProviders() {
        for (p in PROVIDERS) {
            try { lm.removeTestProvider(p) } catch (_: Exception) {}
            try {
                lm.addTestProvider(
                    p, false, false, false, false, true, true, true,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE
                )
                lm.setTestProviderEnabled(p, true)
            } catch (e: SecurityException) {
                // Not selected as mock location app
                stopSelf()
                return
            } catch (_: Exception) {}
        }
    }

    private fun pushLocation(currentSpeed: Float) {
        for (p in PROVIDERS) {
            val loc = Location(p).apply {
                latitude = lat
                longitude = lon
                altitude = 5.0
                accuracy = 4f
                speed = currentSpeed
                bearing = this@OverlayService.bearing
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                if (Build.VERSION.SDK_INT >= 26) {
                    bearingAccuracyDegrees = 5f
                    speedAccuracyMetersPerSecond = 0.5f
                    verticalAccuracyMeters = 3f
                }
            }
            try { lm.setTestProviderLocation(p, loc) } catch (_: Exception) {}
        }
    }

    // The overlay window

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlay() {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(8), dp(6), dp(8), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(170, 0, 0, 0))
            }
        }

        // Drag handle + close button
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val handle = TextView(this).apply {
            text = "⠿ JoyWalk"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(4), dp(4), dp(12), dp(4))
        }
        val close = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(10), dp(2), dp(4), dp(2))
            setOnClickListener { stopSelf() }
        }
        top.addView(handle)
        top.addView(close)
        panel.addView(top)

        // Speed presets
        val row = LinearLayout(this)
        PRESETS.forEach { (name, mps) ->
            val b = TextView(this).apply {
                text = name
                textSize = 12f
                setTextColor(Color.WHITE)
                setPadding(dp(8), dp(5), dp(8), dp(5))
                setOnClickListener { speed = mps; refreshPresets() }
            }
            presetViews += b
            row.addView(b, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(2), dp(4), dp(2), dp(4)) })
        }
        panel.addView(row)
        refreshPresets()

        // Joystick
        val joy = JoystickView(this).apply {
            onMove = { x, y -> joyX = x; joyY = y }
        }
        panel.addView(joy, LinearLayout.LayoutParams(dp(150), dp(150)))

        info = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            setPadding(0, dp(4), 0, 0)
        }
        panel.addView(info)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(300)
        }

        // Drag the panel around by its handle
        var startX = 0; var startY = 0; var touchX = 0f; var touchY = 0f
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y; touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (e.rawX - touchX).toInt()
                    params.y = startY + (e.rawY - touchY).toInt()
                    wm.updateViewLayout(panel, params)
                }
            }
            true
        }

        wm.addView(panel, params)
        overlay = panel
    }

    private fun refreshPresets() {
        presetViews.forEachIndexed { i, v ->
            val active = PRESETS[i].second == speed
            v.background = GradientDrawable().apply {
                cornerRadius = 40f
                setColor(if (active) Color.rgb(33, 150, 243) else Color.argb(80, 255, 255, 255))
            }
        }
    }

    // Foreground notification and cleanup

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "JoyWalk", NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, CHANNEL)
            .setContentTitle("JoyWalk is faking your location")
            .setContentText("Tap ✕ on the joystick to stop")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(1, n)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()
        overlay?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        overlay = null
        for (p in PROVIDERS) {
            try { lm.setTestProviderEnabled(p, false) } catch (_: Exception) {}
            try { lm.removeTestProvider(p) } catch (_: Exception) {}
        }
        super.onDestroy()
    }
}
