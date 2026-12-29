package com.example.car

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.Surface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.domain.model.GeoPoint
import com.example.domain.model.TruckPoiType
import com.example.navigation.SharedNavSnapshot
import kotlin.math.cos
import kotlin.math.sin

/**
 * Rendert die Cyber-Maps-X-Karte direkt auf das Android-Auto-Display (Surface).
 * Berücksichtigt Tag-/Nachtmodus (carContext.isDarkMode), visibleArea/stableArea
 * sowie Zoom-/Schwenk-Gesten.
 */
class CarMapSurfaceRenderer(
    private val carContext: CarContext,
) : SurfaceCallback, DefaultLifecycleObserver {

    private var surfaceContainer: SurfaceContainer? = null
    private var visibleArea: Rect? = null
    private var stableArea: Rect? = null
    private var currentSnapshot: SharedNavSnapshot = SharedNavSnapshot()
    private var zoomFactor: Float = 1.0f
    private var panOffsetX: Float = 0f
    private var panOffsetY: Float = 0f

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.5f }
    private val routeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 24f
    }
    private val routeCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 11f
    }
    private val altRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 8f
    }
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 24f
        isFakeBoldText = true
    }

    override fun onCreate(owner: LifecycleOwner) {
        runCatching {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        runCatching {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        }
        surfaceContainer = null
    }

    fun updateSnapshot(snapshot: SharedNavSnapshot) {
        currentSnapshot = snapshot
        renderFrame()
    }

    fun zoomIn() {
        zoomFactor = (zoomFactor * 1.35f).coerceAtMost(5.0f)
        renderFrame()
    }

    fun zoomOut() {
        zoomFactor = (zoomFactor / 1.35f).coerceAtLeast(0.5f)
        renderFrame()
    }

    fun recenter() {
        zoomFactor = 1.0f
        panOffsetX = 0f
        panOffsetY = 0f
        renderFrame()
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        this.surfaceContainer = surfaceContainer
        renderFrame()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea = visibleArea
        renderFrame()
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        this.stableArea = stableArea
        renderFrame()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        this.surfaceContainer = null
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        panOffsetX -= distanceX
        panOffsetY -= distanceY
        renderFrame()
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        zoomFactor = (zoomFactor * scaleFactor).coerceIn(0.5f, 5.0f)
        renderFrame()
    }

    private fun renderFrame() {
        val sc = surfaceContainer ?: return
        val surface: Surface = sc.surface ?: return
        if (!surface.isValid || sc.width <= 0 || sc.height <= 0) return

        val canvas: Canvas = try {
            surface.lockHardwareCanvas()
        } catch (_: Throwable) {
            try {
                surface.lockCanvas(null)
            } catch (_: Throwable) {
                return
            }
        }

        try {
            drawMapScene(canvas, sc.width.toFloat(), sc.height.toFloat())
        } finally {
            runCatching { surface.unlockCanvasAndPost(canvas) }
        }
    }

    private fun drawMapScene(canvas: Canvas, width: Float, height: Float) {
        val isDark = carContext.isDarkMode
        val bgColor = if (isDark) Color.parseColor("#080B12") else Color.parseColor("#E7EFF8")
        val gridColor = if (isDark) Color.parseColor("#16253A") else Color.parseColor("#C2D3E6")
        val neonPrimary = if (isDark) Color.parseColor("#00F0FF") else Color.parseColor("#005FD6")
        val altColor = if (isDark) Color.parseColor("#4A607A") else Color.parseColor("#7D92A8")
        val emerald = Color.parseColor("#00E676")
        val amber = Color.parseColor("#FFB300")
        val crimson = Color.parseColor("#FF3D5A")

        canvas.drawColor(bgColor)

        val safe = visibleArea ?: stableArea ?: Rect(0, 0, width.toInt(), height.toInt())
        val cx = safe.exactCenterX() + panOffsetX
        val cy = safe.exactCenterY() + panOffsetY

        // Cyber-Koordinatenraster
        gridPaint.color = gridColor
        val step = 72f
        var x = 0f
        while (x <= width) {
            canvas.drawLine(x, 0f, x, height, gridPaint)
            x += step
        }
        var y = 0f
        while (y <= height) {
            canvas.drawLine(0f, y, width, y, gridPaint)
            y += step
        }

        val snapshot = currentSnapshot
        val primary = snapshot.primaryRoute
        val allPoints = buildList<GeoPoint> {
            primary?.points?.let { addAll(it) }
            snapshot.alternateRoutes.forEach { addAll(it.points) }
            snapshot.gpsState?.matchedPoint?.let { add(it) }
        }

        if (allPoints.size < 2) {
            // Wartezustand: zentriertes Neon-Radar mit Profilhinweis
            markerPaint.color = Color.argb(38, Color.red(neonPrimary), Color.green(neonPrimary), Color.blue(neonPrimary))
            canvas.drawCircle(cx, cy, 110f, markerPaint)
            strokePaint.color = neonPrimary
            canvas.drawCircle(cx, cy, 56f, strokePaint)
            markerPaint.color = neonPrimary
            canvas.drawCircle(cx, cy, 10f, markerPaint)

            labelPaint.color = if (isDark) Color.WHITE else Color.BLACK
            labelPaint.textAlign = Paint.Align.CENTER
            val label = snapshot.activeProfile?.shortSummary() ?: "Cyber Maps X™ bereit"
            canvas.drawText(label, cx, cy + 92f, labelPaint)
            return
        }

        val minLat = allPoints.minOf { it.lat }
        val maxLat = allPoints.maxOf { it.lat }
        val minLon = allPoints.minOf { it.lon }
        val maxLon = allPoints.maxOf { it.lon }
        val midLat = (minLat + maxLat) * 0.5
        val midLon = (minLon + maxLon) * 0.5
        val latSpan = (maxLat - minLat).coerceAtLeast(0.005)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.005)
        val usableW = (safe.width().toFloat() * 0.80f).coerceAtLeast(100f)
        val usableH = (safe.height().toFloat() * 0.80f).coerceAtLeast(100f)
        val scale = minOf(usableW / lonSpan.toFloat(), usableH / latSpan.toFloat()) * zoomFactor

        fun projectX(lon: Double): Float = cx + ((lon - midLon).toFloat() * scale)
        fun projectY(lat: Double): Float = cy - ((lat - midLat).toFloat() * scale)

        // Alternativrouten
        altRoutePaint.color = altColor
        snapshot.alternateRoutes.forEach { route ->
            if (route.points.size >= 2) {
                val p = Path()
                p.moveTo(projectX(route.points[0].lon), projectY(route.points[0].lat))
                route.points.drop(1).forEach { pt -> p.lineTo(projectX(pt.lon), projectY(pt.lat)) }
                canvas.drawPath(p, altRoutePaint)
            }
        }

        // Aktive Route
        primary?.let { route ->
            if (route.points.size >= 2) {
                val p = Path()
                p.moveTo(projectX(route.points[0].lon), projectY(route.points[0].lat))
                route.points.drop(1).forEach { pt -> p.lineTo(projectX(pt.lon), projectY(pt.lat)) }

                routeGlowPaint.color = Color.argb(
                    85,
                    Color.red(neonPrimary),
                    Color.green(neonPrimary),
                    Color.blue(neonPrimary),
                )
                routeCorePaint.color = neonPrimary
                canvas.drawPath(p, routeGlowPaint)
                canvas.drawPath(p, routeCorePaint)

                // Start/Ziel
                markerPaint.color = emerald
                canvas.drawCircle(projectX(route.points.first().lon), projectY(route.points.first().lat), 12f, markerPaint)
                markerPaint.color = crimson
                canvas.drawCircle(projectX(route.points.last().lon), projectY(route.points.last().lat), 13f, markerPaint)

                // Kritische Warnpunkte (Anliegerfrei / Beschränkung)
                route.warnings.forEach { w ->
                    w.location?.let { loc ->
                        markerPaint.color = crimson
                        strokePaint.color = bgColor
                        val wx = projectX(loc.lon)
                        val wy = projectY(loc.lat)
                        canvas.drawCircle(wx, wy, 14f, markerPaint)
                        canvas.drawCircle(wx, wy, 14f, strokePaint)
                    }
                }
            }
        }

        // Lkw-POIs
        snapshot.truckPois.forEach { poi ->
            val px = projectX(poi.location.lon)
            val py = projectY(poi.location.lat)
            markerPaint.color = when (poi.type) {
                TruckPoiType.PARKING -> neonPrimary
                TruckPoiType.REST_AREA -> emerald
                TruckPoiType.FUEL -> amber
            }
            canvas.drawCircle(px, py, 10f, markerPaint)
        }

        // Fahrzeug-Pfeil (kursorientiert)
        snapshot.gpsState?.let { gps ->
            val vx = projectX(gps.matchedPoint.lon)
            val vy = projectY(gps.matchedPoint.lat)
            val rad = Math.toRadians(gps.bearingDegrees.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            fun rotX(lx: Float, ly: Float) = vx + lx * cosA - ly * sinA
            fun rotY(lx: Float, ly: Float) = vy + lx * sinA + ly * cosA

            val arrow = Path().apply {
                moveTo(rotX(0f, -24f), rotY(0f, -24f))
                lineTo(rotX(16f, 16f), rotY(16f, 16f))
                lineTo(rotX(0f, 8f), rotY(0f, 8f))
                lineTo(rotX(-16f, 16f), rotY(-16f, 16f))
                close()
            }
            markerPaint.color = neonPrimary
            strokePaint.color = bgColor
            canvas.drawPath(arrow, markerPaint)
            canvas.drawPath(arrow, strokePaint)
        }
    }
}
