package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toColorInt
import com.example.domain.model.ComputedRoute
import com.example.domain.model.ServerConfig
import com.example.domain.model.TruckPoi
import com.example.domain.model.TruckPoiType
import com.example.domain.navigation.MatchedGpsState
import org.json.JSONArray
import org.json.JSONObject

/**
 * 3D-Kartenansicht auf Basis von MapLibre GL JS (OpenFreeMap + Mapterhorn 3D-Gelände +
 * 3D-Gebäude). Schaltet bei Offline/WebGL-Problemen automatisch nahtlos auf einen
 * kontraststarken nativen Offline-Vektor-Canvas um, damit die aktive Route immer nutzbar bleibt.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CyberMapView(
    serverConfig: ServerConfig,
    primaryRoute: ComputedRoute?,
    alternateRoutes: List<ComputedRoute>,
    truckPois: List<TruckPoi>,
    gpsState: MatchedGpsState?,
    isNavigating: Boolean,
    map3DEnabled: Boolean,
    recenterTrigger: Int,
    onMapAvailable: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var webReady by remember { mutableStateOf(false) }
    var useOfflineCanvas by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val styleUrl = if (serverConfig.nightMode) {
        serverConfig.mapStyleDarkUrl
    } else {
        serverConfig.mapStyleLightUrl
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!useOfflineCanvas) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor("#080B12".toColorInt())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        webChromeClient = WebChromeClient()

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onMapReady(msg: String) {
                                    post {
                                        webReady = true
                                        useOfflineCanvas = false
                                        onMapAvailable(true)
                                    }
                                }

                                @JavascriptInterface
                                fun onMapUnavailable(reason: String) {
                                    post {
                                        useOfflineCanvas = true
                                        onMapAvailable(false)
                                    }
                                }
                            },
                            "CyberMapsBridge",
                        )

                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                val initCenterLon = gpsState?.matchedPoint?.lon ?: 10.4515
                                val initCenterLat = gpsState?.matchedPoint?.lat ?: 51.1657
                                val js = "window.cyberMapInit && window.cyberMapInit(" +
                                    "${JSONObject.quote(styleUrl)}, " +
                                    "${JSONObject.quote(serverConfig.mapterhornTileJsonUrl)}, " +
                                    "${serverConfig.nightMode}, $initCenterLon, $initCenterLat);"
                                view?.evaluateJavascript(js, null)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true) {
                                    useOfflineCanvas = true
                                    onMapAvailable(false)
                                }
                            }
                        }

                        loadUrl("file:///android_asset/map/cyber_map.html")
                        webViewRef = this
                    }
                },
            )
        }

        // Offline-/Fallback-Canvas (immer sichtbar solange MapLibre lädt oder offline ist)
        if (!webReady || useOfflineCanvas) {
            OfflineCyberRouteCanvas(
                primaryRoute = primaryRoute,
                alternateRoutes = alternateRoutes,
                truckPois = truckPois,
                gpsState = gpsState,
                nightMode = serverConfig.nightMode,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    LaunchedEffect(webReady, styleUrl, serverConfig.nightMode) {
        if (webReady) {
            val js = "window.cyberMapSetStyle && window.cyberMapSetStyle(" +
                "${JSONObject.quote(styleUrl)}, ${serverConfig.nightMode});"
            webViewRef?.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(webReady, map3DEnabled) {
        if (webReady) {
            webViewRef?.evaluateJavascript(
                "window.cyberMapSet3D && window.cyberMapSet3D($map3DEnabled);",
                null,
            )
        }
    }

    LaunchedEffect(webReady, primaryRoute, alternateRoutes) {
        if (webReady) {
            val primaryGeo = routeToGeoJson(primaryRoute)
            val altsGeo = routesToGeoJson(alternateRoutes)
            val warnGeo = warningsToGeoJson(primaryRoute)
            val fit = !isNavigating && primaryRoute != null
            val js = "window.cyberMapSetRoutes && window.cyberMapSetRoutes(" +
                "${JSONObject.quote(primaryGeo)}, " +
                "${JSONObject.quote(altsGeo)}, " +
                "${JSONObject.quote(warnGeo)}, $fit);"
            webViewRef?.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(webReady, truckPois) {
        if (webReady) {
            val poisArr = JSONArray().apply {
                truckPois.forEach { poi ->
                    put(JSONObject().apply {
                        put("name", poi.name)
                        put("type", poi.type.name)
                        put("lat", poi.location.lat)
                        put("lon", poi.location.lon)
                    })
                }
            }
            val js = "window.cyberMapSetPois && window.cyberMapSetPois(${JSONObject.quote(poisArr.toString())});"
            webViewRef?.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(webReady, gpsState, isNavigating) {
        if (webReady && gpsState != null) {
            val pt = gpsState.matchedPoint
            val js = "window.cyberMapUpdateVehicle && window.cyberMapUpdateVehicle(" +
                "${pt.lon}, ${pt.lat}, ${gpsState.bearingDegrees}, ${gpsState.speedKmh}, $isNavigating);"
            webViewRef?.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(recenterTrigger) {
        if (webReady && recenterTrigger > 0 && gpsState != null) {
            val pt = gpsState.matchedPoint
            val js = "window.cyberMapRecenter && window.cyberMapRecenter(" +
                "${pt.lon}, ${pt.lat}, ${gpsState.bearingDegrees});"
            webViewRef?.evaluateJavascript(js, null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }
}

/**
 * Kontraststarker Offline-Vektor-Renderer für die geladene Route, Radar-Raster,
 * Alternativen, Fahrzeugposition und Lkw-POIs.
 */
