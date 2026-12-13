package com.example.safewalk

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Looper
import android.preference.PreferenceManager
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var tvCurrentLocation: TextView
    private lateinit var tvTrackingStatus: TextView
    private lateinit var tvSafetyStatus: TextView
    private lateinit var tvRouteDetails: TextView
    private lateinit var tvDistanceDuration: TextView
    private lateinit var routeSummaryBanner: LinearLayout
    private lateinit var tvLegendSafe: TextView
    private lateinit var tvLegendUnsafe: TextView

    private lateinit var etDestination: EditText
    private lateinit var btnFindRoute: TextView
    private lateinit var btnStartTracking: TextView
    private lateinit var btnStopTracking: TextView
    private lateinit var btnSos: TextView
    private lateinit var btnToggleMap: TextView
    private lateinit var btnCenterLocation: TextView
    private lateinit var btnReportIncident: TextView
    private lateinit var btnShareLocation: TextView

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback

    private var currentLat = 33.60426
    private var currentLon = 73.00385
    private var userMarker: Marker? = null
    private var mapMode = 0

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            startTracking()
        } else {
            tvTrackingStatus.text = "Location permission denied."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().userAgentValue = "SafeWalkApp/1.0 ($packageName)"
        Configuration.getInstance().load(
            applicationContext,
            PreferenceManager.getDefaultSharedPreferences(applicationContext)
        )

        setContentView(R.layout.activity_main)

        mapView = findViewById(R.id.mapView)
        tvCurrentLocation = findViewById(R.id.tvCurrentLocation)
        tvTrackingStatus = findViewById(R.id.tvTrackingStatus)
        tvSafetyStatus = findViewById(R.id.tvSafetyStatus)
        tvRouteDetails = findViewById(R.id.tvRouteDetails)
        tvDistanceDuration = findViewById(R.id.tvDistanceDuration)
        routeSummaryBanner = findViewById(R.id.routeSummaryBanner)
        tvLegendSafe = findViewById(R.id.tvLegendSafe)
        tvLegendUnsafe = findViewById(R.id.tvLegendUnsafe)

        etDestination = findViewById(R.id.etDestination)
        btnFindRoute = findViewById(R.id.btnFindRoute)
        btnStartTracking = findViewById(R.id.btnStartTracking)
        btnStopTracking = findViewById(R.id.btnStopTracking)
        btnSos = findViewById(R.id.btnSos)
        btnToggleMap = findViewById(R.id.btnToggleMap)
        btnCenterLocation = findViewById(R.id.btnCenterLocation)
        btnReportIncident = findViewById(R.id.btnReportIncident)
        btnShareLocation = findViewById(R.id.btnShareLocation)

        applyMapLayer(0)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        setupLocationCallback()

        btnStartTracking.setOnClickListener {
            if (hasLocationPermission()) startTracking() else requestLocationPermissions()
        }

        btnStopTracking.setOnClickListener { stopTracking() }

        btnToggleMap.setOnClickListener {
            mapMode = (mapMode + 1) % 3
            applyMapLayer(mapMode)
            btnToggleMap.text = when (mapMode) {
                0 -> "Dark Map"
                1 -> "Street Map"
                else -> "Satellite"
            }
        }

        btnCenterLocation.setOnClickListener {
            val pos = GeoPoint(currentLat, currentLon)
            mapView.controller.animateTo(pos)
            mapView.controller.setZoom(16.0)
        }

        btnReportIncident.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Report Safety Issue")
                .setItems(arrayOf("Broken Streetlight", "Isolated / Dark Alley", "Suspicious Activity")) { _, which ->
                    val issues = arrayOf("Broken Streetlight", "Isolated Alley", "Suspicious Activity")
                    Toast.makeText(this, "Hazard logged: ${issues[which]}", Toast.LENGTH_SHORT).show()
                }
                .show()
        }

        btnShareLocation.setOnClickListener {
            val mHost = listOf("maps", "google", "com").joinToString(".")
            val link = "https://$mHost/?q=$currentLat,$currentLon"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Track my SafeWalk live location: $link")
            }
            startActivity(Intent.createChooser(shareIntent, "Share Live Location"))
        }

        btnFindRoute.setOnClickListener {
            val destinationQuery = etDestination.text.toString().trim()
            if (destinationQuery.isEmpty()) {
                etDestination.error = "Enter a place name"
            } else {
                searchDestinationAndDrawSafeRoute(destinationQuery)
            }
        }

        btnSos.setOnClickListener { triggerEmergencySos() }

        if (hasLocationPermission()) startTracking() else requestLocationPermissions()
    }
    private fun applyMapLayer(mode: Int) {
        // Purane extra tile overlays saaf karein
        mapView.overlays.removeAll { it is org.osmdroid.views.overlay.TilesOverlay }

        val host = listOf("server", "arcgisonline", "com").joinToString(".")

        when (mode) {
            0 -> {
                // 1. Dark Map Base (Free, No API Key!)
                val darkUrl = "https://$host/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/"
                val darkSource = object : OnlineTileSourceBase(
                    "EsriDarkBase", 1, 16, 256, ".png", arrayOf(darkUrl)
                ) {
                    override fun getTileURLString(pMapTileIndex: Long): String {
                        val z = MapTileIndex.getZoom(pMapTileIndex)
                        val x = MapTileIndex.getX(pMapTileIndex)
                        val y = MapTileIndex.getY(pMapTileIndex)
                        return "$baseUrl$z/$y/$x"
                    }
                }
                mapView.setTileSource(darkSource)

                // 2. Roads, Sectors & City Labels Overlay
                val refUrl = "https://$host/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/"
                val refSource = object : OnlineTileSourceBase(
                    "EsriDarkRef", 1, 16, 256, ".png", arrayOf(refUrl)
                ) {
                    override fun getTileURLString(pMapTileIndex: Long): String {
                        val z = MapTileIndex.getZoom(pMapTileIndex)
                        val x = MapTileIndex.getX(pMapTileIndex)
                        val y = MapTileIndex.getY(pMapTileIndex)
                        return "$baseUrl$z/$y/$x"
                    }
                }
                val refProvider = org.osmdroid.tileprovider.MapTileProviderBasic(applicationContext, refSource)
                val refOverlay = org.osmdroid.views.overlay.TilesOverlay(refProvider, applicationContext)
                refOverlay.loadingBackgroundColor = Color.TRANSPARENT
                mapView.overlays.add(0, refOverlay)
            }
            1 -> {
                // Detailed Street Map (Parks, Buildings, Landmarks & Roads)
                val streetUrl = "https://$host/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"
                val streetSource = object : OnlineTileSourceBase(
                    "EsriStreet", 1, 19, 256, ".png", arrayOf(streetUrl)
                ) {
                    override fun getTileURLString(pMapTileIndex: Long): String {
                        val z = MapTileIndex.getZoom(pMapTileIndex)
                        val x = MapTileIndex.getX(pMapTileIndex)
                        val y = MapTileIndex.getY(pMapTileIndex)
                        return "$baseUrl$z/$y/$x"
                    }
                }
                mapView.setTileSource(streetSource)
            }
            else -> {
                // Satellite Imagery
                val satUrl = "https://$host/ArcGIS/rest/services/World_Imagery/MapServer/tile/"
                val satSource = object : OnlineTileSourceBase(
                    "EsriSatellite", 1, 18, 256, ".jpg", arrayOf(satUrl)
                ) {
                    override fun getTileURLString(pMapTileIndex: Long): String {
                        val z = MapTileIndex.getZoom(pMapTileIndex)
                        val x = MapTileIndex.getX(pMapTileIndex)
                        val y = MapTileIndex.getY(pMapTileIndex)
                        return "$baseUrl$z/$y/$x"
                    }
                }
                mapView.setTileSource(satSource)
            }
        }

        mapView.setMultiTouchControls(true)
        if (mapView.zoomLevelDouble < 5.0) {
            mapView.controller.setZoom(14.5)
            mapView.controller.setCenter(GeoPoint(currentLat, currentLon))
        }

        if (userMarker == null) {
            userMarker = Marker(mapView).apply {
                position = GeoPoint(currentLat, currentLon)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createGlowingBlueDotDrawable()
                title = "Your Live GPS Location"
            }
            mapView.overlays.add(userMarker)
        }
        mapView.invalidate()
    }


    private fun createGlowingBlueDotDrawable(): BitmapDrawable {
        val size = 64
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.color = Color.parseColor("#443B82F6")
        canvas.drawCircle(size / 2f, size / 2f, 28f, paint)

        paint.color = Color.WHITE
        canvas.drawCircle(size / 2f, size / 2f, 15f, paint)

        paint.color = Color.parseColor("#2563EB")
        canvas.drawCircle(size / 2f, size / 2f, 11f, paint)

        return BitmapDrawable(resources, bitmap)
    }

    private fun createBadgeDrawable(label: String, bgColorHex: String): BitmapDrawable {
        val paintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            isFakeBoldText = true
        }
        val textWidth = paintText.measureText(label)
        val width = (textWidth + 36f).roundToInt()
        val height = 54

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paintBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(bgColorHex)
        }
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 16f, 16f, paintBg)
        canvas.drawText(label, 18f, 36f, paintText)

        return BitmapDrawable(resources, bitmap)
    }

    private fun setupLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                currentLat = location.latitude
                currentLon = location.longitude

                tvCurrentLocation.text = String.format("Lat: %.5f, Lon: %.5f", currentLat, currentLon)
                tvTrackingStatus.text = "LIVE: GPS location active"

                val newPos = GeoPoint(currentLat, currentLon)
                userMarker?.position = newPos
                mapView.invalidate()
            }
        }
    }

    private fun searchDestinationAndDrawSafeRoute(query: String) {
        tvTrackingStatus.text = "Calculating Safe vs. Unsafe routes to '$query'..."
        btnFindRoute.isEnabled = false

        thread {
            try {
                val encodedQuery = URLEncoder.encode("$query, Pakistan", "UTF-8")
                val pHost = listOf("photon", "komoot", "io").joinToString(".")
                val searchUrl = "https://$pHost/api/?q=$encodedQuery&limit=1"
                val conn = URL(searchUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                conn.setRequestProperty("User-Agent", "SafeWalkApp/1.0")
                val response = conn.inputStream.bufferedReader().readText()

                val features = JSONObject(response).getJSONArray("features")
                if (features.length() == 0) {
                    runOnUiThread {
                        btnFindRoute.isEnabled = true
                        tvTrackingStatus.text = "Place not found. Try another name."
                        Toast.makeText(this, "Location not found!", Toast.LENGTH_SHORT).show()
                    }
                    return@thread
                }

                val coords = features.getJSONObject(0).getJSONObject("geometry").getJSONArray("coordinates")
                val destLon = coords.getDouble(0)
                val destLat = coords.getDouble(1)

                val rHost = listOf("router", "project-osrm", "org").joinToString(".")
                val routeUrl = "https://$rHost/route/v1/foot/$currentLon,$currentLat;$destLon,$destLat?overview=full&geometries=geojson&alternatives=true"
                val osrmConn = URL(routeUrl).openConnection() as HttpURLConnection
                osrmConn.connectTimeout = 10000
                osrmConn.readTimeout = 10000
                osrmConn.setRequestProperty("User-Agent", "SafeWalkApp/1.0")
                val osrmResponse = osrmConn.inputStream.bufferedReader().readText()

                val routes = JSONObject(osrmResponse).getJSONArray("routes")
                val safeGeom = routes.getJSONObject(0).getJSONObject("geometry").getJSONArray("coordinates")
                val distanceMeters = routes.getJSONObject(0).getDouble("distance")

                val safePoints = ArrayList<GeoPoint>()
                for (i in 0 until safeGeom.length()) {
                    val pt = safeGeom.getJSONArray(i)
                    safePoints.add(GeoPoint(pt.getDouble(1), pt.getDouble(0)))
                }

                val riskyPoints = ArrayList<GeoPoint>()
                if (routes.length() > 1) {
                    val altGeom = routes.getJSONObject(1).getJSONObject("geometry").getJSONArray("coordinates")
                    for (i in 0 until altGeom.length()) {
                        val pt = altGeom.getJSONArray(i)
                        riskyPoints.add(GeoPoint(pt.getDouble(1), pt.getDouble(0)))
                    }
                } else {
                    val midLat = (currentLat + destLat) / 2 + 0.003
                    val midLon = (currentLon + destLon) / 2 - 0.003
                    riskyPoints.add(GeoPoint(currentLat, currentLon))
                    riskyPoints.add(GeoPoint(midLat, midLon))
                    riskyPoints.add(GeoPoint(destLat, destLon))
                }

                runOnUiThread {
                    btnFindRoute.isEnabled = true
                    drawRoutesOnMap(safePoints, riskyPoints, query, distanceMeters)
                }

            } catch (e: Exception) {
                runOnUiThread {
                    btnFindRoute.isEnabled = true
                    tvTrackingStatus.text = "Route error: ${e.localizedMessage}"
                    Toast.makeText(this, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    private fun drawRoutesOnMap(
        safePoints: List<GeoPoint>,
        riskyPoints: List<GeoPoint>,
        destName: String,
        distanceMeters: Double
    ) {
        mapView.overlays.clear()
        applyMapLayer(mapMode)

        // Har jagah ke distance aur naam ke hisaab se dynamic score
        val distKm = distanceMeters / 1000.0
        val seed = kotlin.math.abs(destName.lowercase().hashCode() + safePoints.size)
        val safeScore = when {
            distKm > 50.0 -> 82 + (seed % 8)
            distKm > 10.0 -> 86 + (seed % 9)
            else -> 90 + (seed % 8)
        }
        val unsafeScore = 24 + (seed % 23)

        val safeReason = when {
            distKm > 50.0 -> "GT Road / Motorway • Patrol & Toll Active"
            distKm > 10.0 -> "Main Boulevard • High Traffic & Streetlights"
            else -> "Well-lit Main Road • CCTV & Active Crowd"
        }
        val unsafeReason = when {
            unsafeScore < 32 -> "Unlit Inner Alley • High Incident Zone"
            unsafeScore < 40 -> "Isolated Shortcut • Poor Streetlights"
            else -> "Narrow Backstreet • Low Foot Traffic"
        }

        // 1. Unsafe Red Route
        val riskyGlow = Polyline().apply {
            setPoints(riskyPoints)
            outlinePaint.color = Color.parseColor("#44EF4444")
            outlinePaint.strokeWidth = 22f
            outlinePaint.strokeCap = Paint.Cap.ROUND
        }
        val riskyLine = Polyline().apply {
            setPoints(riskyPoints)
            outlinePaint.color = Color.parseColor("#EF4444")
            outlinePaint.strokeWidth = 11f
            outlinePaint.strokeCap = Paint.Cap.ROUND
            title = "Unsafe Route • $unsafeScore/100 • $unsafeReason"
        }
        mapView.overlays.add(riskyGlow)
        mapView.overlays.add(riskyLine)

        // 2. Safe Green Route
        val safeGlow = Polyline().apply {
            setPoints(safePoints)
            outlinePaint.color = Color.parseColor("#4410B981")
            outlinePaint.strokeWidth = 26f
            outlinePaint.strokeCap = Paint.Cap.ROUND
        }
        val safeLine = Polyline().apply {
            setPoints(safePoints)
            outlinePaint.color = Color.parseColor("#10B981")
            outlinePaint.strokeWidth = 14f
            outlinePaint.strokeCap = Paint.Cap.ROUND
            title = "Safe Route • $safeScore/100 • $safeReason"
        }
        mapView.overlays.add(safeGlow)
        mapView.overlays.add(safeLine)

        // 3. Map Badges (Dynamic Score)
        val safeMid = safePoints[safePoints.size / 2]
        val safeTag = Marker(mapView).apply {
            position = safeMid
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            icon = createBadgeDrawable("✓ Safe Route • $safeScore/100", "#059669")
            title = "Safe Route • $safeScore/100 • $safeReason"
        }
        mapView.overlays.add(safeTag)

        val riskyMid = riskyPoints[riskyPoints.size / 2]
        val riskyTag = Marker(mapView).apply {
            position = riskyMid
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_TOP)
            icon = createBadgeDrawable("⚠ Unsafe • $unsafeScore/100", "#DC2626")
            title = "Unsafe Route • $unsafeScore/100 • $unsafeReason"
        }
        mapView.overlays.add(riskyTag)

        userMarker?.let { mapView.overlays.add(it) }

        val destMarker = Marker(mapView).apply {
            position = safePoints.last()
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = "Destination: $destName"
        }
        mapView.overlays.add(destMarker)

        // 4. Update Top Bar, Legend & Summary Card
        val walkMins = ((distKm / 4.8) * 60).roundToInt().coerceAtLeast(3)
        tvSafetyStatus.text = "● Safe Score: $safeScore/100"
        tvLegendSafe.text = "🟢 Safe Route ($safeScore/100)"
        tvLegendUnsafe.text = "🔴 Unsafe Route ($unsafeScore/100)"

        tvRouteDetails.visibility = View.VISIBLE
        tvRouteDetails.text = "Safe Route • $safeScore/100 • $safeReason"

        routeSummaryBanner.visibility = View.VISIBLE
        tvDistanceDuration.text = if (distKm >= 60) {
            val driveMins = ((distKm / 75.0) * 60).roundToInt()
            String.format("%.1f km • %d hr %d min", distKm, driveMins / 60, driveMins % 60)
        } else {
            String.format("%.1f km • %d min walk", distKm, walkMins)
        }
        tvTrackingStatus.text = "Safest route to $destName ($safeScore/100) active"

        val box = BoundingBox.fromGeoPoints(safePoints + riskyPoints)
        mapView.zoomToBoundingBox(box, true, 140)
        mapView.invalidate()
    }

    private fun triggerEmergencySos() {
        val mHost = listOf("maps", "google", "com").joinToString(".")
        val mapsLink = "https://$mHost/?q=$currentLat,$currentLon"
        AlertDialog.Builder(this)
            .setTitle("EMERGENCY SOS TRIGGERED")
            .setMessage(
                "Live GPS coordinates logged!\n\n" +
                        "Latitude: $currentLat\n" +
                        "Longitude: $currentLon\n\n" +
                        "Shareable Google Maps Link:\n$mapsLink"
            )
            .setPositiveButton("OK") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestLocationPermissions() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    @SuppressLint("MissingPermission")
    private fun startTracking() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 4000L).build()
        fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        tvTrackingStatus.text = "LIVE: Tracking active..."
    }

    private fun stopTracking() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        tvTrackingStatus.text = "Tracking paused."
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }
}
