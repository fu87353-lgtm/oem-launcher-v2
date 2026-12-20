package com.example.oemlauncher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity(), LocationListener {

    private lateinit var speedText: TextView
    private lateinit var tripText: TextView
    private lateinit var locationManager: LocationManager
    private var lastLocation: Location? = null
    private var tripMeters: Float = 0f

    private val prefsName = "oem_launcher_prefs"
    private val tripKey = "trip_meters"
    private val orderKey = "dock_order"

    private val defaultApps = listOf(
        "com.android.chrome",
        "com.google.android.apps.maps",
        "com.spotify.music",
        "com.android.settings"
    )

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        tripMeters = prefs.getFloat(tripKey, 0f)

        val root = FrameLayout(this)
        root.addView(NeonWaveBackground(this), FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(28), dp(24), dp(24))
        }

        // Üst Telemetri Paneli
        val telemetryCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#161A22"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#00E5FF"))
            }
            setPadding(dp(28), dp(18), dp(28), dp(18))
        }

        val speedBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(32), 0)
        }
        speedText = TextView(this).apply {
            text = "0"
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 52f)
        }
        val speedLabel = TextView(this).apply {
            text = "KM/H"
            setTextColor(Color.parseColor("#9AA5B1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        speedBox.addView(speedText)
        speedBox.addView(speedLabel)

        val tripBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), 0, dp(16), 0)
        }
        tripText = TextView(this).apply {
            text = formatTrip(tripMeters)
            setTextColor(Color.parseColor("#FF2A85"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
        }
        val tripLabel = TextView(this).apply {
            text = "TRIP (DOKUN: SIFIRLA)"
            setTextColor(Color.parseColor("#9AA5B1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        tripBox.addView(tripText)
        tripBox.addView(tripLabel)

        tripBox.setOnClickListener {
            tripMeters = 0f
            prefs.edit().putFloat(tripKey, 0f).apply()
            tripText.text = formatTrip(tripMeters)
            Toast.makeText(this, "Trip sıfırlandı", Toast.LENGTH_SHORT).show()
        }

        telemetryCard.addView(speedBox)
        telemetryCard.addView(tripBox)
        content.addView(telemetryCard)

        val spacer = View(this)
        content.addView(spacer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Oval Dock (Sürükle-Bırak Destekli)
        val dock = GridLayout(this).apply {
            columnCount = 4
            alignmentMode = GridLayout.ALIGN_BOUNDS
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC12161D"))
                cornerRadius = dp(40).toFloat()
                setStroke(dp(1), Color.parseColor("#3300E5FF"))
            }
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        val savedOrder = prefs.getString(orderKey, null)
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?: defaultApps

        populateDock(dock, savedOrder.toMutableList())
        content.addView(dock, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        root.addView(content)
        setContentView(root)

        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        requestLocationIfNeeded()
    }

    private fun populateDock(dock: GridLayout, packages: MutableList<String>) {
        dock.removeAllViews()
        val pm = packageManager

        packages.forEachIndexed { index, pkg ->
            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(6), dp(14), dp(6))
                tag = index
            }

            val iconView = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
                scaleType = ImageView.ScaleType.FIT_CENTER
                try {
                    setImageDrawable(pm.getApplicationIcon(pkg))
                } catch (_: Exception) {
                    setImageResource(android.R.drawable.sym_def_app_icon)
                }
            }

            val labelView = TextView(this).apply {
                text = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) {
                    pkg.substringAfterLast(".")
                }
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                setPadding(0, dp(4), 0, 0)
            }

            slot.addView(iconView)
            slot.addView(labelView)

            slot.setOnClickListener {
                val launchIntent = pm.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    startActivity(launchIntent)
                } else {
                    Toast.makeText(this, "Uygulama bulunamadı: $pkg", Toast.LENGTH_SHORT).show()
                }
            }

            slot.setOnLongClickListener {
                val data = android.content.ClipData.newPlainText("index", index.toString())
                slot.startDragAndDrop(data, View.DragShadowBuilder(slot), index, 0)
                true
            }

            slot.setOnDragListener { v, event ->
                when (event.action) {
                    DragEvent.ACTION_DROP -> {
                        val fromIndex = event.localState as? Int ?: return@setOnDragListener false
                        val toIndex = v.tag as? Int ?: return@setOnDragListener false
                        if (fromIndex != toIndex && fromIndex in packages.indices && toIndex in packages.indices) {
                            val item = packages.removeAt(fromIndex)
                            packages.add(toIndex, item)
                            getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                                .edit()
                                .putString(orderKey, packages.joinToString(","))
                                .apply()
                            populateDock(dock, packages)
                        }
                        true
                    }
                    DragEvent.ACTION_DRAG_STARTED,
                    DragEvent.ACTION_DRAG_ENTERED,
                    DragEvent.ACTION_DRAG_EXITED,
                    DragEvent.ACTION_DRAG_ENDED -> true
                    else -> false
                }
            }

            dock.addView(slot)
        }
    }

    private fun requestLocationIfNeeded() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted) {
            startLocationUpdates()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                1001
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, this)
            }
        } catch (_: Exception) {
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates()
        }
    }

    override fun onLocationChanged(location: Location) {
        val kmh = (location.speed * 3.6f).toInt().coerceAtLeast(0)
        speedText.text = kmh.toString()

        lastLocation?.let { prev ->
            val dist = prev.distanceTo(location)
            if (dist in 1f..500f) {
                tripMeters += dist
                tripText.text = formatTrip(tripMeters)
                getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                    .edit()
                    .putFloat(tripKey, tripMeters)
                    .apply()
            }
        }
        lastLocation = location
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            locationManager.removeUpdates(this)
        } catch (_: Exception) {
        }
    }

    private fun formatTrip(meters: Float): String {
        return String.format(Locale.US, "%.1f km", meters / 1000f)
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private class NeonWaveBackground(context: Context) : View(context) {
        private val bgPaint = Paint().apply { color = Color.parseColor("#0B0D10") }
        private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            wavePaint.shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.parseColor("#00E5FF"),
                    Color.parseColor("#7B2CBF"),
                    Color.parseColor("#FF2A85")
                ),
                null,
                Shader.TileMode.CLAMP
            )

            for (i in 0..2) {
                path.reset()
                val baseY = height * (0.35f + i * 0.14f)
                path.moveTo(0f, baseY)
                var x = 0f
                while (x <= width) {
                    val y = baseY + kotlin.math.sin((x / width) * Math.PI * 2 + i).toFloat() * 48f
                    path.lineTo(x, y)
                    x += 24f
                }
                canvas.drawPath(path, wavePaint)
            }
        }
    }
}