@Composable
private fun OfflineCyberRouteCanvas(
    primaryRoute: ComputedRoute?,
    alternateRoutes: List<ComputedRoute>,
    truckPois: List<TruckPoi>,
    gpsState: MatchedGpsState?,
    nightMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (nightMode) Color(0xFF080B12) else Color(0xFFE7EFF8)
    val gridColor = if (nightMode) Color(0xFF132236) else Color(0xFFC5D5E8)
    val primaryColor = if (nightMode) Color(0xFF00F0FF) else Color(0xFF0064D6)
    val altColor = if (nightMode) Color(0xFF455D77) else Color(0xFF7A8FA8)
    val warningColor = Color(0xFFFF3D5A)

    Canvas(modifier = modifier.background(bgColor)) {
        // Cyber-Koordinatenraster (perspektivisch dezent)
        val step = size.minDimension / 8f
        if (step > 8f) {
            var x = 0f
            while (x <= size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                x += step
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                y += step
            }
        }

        val allPoints = buildList {
            primaryRoute?.points?.let { addAll(it) }
            alternateRoutes.forEach { addAll(it.points) }
            gpsState?.matchedPoint?.let { add(it) }
        }

        if (allPoints.size < 2) {
            // Dezentes Fadenkreuz in Kartenmitte
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawCircle(primaryColor.copy(alpha = 0.12f), radius = size.minDimension * 0.22f, center = Offset(cx, cy))
            drawCircle(primaryColor.copy(alpha = 0.3f), radius = size.minDimension * 0.11f, center = Offset(cx, cy), style = Stroke(2f))
            drawCircle(primaryColor, radius = 8f, center = Offset(cx, cy))
            return@Canvas
        }

        val minLat = allPoints.minOf { it.lat }
        val maxLat = allPoints.maxOf { it.lat }
        val minLon = allPoints.minOf { it.lon }
        val maxLon = allPoints.maxOf { it.lon }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.005)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.005)
        val pad = 80f
        val drawW = (size.width - pad * 2f).coerceAtLeast(10f)
        val drawH = (size.height - pad * 2f).coerceAtLeast(10f)

        fun project(lat: Double, lon: Double): Offset {
            val px = pad + ((lon - minLon) / lonSpan).toFloat() * drawW
            val py = pad + (1f - ((lat - minLat) / latSpan).toFloat()) * drawH
            return Offset(px, py)
        }

        // Alternativrouten
        alternateRoutes.forEach { route ->
            if (route.points.size >= 2) {
                val path = Path().apply {
                    val p0 = project(route.points[0].lat, route.points[0].lon)
                    moveTo(p0.x, p0.y)
                    route.points.drop(1).forEach { pt ->
                        val o = project(pt.lat, pt.lon)
                        lineTo(o.x, o.y)
                    }
                }
                drawPath(path, altColor, style = Stroke(width = 9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }

        // Aktive Route
        primaryRoute?.let { route ->
            if (route.points.size >= 2) {
                val path = Path().apply {
                    val p0 = project(route.points[0].lat, route.points[0].lon)
                    moveTo(p0.x, p0.y)
                    route.points.drop(1).forEach { pt ->
                        val o = project(pt.lat, pt.lon)
                        lineTo(o.x, o.y)
                    }
                }
                drawPath(path, primaryColor.copy(alpha = 0.25f), style = Stroke(width = 22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, primaryColor, style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round))

                val start = project(route.points.first().lat, route.points.first().lon)
                val end = project(route.points.last().lat, route.points.last().lon)
                drawCircle(Color(0xFF00E676), radius = 12f, center = start)
                drawCircle(warningColor, radius = 13f, center = end)
            }
        }

        // Lkw-POIs
        truckPois.forEach { poi ->
            val o = project(poi.location.lat, poi.location.lon)
            val c = when (poi.type) {
                TruckPoiType.PARKING -> primaryColor
                TruckPoiType.FUEL -> Color(0xFFFFB300)
                TruckPoiType.REST_AREA -> Color(0xFF00E676)
            }
            drawCircle(c, radius = 9f, center = o)
        }

        // Fahrzeug-Marker
        gpsState?.let { gps ->
            val o = project(gps.matchedPoint.lat, gps.matchedPoint.lon)
            rotate(degrees = gps.bearingDegrees, pivot = o) {
                val arrow = Path().apply {
                    moveTo(o.x, o.y - 20f)
                    lineTo(o.x + 14f, o.y + 14f)
                    lineTo(o.x, o.y + 6f)
                    lineTo(o.x - 14f, o.y + 14f)
                    close()
                }
                drawPath(arrow, primaryColor)
                drawPath(arrow, bgColor, style = Stroke(width = 3f))
            }
        }
    }
}

private fun routeToGeoJson(route: ComputedRoute?): String {
    val fc = JSONObject().put("type", "FeatureCollection")
    val features = JSONArray()
    if (route != null && route.points.size >= 2) {
        val coords = JSONArray()
        route.points.forEach { pt ->
            coords.put(JSONArray().put(pt.lon).put(pt.lat))
        }
        features.put(
            JSONObject()
                .put("type", "Feature")
                .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
                .put("properties", JSONObject().put("label", route.summaryLabel))
        )
    }
    return fc.put("features", features).toString()
}

private fun routesToGeoJson(routes: List<ComputedRoute>): String {
    val fc = JSONObject().put("type", "FeatureCollection")
    val features = JSONArray()
    routes.forEach { route ->
        if (route.points.size >= 2) {
            val coords = JSONArray()
            route.points.forEach { pt -> coords.put(JSONArray().put(pt.lon).put(pt.lat)) }
            features.put(
                JSONObject()
                    .put("type", "Feature")
                    .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
                    .put("properties", JSONObject().put("label", route.summaryLabel))
            )
        }
    }
    return fc.put("features", features).toString()
}

private fun warningsToGeoJson(route: ComputedRoute?): String {
    val fc = JSONObject().put("type", "FeatureCollection")
    val features = JSONArray()
    route?.warnings?.forEach { w ->
        w.location?.let { loc ->
            features.put(
                JSONObject()
                    .put("type", "Feature")
                    .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(loc.lon).put(loc.lat)))
                    .put("properties", JSONObject().put("title", w.title))
            )
        }
    }
    return fc.put("features", features).toString()
}
