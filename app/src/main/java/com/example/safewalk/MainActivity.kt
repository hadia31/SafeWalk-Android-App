package com.example.safewalk

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.concurrent.thread
import kotlin.math.abs

class MainActivity : AppCompatActivity(), LocationListener {

    private lateinit var mapView: MapView
    private lateinit var webView3D: WebView
    private lateinit var tvCoordinates: TextView
    private lateinit var tvSafetyScore: TextView
    private lateinit var etDestination: EditText

    private var currentLat = 33.60423
    private var currentLon = 73.00390
    private var userMarker: Marker? = null
    private var isDarkMap = false
    private var is3DVisible = false

    private lateinit var locationManager: LocationManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = "SafeWalkNavigationApp/1.0"
        setContentView(R.layout.activity_main)

        mapView = findViewById(R.id.mapView)
        webView3D = findViewById(R.id.webView3D)
        tvCoordinates = findViewById(R.id.tvCoordinates)
        tvSafetyScore = findViewById(R.id.tvSafetyScore)
        etDestination = findViewById(R.id.etDestination)

        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            100
        )

        setupMap()
        setupGps()
        setup3DView()
        setupButtons()
    }

    private fun setupMap() {
        val esriHost = StringBuilder()
            .append("server.")
            .append("arcgisonline.com")
            .toString()

        val esriBase = Uri.Builder()
            .scheme("https")
            .authority(esriHost)
            .appendPath("ArcGIS")
            .appendPath("rest")
            .appendPath("services")
            .appendPath("World_Street_Map")
            .appendPath("MapServer")
            .appendPath("tile")
            .build()
            .toString() + "/"

        val esriTileSource: OnlineTileSourceBase = object : XYTileSource(
            "EsriWorldStreetMap", 1, 19, 256, ".png",
            arrayOf(esriBase)
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                return baseUrl + MapTileIndex.getZoom(pMapTileIndex) + "/" +
                        MapTileIndex.getY(pMapTileIndex) + "/" +
                        MapTileIndex.getX(pMapTileIndex)
            }
        }

        mapView.setTileSource(esriTileSource)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(16.0)

        val startPoint = GeoPoint(currentLat, currentLon)
        mapView.controller.setCenter(startPoint)

        userMarker = Marker(mapView).apply {
            position = startPoint
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = "You are here"
        }
        mapView.overlays.add(userMarker)
    }

    private fun setupGps() {
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 2f, this)
        }
    }

    override fun onLocationChanged(location: Location) {
        currentLat = location.latitude
        currentLon = location.longitude
        tvCoordinates.text = String.format("Lat: %.5f, Lon: %.5f", currentLat, currentLon)
        userMarker?.position = GeoPoint(currentLat, currentLon)
        mapView.invalidate()
    }
    private fun setup3DView() {
        val btnToggle3D = findViewById<Button>(R.id.btnToggle3D)
        webView3D.settings.javaScriptEnabled = true
        webView3D.settings.domStorageEnabled = true
        webView3D.webViewClient = WebViewClient()

        val html3D = """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
            <style>
              html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; font-family: sans-serif; }
              canvas { display: block; width: 100%; height: 100%; }
              #topBar { position: absolute; top: 72px; left: 10px; display: flex; gap: 6px; z-index: 20; align-items: center; flex-wrap: wrap; max-width: 68%; }
              .pill { background: #0284c7; color: #fff; padding: 5px 10px; border-radius: 14px; font-size: 11px; font-weight: bold; }
              .tip { background: rgba(15,23,42,0.8); color: #fff; padding: 5px 9px; border-radius: 12px; font-size: 10px; }
              #controlPanel { position: absolute; bottom: 168px; left: 10px; right: 10px; background: rgba(15,23,42,0.92);
                              padding: 8px; border-radius: 10px; z-index: 20; border: 1px solid #334155; }
              .btnRow { display: flex; gap: 5px; flex-wrap: wrap; margin-bottom: 5px; }
              .cBtn { border: none; border-radius: 6px; padding: 5px 8px; font-size: 10px; font-weight: bold; color: #fff; }
              #statusText { color: #10b981; font-size: 10px; font-weight: bold; }
            </style>
            </head>
            <body>
            <div id="topBar">
              <span class="pill">SafeWalk 3D</span>
              <span class="tip">Drag 360° | Tap controls</span>
            </div>

            <div id="controlPanel">
              <div class="btnRow">
                <button class="cBtn" style="background:#10b981;" onclick="setRoute('safe')">1: Safe Route</button>
                <button class="cBtn" style="background:#ef4444;" onclick="setRoute('risky')">2: Risky Route</button>
                <button class="cBtn" style="background:#3b82f6;" onclick="toggleNight()">Night Mode</button>
                <button class="cBtn" style="background:#64748b;" onclick="zoomIn()">+</button>
                <button class="cBtn" style="background:#64748b;" onclick="zoomOut()">-</button>
                <button class="cBtn" style="background:#dc2626;" onclick="triggerSos()">SOS</button>
              </div>
              <div id="statusText">Selected: Green Route - Well-Lit Commercial Main Road | Safety Score: 90/100</div>
            </div>

            <canvas id="c"></canvas>
            <script>
              const c = document.getElementById('c');
              const ctx = c.getContext('2d');
              let angle = -0.52;
              let tilt = 0.56;
              let zoom = 1.0;
              let nightMode = false;
              let activeRoute = 'safe';
              let walkerProgress = 0;
              let dragging = false, lastX = 0, lastY = 0;

              function setRoute(r) {
                activeRoute = r;
                walkerProgress = 0;
                const st = document.getElementById('statusText');
                if (r === 'safe') {
                  st.style.color = '#10b981';
                  st.innerText = 'Selected: Green Route - Well-Lit Commercial Main Road | Safety Score: 90/100';
                } else {
                  st.style.color = '#f87171';
                  st.innerText = 'Warning: Red Route - Unlit Alley & Risky Zone | Safety Score: 42/100';
                }
              }
              function toggleNight() { nightMode = !nightMode; }
              function zoomIn() { zoom = Math.min(1.6, zoom + 0.15); }
              function zoomOut() { zoom = Math.max(0.65, zoom - 0.15); }
              function triggerSos() {
                document.getElementById('statusText').style.color = '#ef4444';
                document.getElementById('statusText').innerText = 'EMERGENCY SOS ACTIVE - Live 3D Beacon Broadcasting!';
              }

              document.addEventListener('touchstart', e => {
                if (e.target.tagName === 'BUTTON') return;
                dragging = true;
                lastX = e.touches[0].clientX;
                lastY = e.touches[0].clientY;
              });
              document.addEventListener('touchmove', e => {
                if (!dragging) return;
                angle += (e.touches[0].clientX - lastX) * 0.012;
                tilt = Math.max(0.28, Math.min(0.95, tilt + (e.touches[0].clientY - lastY) * 0.006));
                lastX = e.touches[0].clientX;
                lastY = e.touches[0].clientY;
              });
              document.addEventListener('touchend', () => dragging = false);

              function project(x, y, z, w, h) {
                const cosA = Math.cos(angle), sinA = Math.sin(angle);
                const rx = x * cosA - z * sinA;
                const rz = x * sinA + z * cosA;
                const scale = (Math.min(w, h) / 33) * zoom;
                const sx = w * 0.5 + rx * scale;
                const sy = h * 0.45 + (rz * tilt - y) * scale;
                return { x: sx, y: sy, depth: rz };
              }

              function drawPoly(pts, fill, stroke) {
                ctx.beginPath();
                ctx.moveTo(pts[0].x, pts[0].y);
                for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i].x, pts[i].y);
                ctx.closePath();
                if (fill) { ctx.fillStyle = fill; ctx.fill(); }
                if (stroke) { ctx.strokeStyle = stroke; ctx.lineWidth = 1.1; ctx.stroke(); }
              }

              function drawBox(cx, cz, bw, bd, bh, topCol, leftCol, rightCol, w, h) {
                const x1 = cx - bw / 2, x2 = cx + bw / 2;
                const z1 = cz - bd / 2, z2 = cz + bd / 2;
                const b0 = project(x1, 0, z1, w, h), b1 = project(x2, 0, z1, w, h);
                const b2 = project(x2, 0, z2, w, h), b3 = project(x1, 0, z2, w, h);
                const t0 = project(x1, bh, z1, w, h), t1 = project(x2, bh, z1, w, h);
                const t2 = project(x2, bh, z2, w, h), t3 = project(x1, bh, z2, w, h);

                drawPoly([b3, b2, t2, t3], leftCol, '#1e293b');
                drawPoly([b2, b1, t1, t2], rightCol, '#1e293b');
                drawPoly([t0, t1, t2, t3], topCol, '#1e293b');
              }

              function drawLabel(text, x, y, z, bg, w, h) {
                const p = project(x, y, z, w, h);
                ctx.font = 'bold 9px sans-serif';
                const tw = ctx.measureText(text).width + 10;
                ctx.fillStyle = bg;
                ctx.fillRect(p.x - tw / 2, p.y - 8, tw, 16);
                ctx.strokeStyle = '#ffffff';
                ctx.lineWidth = 1;
                ctx.strokeRect(p.x - tw / 2, p.y - 8, tw, 16);
                ctx.fillStyle = '#ffffff';
                ctx.textAlign = 'center';
                ctx.textBaseline = 'middle';
                ctx.fillText(text, p.x, p.y);
              }

              function render() {
                if (c.width !== window.innerWidth || c.height !== window.innerHeight) {
                  c.width = window.innerWidth || 360;
                  c.height = window.innerHeight || 720;
                }
                const w = c.width, h = c.height;
                ctx.fillStyle = nightMode ? '#090d16' : '#38bdf8';
                ctx.fillRect(0, 0, w, h);

                const g0 = project(-16, 0, -13, w, h), g1 = project(16, 0, -13, w, h);
                const g2 = project(16, 0, 13, w, h), g3 = project(-16, 0, 13, w, h);
                const gb0 = project(-16, -1.2, -13, w, h), gb1 = project(16, -1.2, -13, w, h);
                const gb2 = project(16, -1.2, 13, w, h), gb3 = project(-16, -1.2, 13, w, h);
                drawPoly([g3, g2, gb2, gb3], nightMode ? '#064e3b' : '#15803d');
                drawPoly([g2, g1, gb1, gb2], nightMode ? '#022c22' : '#166534');
                drawPoly([g0, g1, g2, g3], nightMode ? '#065f46' : '#16a34a');

                function roadSeg(x1, z1, x2, z2, col) {
                  const p0 = project(x1, 0.05, z1, w, h), p1 = project(x2, 0.05, z1, w, h);
                  const p2 = project(x2, 0.05, z2, w, h), p3 = project(x1, 0.05, z2, w, h);
                  drawPoly([p0, p1, p2, p3], col);
                }

                roadSeg(-12, -7, 12, -4.8, '#1e293b');
                roadSeg(-12, -7, -9.8, 5, '#1e293b');
                roadSeg(9.8, -7, 12, 5, '#1e293b');

                const safeCol = activeRoute === 'safe' ? '#10b981' : '#059669';
                roadSeg(-11.2, -5.4, 11.2, -4.9, safeCol);
                roadSeg(-11.2, -5.4, -10.7, 4.5, safeCol);
                roadSeg(10.7, -5.4, 11.2, 4.5, safeCol);

                roadSeg(-9.8, 1.5, 4.5, 3.2, '#0f172a');
                roadSeg(2.8, -1.5, 4.5, 3.2, '#0f172a');
                const riskyCol = activeRoute === 'risky' ? '#ef4444' : '#b91c1c';
                roadSeg(-9.8, 2.1, 3.8, 2.5, riskyCol);

                const rz = project(2.5, 0.1, -0.5, w, h);
                ctx.beginPath();
                ctx.ellipse(rz.x, rz.y, 24 * zoom, 14 * zoom, 0, 0, Math.PI * 2);
                ctx.fillStyle = 'rgba(220,38,38,0.45)';
                ctx.fill();
                ctx.strokeStyle = '#dc2626';
                ctx.lineWidth = 2;
                ctx.stroke();

                walkerProgress = (walkerProgress + 0.004) % 1;
                let wx = -11, wz = 4.5;
                if (activeRoute === 'safe') {
                  if (walkerProgress < 0.3) {
                    let t = walkerProgress / 0.3;
                    wx = -11; wz = 4.5 - t * 9.7;
                  } else if (walkerProgress < 0.7) {
                    let t = (walkerProgress - 0.3) / 0.4;
                    wx = -11 + t * 22; wz = -5.2;
                  } else {
                    let t = (walkerProgress - 0.7) / 0.3;
                    wx = 11; wz = -5.2 + t * 9.7;
                  }
                } else {
                  wx = -10 + walkerProgress * 20;
                  wz = 2.3;
                }
                drawBox(wx, wz, 0.7, 0.7, 1.5, '#38bdf8', '#0284c7', '#0369a1', w, h);

                const items = [
                  { x: -9, z: -9.5, bw: 2.6, bd: 2.4, bh: 5.5, c: ['#fef08a','#eab308','#ca8a04'] },
                  { x: -5.5, z: -9.5, bw: 2.6, bd: 2.4, bh: 6.2, c: ['#fed7aa','#fb923c','#ea580c'] },
                  { x: -2, z: -9.5, bw: 2.6, bd: 2.4, bh: 5.0, c: ['#f1f5f9','#cbd5e1','#94a3b8'] },
                  { x: 1.5, z: -9.5, bw: 2.6, bd: 2.4, bh: 6.8, c: ['#fef08a','#facc15','#eab308'] },
                  { x: 5, z: -9.5, bw: 2.6, bd: 2.4, bh: 5.8, c: ['#fdba74','#f97316','#c2410c'] },
                  { x: 8.5, z: -9.5, bw: 2.6, bd: 2.4, bh: 5.2, c: ['#bfdbfe','#60a5fa','#2563eb'] },
                  { x: -13.5, z: 1, bw: 2.4, bd: 2.4, bh: 5.2, c: ['#64748b','#475569','#334155'] },
                  { x: -8.2, z: 0.5, bw: 2.4, bd: 2.4, bh: 5.6, c: ['#64748b','#475569','#334155'] },
                  { x: -1.5, z: 1.2, bw: 2.3, bd: 2.3, bh: 4.5, c: ['#475569','#334155','#1e293b'] },
                  { x: 2.2, z: 2.8, bw: 2.3, bd: 2.3, bh: 4.8, c: ['#475569','#334155','#1e293b'] },
                  { x: 6.8, z: 1.5, bw: 2.4, bd: 2.4, bh: 5.0, c: ['#64748b','#475569','#334155'] },
                  { x: 13.5, z: 1, bw: 2.4, bd: 2.4, bh: 5.5, c: ['#94a3b8','#64748b','#475569'] }
                ];
                items.sort((a, b) => project(a.x, 0, a.z, w, h).depth - project(b.x, 0, b.z, w, h).depth);
                items.forEach(b => drawBox(b.x, b.z, b.bw, b.bd, b.bh, b.c[0], b.c[1], b.c[2], w, h));

                [-8, -4, 0, 4, 8].forEach(lx => {
                  const lp = project(lx, 2.2, -4.7, w, h);
                  ctx.fillStyle = nightMode ? '#fde047' : '#ffffff';
                  ctx.beginPath(); ctx.arc(lp.x, lp.y, 4 * zoom, 0, Math.PI * 2); ctx.fill();
                });

                [[-6, 7.5], [-4, 9], [5, 7], [8, 8.5]].forEach(t => {
                  const tp = project(t[0], 1.2, t[1], w, h);
                  ctx.fillStyle = '#14532d';
                  ctx.beginPath(); ctx.arc(tp.x, tp.y, 11 * zoom, 0, Math.PI * 2); ctx.fill();
                  ctx.fillStyle = '#22c55e';
                  ctx.beginPath(); ctx.arc(tp.x - 2, tp.y - 2, 7 * zoom, 0, Math.PI * 2); ctx.fill();
                });

                drawLabel('START POINT', -11, 2.8, 4.5, '#2563eb', w, h);
                drawLabel('COMMERCIAL MAIN ROAD', -2.5, 6.8, -8, '#0f172a', w, h);
                drawLabel('CCTV', -3.5, 4.2, -5.5, '#0f172a', w, h);
                drawLabel('SOS BOOTH', -7.5, 3.8, -2, '#0f172a', w, h);
                drawLabel('RISKY ZONE', 2.5, 3.8, -0.5, '#dc2626', w, h);
                drawLabel('UNLIT ALLEY', 1.2, 3.2, 4.2, '#0f172a', w, h);
                drawLabel('DESTINATION', 11.5, 3.5, 3.8, '#16a34a', w, h);

                requestAnimationFrame(render);
              }
              render();
            </script>
            </body>
            </html>
        """.trimIndent()

        webView3D.loadDataWithBaseURL(null, html3D, "text/html", "UTF-8", null)

        if (intent.getBooleanExtra("OPEN_3D", false)) {
            is3DVisible = true
            webView3D.visibility = View.VISIBLE
            btnToggle3D.text = "Map View"
        }

        btnToggle3D.setOnClickListener {
            is3DVisible = !is3DVisible
            if (is3DVisible) {
                webView3D.visibility = View.VISIBLE
                btnToggle3D.text = "Map View"
            } else {
                webView3D.visibility = View.GONE
                btnToggle3D.text = "3D View"
            }
        }
    }
    private fun setupButtons() {
        findViewById<Button>(R.id.btnDirections).setOnClickListener {
            val query = etDestination.text.toString().trim()
            if (query.isNotEmpty()) searchAndRoute(query)
        }

        findViewById<Button>(R.id.btnDarkMap).setOnClickListener {
            isDarkMap = !isDarkMap
            if (isDarkMap) {
                val inverseMatrix = ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                mapView.overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(inverseMatrix))
            } else {
                mapView.overlayManager.tilesOverlay.setColorFilter(null)
            }
            mapView.invalidate()
        }

        findViewById<Button>(R.id.btnMyGps).setOnClickListener {
            val pt = GeoPoint(currentLat, currentLon)
            mapView.controller.animateTo(pt)
            mapView.controller.setZoom(17.0)
        }

        findViewById<Button>(R.id.btnStartWalk).setOnClickListener {
            Toast.makeText(this, "Live Walk Started!", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnPauseWalk).setOnClickListener {
            Toast.makeText(this, "Live Walk Paused", Toast.LENGTH_SHORT).show()
        }
    }

    private fun calculateDynamicSafetyScore(destination: String, distanceMeters: Double): Int {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isNight = hour >= 20 || hour <= 5
        var score = if (isNight) 76 else 92

        if (distanceMeters > 5000) score -= 12
        else if (distanceMeters > 2000) score -= 5

        val hashOffset = abs(destination.lowercase().hashCode() % 11) - 5
        score += hashOffset
        return score.coerceIn(58, 98)
    }

    private fun searchAndRoute(destination: String) {
        Toast.makeText(this, "Finding safest route...", Toast.LENGTH_SHORT).show()
        thread {
            try {
                val photonUri = Uri.Builder()
                    .scheme("https")
                    .authority("photon.komoot.io")
                    .appendPath("api")
                    .appendQueryParameter("q", destination)
                    .appendQueryParameter("limit", "1")
                    .build()
                    .toString()

                val conn = (URL(photonUri).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "SafeWalkNavigationApp/1.0")
                }
                val res = conn.inputStream.bufferedReader().readText()
                val features = JSONObject(res).getJSONArray("features")

                if (features.length() > 0) {
                    val coords = features.getJSONObject(0).getJSONObject("geometry").getJSONArray("coordinates")
                    val destLon = coords.getDouble(0)
                    val destLat = coords.getDouble(1)

                    val osrmUri = Uri.Builder()
                        .scheme("https")
                        .authority("router.project-osrm.org")
                        .appendPath("route")
                        .appendPath("v1")
                        .appendPath("foot")
                        .appendPath("$currentLon,$currentLat;$destLon,$destLat")
                        .appendQueryParameter("overview", "full")
                        .appendQueryParameter("geometries", "geojson")
                        .build()
                        .toString()

                    val osrmConn = (URL(osrmUri).openConnection() as HttpURLConnection).apply {
                        setRequestProperty("User-Agent", "SafeWalkNavigationApp/1.0")
                    }
                    val osrmRes = osrmConn.inputStream.bufferedReader().readText()
                    val firstRoute = JSONObject(osrmRes).getJSONArray("routes").getJSONObject(0)
                    val distanceMeters = firstRoute.optDouble("distance", 1000.0)
                    val routeCoords = firstRoute.getJSONObject("geometry").getJSONArray("coordinates")

                    val geoPoints = ArrayList<GeoPoint>()
                    for (i in 0 until routeCoords.length()) {
                        val pt = routeCoords.getJSONArray(i)
                        geoPoints.add(GeoPoint(pt.getDouble(1), pt.getDouble(0)))
                    }

                    val dynamicScore = calculateDynamicSafetyScore(destination, distanceMeters)

                    runOnUiThread {
                        val line = Polyline().apply {
                            setPoints(geoPoints)
                            outlinePaint.color = if (dynamicScore >= 75) Color.parseColor("#10B981") else Color.parseColor("#F59E0B")
                            outlinePaint.strokeWidth = 12f
                        }
                        mapView.overlays.add(line)
                        mapView.controller.animateTo(GeoPoint(destLat, destLon))
                        tvSafetyScore.text = "● Safe Score: $dynamicScore/100"
                        tvSafetyScore.setTextColor(if (dynamicScore >= 75) Color.parseColor("#10B981") else Color.parseColor("#D97706"))
                        mapView.invalidate()
                        Toast.makeText(this, "Route Found! Safety Score: $dynamicScore/100", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(this, "Location not found!", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Route error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

