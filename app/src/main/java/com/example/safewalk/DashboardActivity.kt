package com.example.safewalk

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

class DashboardActivity : AppCompatActivity(), SensorEventListener, LocationListener {

    private lateinit var tvLastAlert: TextView
    private lateinit var sensorManager: SensorManager
    private lateinit var locationManager: LocationManager
    private var lastFallTime: Long = 0

    // Live GPS coordinates (starts with Rawalpindi default and updates automatically)
    private var currentLat = 33.60423
    private var currentLon = 73.00390

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        tvLastAlert = findViewById(R.id.tvLastAlert)

        // Request SMS & Live GPS Permissions
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.SEND_SMS,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            101
        )

        setupLiveGps()

        // Fall Detection Sensor Setup
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        // Big Red SOS Button
        findViewById<Button>(R.id.btnDashboardSos).setOnClickListener {
            sendSosAlert("Manual SOS Button")
        }

        // Safe Route (Opens Map)
        findViewById<Button>(R.id.btnDashSafeRoute).setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            intent.putExtra("OPEN_3D", false)
            startActivity(intent)
        }

        // 3D SafeWalk (Opens 3D View directly)
        findViewById<Button>(R.id.btnDash3DView).setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            intent.putExtra("OPEN_3D", true)
            startActivity(intent)
        }

        // Trusted Contacts
        findViewById<Button>(R.id.btnDashContacts).setOnClickListener {
            startActivity(Intent(this, ContactsActivity::class.java))
        }

        // AI Assistant
        findViewById<Button>(R.id.btnDashAi).setOnClickListener {
            startActivity(Intent(this, AiAssistantActivity::class.java))
        }

        // Share Live GPS Location
        findViewById<Button>(R.id.btnDashLocation).setOnClickListener {
            val mapUrl = buildGoogleMapsUrl(currentLat, currentLon)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                    Intent.EXTRA_TEXT,
                    "SafeWalk Live Location: I am currently walking here. Track me live on Google Maps:\n$mapUrl"
                )
            }
            startActivity(Intent.createChooser(share, "Share Live Location"))
        }

        // Emergency History
        findViewById<Button>(R.id.btnDashHistory).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }

        // Logout
        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            finish()
        }
    }

    private fun buildGoogleMapsUrl(lat: Double, lon: Double): String {
        return StringBuilder()
            .append("https://")
            .append("maps.")
            .append("https://google.com")
            .append("?q=")
            .append(lat)
            .append(",")
            .append(lon)
            .toString()
    }

    private fun setupLiveGps() {
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                val lastLoc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                lastLoc?.let {
                    currentLat = it.latitude
                    currentLon = it.longitude
                }
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 2f, this)
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 2f, this)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        currentLat = location.latitude
        currentLon = location.longitude
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            val g = sqrt(
                (event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]).toDouble()
            )
            if (g > 25.0 && System.currentTimeMillis() - lastFallTime > 15000) {
                lastFallTime = System.currentTimeMillis()
                var cancelled = false
                val dlg = AlertDialog.Builder(this)
                    .setTitle("Phone Fall Detected!")
                    .setMessage("Sending SOS alert to your Trusted Contacts in 5 seconds...")
                    .setNegativeButton("I'm Safe (Cancel)") { _, _ -> cancelled = true }
                    .setCancelable(false)
                    .show()

                Handler(Looper.getMainLooper()).postDelayed({
                    if (!cancelled) {
                        dlg.dismiss()
                        sendSosAlert("Phone Fall Detected")
                    }
                }, 5000)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun sendSosAlert(reason: String) {
        val prefs = getSharedPreferences("SafeWalkPrefs", Context.MODE_PRIVATE)
        val contacts = prefs.getStringSet("contacts_set", emptySet()) ?: emptySet()
        if (contacts.isEmpty()) {
            Toast.makeText(this, "Please add Trusted Contacts first!", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, ContactsActivity::class.java))
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.SEND_SMS), 101)
            Toast.makeText(this, "Please allow SMS permission and tap SOS again!", Toast.LENGTH_LONG).show()
            return
        }

        val mapLink = buildGoogleMapsUrl(currentLat, currentLon)
        val msg = "EMERGENCY SOS from Hadia Javed (SafeWalk)! I need help ($reason). Live GPS Location: $mapLink"
        var notifiedCount = 0

        for (entry in contacts) {
            val rawPhone = entry.substringAfter("-").trim()
            val cleanPhone = rawPhone.replace(Regex("[^0-9+]"), "")

            if (cleanPhone.isNotEmpty()) {
                try {
                    @Suppress("DEPRECATION")
                    val sms = SmsManager.getDefault()
                    sms.sendTextMessage(cleanPhone, null, msg, null, null)
                    notifiedCount++
                } catch (e: Exception) {
                    val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("smsto:$cleanPhone")
                        putExtra("sms_body", msg)
                    }
                    startActivity(smsIntent)
                    notifiedCount++
                }
            }
        }

        val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()).lowercase()
        tvLastAlert.text = "Last alert sent: $dateStr ($notifiedCount contacts)"

        // Save Card Data for HistoryActivity
        val oldHistory = prefs.getStringSet("sos_history_cards", emptySet())?.toMutableSet() ?: mutableSetOf()
        val record = "${System.currentTimeMillis()}|SOS Alert|$dateStr|$notifiedCount"
        oldHistory.add(record)
        prefs.edit().putStringSet("sos_history_cards", oldHistory).apply()

        Toast.makeText(this, "SOS Alert Sent to $notifiedCount Contact(s) with Live Location!", Toast.LENGTH_LONG).show()
    }
}
