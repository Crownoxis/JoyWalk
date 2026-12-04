package com.ralph.joywalk

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var coordInput: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE)
        val lat = prefs.getFloat("lat", 52.3731f)
        val lon = prefs.getFloat("lon", 4.8926f)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "JoyWalk"
            textSize = 28f
            setTextColor(Color.BLACK)
        })
        root.addView(TextView(this).apply {
            text = "Start position (lat, lon). Tip: long-press a spot in Google Maps " +
                "to copy its coordinates, then paste them here."
            setPadding(0, pad, 0, pad / 2)
        })
        coordInput = EditText(this).apply {
            setText("$lat, $lon")
            inputType = InputType.TYPE_CLASS_TEXT
        }
        root.addView(coordInput)

        root.addView(Button(this).apply {
            text = "Start joystick"
            setOnClickListener { start() }
        })
        root.addView(Button(this).apply {
            text = "Stop & restore real GPS"
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
                Toast.makeText(this@MainActivity, "Stopped", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "Open Developer options"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }
        })
        status = TextView(this).apply { setPadding(0, pad, 0, 0); gravity = Gravity.START }
        root.addView(status)

        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        status.text = buildString {
            append(check("Location permission", hasLocation()))
            append(check("Draw over other apps", Settings.canDrawOverlays(this@MainActivity)))
            append(check("Selected as mock location app", isMockApp()))
        }
    }

    private fun check(label: String, ok: Boolean) = (if (ok) "✅ " else "❌ ") + label + "\n"

    private fun hasLocation() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun isMockApp(): Boolean = try {
        val ops = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), packageName)
        else
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), packageName)
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Throwable) { false }

    private fun start() {
        val parts = coordInput.text.toString().split(",").map { it.trim() }
        val lat = parts.getOrNull(0)?.toDoubleOrNull()
        val lon = parts.getOrNull(1)?.toDoubleOrNull()
        if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            Toast.makeText(this, "Enter coordinates like: 52.3731, 4.8926", Toast.LENGTH_LONG).show()
            return
        }

        if (!hasLocation()) {
            val perms = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
            requestPermissions(perms.toTypedArray(), 1)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow JoyWalk to draw over other apps", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (!isMockApp()) {
            Toast.makeText(
                this,
                "Developer options → Select mock location app → JoyWalk",
                Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            return
        }

        getSharedPreferences(OverlayService.PREFS, MODE_PRIVATE).edit()
            .putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()

        val i = Intent(this, OverlayService::class.java)
            .putExtra("lat", lat).putExtra("lon", lon)
        startForegroundService(i)
        // Jump straight to Google Maps if installed
        packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")?.let { startActivity(it) }
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        if (hasLocation()) start()
    }
}
