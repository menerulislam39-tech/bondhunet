package com.bondhunet.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.data.LocationPoint
import com.bondhunet.app.data.MapPack
import com.bondhunet.app.data.MapPackManager
import com.bondhunet.app.data.Member
import com.bondhunet.app.location.GeoMath
import com.bondhunet.app.location.GpsFix
import com.bondhunet.app.location.LocationForegroundService
import com.bondhunet.app.network.MeshProtocol
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.ui.components.InfoCard
import com.bondhunet.app.ui.map.buildMapStyle
import com.bondhunet.app.ui.map.downloadMapStyleAssets
import com.bondhunet.app.ui.map.mapStyleAssetPaths
import com.bondhunet.app.ui.map.minimalStyleJson
import com.bondhunet.app.ui.map.updateMemberMarkers
import com.bondhunet.app.ui.map.updateOwnPosition
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Live map (v1.2): a real offline street map when a map pack is present
 * (MapLibre rendering the local MBTiles pack), with the honest canvas
 * radar as the fallback when there is no pack yet — no street tiles
 * without a pack, no fake map.
 *
 * Location sharing is permission-gated: tapping Share without a location
 * permission asks for it first (never starts the foreground service
 * unguarded — that crashed the app on Android 14+). Background location
 * is requested separately, only after fine location is granted.
 *
 * The range chips zoom the real map (100 m / 500 m / 2 km) and set the
 * radar scale in fallback mode.
 */
@Composable
fun LiveMapScreen(
    app: BondhuNetApp,
    onOpenSettings: () -> Unit = {},
    /** Shared location to centre on (from a map-link chat message). */
    focusLat: Double? = null,
    focusLon: Double? = null
) {
    val context = LocalContext.current
    val fix by app.locationTracker.fix.collectAsState()
    val heading by app.locationTracker.headingDegrees.collectAsState()
    val members by app.repository.allMembers.collectAsState(initial = emptyList())
    val packState by app.mapPackManager.downloadState.collectAsState()
    val packInfo = (packState as? MapPackManager.DownloadState.Ready)?.info
    val scope = rememberCoroutineScope()
    var lastPoints by remember { mutableStateOf<Map<String, LocationPoint>>(emptyMap()) }
    var selectedRange by remember { mutableStateOf(500) }
    var permissionDenied by remember { mutableStateOf(false) }
    var sharingNotice by remember { mutableStateOf<String?>(null) }
    var backgroundGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val textMeasurer = rememberTextMeasurer()

    // Extracted from the old Share button: starts tracking + the
    // foreground service and announces our position to the mesh.
    fun startSharing() {
        app.prefs.locationSharingEnabled = true
        app.locationTracker.start()
        LocationForegroundService.start(app)
        // Announce my position to the mesh right away.
        val myFix = fix
        if (myFix != null) {
            val payload = JSONObject().apply {
                put("type", "LOCATION")
                put("memberId", app.deviceId)
                put("name", app.displayName)
                put("lat", myFix.latitude)
                put("lon", myFix.longitude)
                put("accuracy", myFix.accuracyMeters.toDouble())
                put("bearing", myFix.bearingDegrees.toDouble())
                put("battery", 100)
            }
            MeshService.broadcastStatic(MeshProtocol.wrapRelay(payload, MeshProtocol.newSeenId()))
        }
        sharingNotice = app.getString(R.string.sharing_started)
    }

    // v1.3a: if GPS itself is off, show the system "turn on location"
    // dialog instead of silently showing no fix.
    val gpsPromptLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { /* The next fix update refreshes the map; nothing to do here. */ }

    fun checkGpsOn() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L).build()
        val settingsRequest = LocationSettingsRequest.Builder()
            .addLocationRequest(request)
            .build()
        LocationServices.getSettingsClient(context)
            .checkLocationSettings(settingsRequest)
            .addOnFailureListener { e ->
                if (e is ResolvableApiException) {
                    try {
                        gpsPromptLauncher.launch(
                            IntentSenderRequest.Builder(e.resolution).build()
                        )
                    } catch (_: Exception) {
                        // Settings dialog unavailable — the manual GPS
                        // button below still opens system settings.
                    }
                }
            }
    }

    // Background location is requested ONLY after fine location is
    // granted — Android forbids asking for both in one batch.
    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> backgroundGranted = granted }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            permissionDenied = false
            startSharing()
            checkGpsOn()
        } else {
            permissionDenied = true
        }
    }

    // v1.3a: ask for location the moment the map opens. Before, the
    // permission was only asked from the Share button, so opening the map
    // never asked — the map showed no position and felt stuck.
    var askedLocationOnOpen by remember { mutableStateOf(false) }
    // v1.3a: bumped when the map label fonts finish downloading, so the
    // map below reloads with street names.
    var mapStyleNonce by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        if (!askedLocationOnOpen) {
            askedLocationOnOpen = true
            if (!app.locationTracker.hasPermission()) {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            } else {
                // v1.3b: show the cached last-known location at once
                // (Google Maps does the same) — the blue dot and the
                // camera appear instantly; live GPS refines it after.
                app.locationTracker.seedLastKnown()
                checkGpsOn()
            }
        }
        // v1.3a: fetch the map label fonts once, in the background, when
        // online. The map reloads (key below) when they land.
        if (mapStyleAssetPaths(context) == null) {
            scope.launch(Dispatchers.IO) {
                if (downloadMapStyleAssets(context)) {
                    withContext(Dispatchers.Main) { mapStyleNonce++ }
                }
            }
        }
    }

    LaunchedEffect(members) {
        val map = mutableMapOf<String, LocationPoint>()
        for (m in members) {
            app.repository.lastLocation(m.id)?.let { map[m.id] = it }
        }
        lastPoints = map
    }

    Column(Modifier.fillMaxSize()) {
        // Range selector: the canvas shows members within this radius;
        // on the real map it zooms to the same radius.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (range in listOf(100, 500, 2000)) {
                val label = when (range) {
                    100 -> stringResource(R.string.map_range_100m)
                    2000 -> stringResource(R.string.map_range_2km)
                    else -> stringResource(R.string.map_range_500m)
                }
                FilterChip(
                    selected = selectedRange == range,
                    onClick = { selectedRange = range },
                    label = { Text(label) }
                )
            }
        }
        if (focusLat != null && focusLon != null) {
            // `fix` is a delegated property (collectAsState), so Kotlin
            // cannot smart-cast it after a null check — capture it first.
            val currentFix = fix
            val distText = if (currentFix != null) {
                GeoMath.formatDistance(
                    GeoMath.distanceMeters(
                        currentFix.latitude, currentFix.longitude, focusLat, focusLon
                    )
                )
            } else {
                "—"
            }
            InfoCard(
                stringResource(R.string.map_focus_info, focusLat, focusLon, distText)
            )
        }
        if (packInfo != null) {
            // v1.3b: a pack that is missing or empty would render a blank
            // map with no error at all — check the file first and say so
            // plainly, with a one-tap re-download.
            val packFile = app.mapPackManager.packFile(packInfo.areaId)
            val packValid = packFile.exists() && packFile.length() > 0
            if (packValid) {
                // Real offline street map. key() recreates the MapView when a
                // newer pack version lands, so the new tiles are picked up —
                // and when the label fonts land (mapStyleNonce), so street
                // names appear without reopening the screen.
                key(packInfo.version, mapStyleNonce) {
                    OfflineMapView(
                        mbtilesPath = packFile.absolutePath,
                        members = members,
                        lastPoints = lastPoints,
                        fix = fix,
                        selectedRange = selectedRange,
                        focusLat = focusLat,
                        focusLon = focusLon,
                        onRequestLocation = {
                            if (app.locationTracker.hasPermission()) {
                                checkGpsOn()
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .padding(16.dp)
                    )
                }
            } else {
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.map_pack_broken),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                app.mapPackManager.startDownload(
                                    packInfo?.areaId ?: MapPack.DEFAULT_AREA_ID
                                )
                            },
                            modifier = Modifier.padding(top = 8.dp)
                        ) { Text(stringResource(R.string.map_pack_redownload)) }
                    }
                }
            }
        } else {
            // Map canvas: 320dp tall. Honest fallback — relative positions
            // only, no street map, until a pack is downloaded.
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .padding(16.dp)
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val myFix = fix
                // The selected range maps to half the canvas width.
                val scale = (size.minDimension / 2f) / selectedRange.toFloat()
                val fullRadius = size.minDimension / 2f
                val halfRadius = fullRadius / 2f
                drawCircle(color = Color(0xFF1E2632), radius = fullRadius, center = center)
                // Distance rings at half range and full range.
                drawCircle(
                    color = Color(0xFF3A4A5E), radius = fullRadius, center = center,
                    style = Stroke(width = 2f)
                )
                drawCircle(
                    color = Color(0xFF3A4A5E), radius = halfRadius, center = center,
                    style = Stroke(width = 2f)
                )
                // Accuracy circle around our own position.
                if (myFix != null && myFix.accuracyMeters > 0f) {
                    drawCircle(
                        color = Color(0xFF00C853),
                        radius = myFix.accuracyMeters * scale,
                        center = center,
                        alpha = 0.25f
                    )
                }
                drawCircle(color = Color(0xFF00C853), radius = 8f, center = center)
                // Heading arrow (compass direction) at the centre.
                val headingValue = heading
                if (headingValue != null) {
                    val rad = Math.toRadians(headingValue.toDouble())
                    val tip = Offset(
                        center.x + (26f * kotlin.math.sin(rad)).toFloat(),
                        center.y - (26f * kotlin.math.cos(rad)).toFloat()
                    )
                    val baseLeft = Offset(
                        center.x + (10f * kotlin.math.sin(rad + 2.6)).toFloat(),
                        center.y - (10f * kotlin.math.cos(rad + 2.6)).toFloat()
                    )
                    val baseRight = Offset(
                        center.x + (10f * kotlin.math.sin(rad - 2.6)).toFloat(),
                        center.y - (10f * kotlin.math.cos(rad - 2.6)).toFloat()
                    )
                    drawPath(
                        path = Path().apply {
                            moveTo(tip.x, tip.y)
                            lineTo(baseLeft.x, baseLeft.y)
                            lineTo(baseRight.x, baseRight.y)
                            close()
                        },
                        color = Color.White
                    )
                }
                if (myFix != null) {
                    for ((memberId, point) in lastPoints) {
                        val member = members.firstOrNull { it.id == memberId } ?: continue
                        val dist = GeoMath.distanceMeters(
                            myFix.latitude, myFix.longitude, point.latitude, point.longitude
                        )
                        if (dist > selectedRange) continue // outside this ring; listed below instead
                        val bearing = GeoMath.bearingDegrees(
                            myFix.latitude, myFix.longitude, point.latitude, point.longitude
                        )
                        val rad = Math.toRadians(bearing)
                        val r = (dist * scale).toFloat()
                        val pos = Offset(
                            center.x + (r * kotlin.math.sin(rad)).toFloat(),
                            center.y - (r * kotlin.math.cos(rad)).toFloat()
                        )
                        drawCircle(
                            color = if (member.isOnline) Color(0xFF00C853) else Color(0xFFE53935),
                            radius = 12f,
                            center = pos
                        )
                        // Member name next to the dot.
                        drawText(
                            textMeasurer = textMeasurer,
                            text = member.displayName,
                            topLeft = Offset(pos.x + 16f, pos.y + 10f),
                            style = TextStyle(color = Color.White, fontSize = 12.sp)
                        )
                    }
                }
                // Range labels on the rings.
                drawText(
                    textMeasurer = textMeasurer,
                    text = GeoMath.formatDistance(selectedRange.toDouble()),
                    topLeft = Offset(center.x + 6f, center.y - fullRadius + 32f),
                    style = TextStyle(color = Color.White, fontSize = 12.sp)
                )
                drawText(
                    textMeasurer = textMeasurer,
                    text = GeoMath.formatDistance(selectedRange / 2.0),
                    topLeft = Offset(center.x + 6f, center.y - halfRadius + 32f),
                    style = TextStyle(color = Color.White, fontSize = 12.sp)
                )
            }
        }
        if (packInfo != null) {
            val area = MapPack.areaById(packInfo.areaId)
            val areaName = if (packInfo.areaId == "around-me") {
                stringResource(R.string.around_me_20km)
            } else if (Locale.getDefault().language == "bn") {
                area?.nameBn
            } else {
                area?.nameEn
            } ?: packInfo.areaId
            Text(
                stringResource(R.string.map_pack_active, areaName, packInfo.version),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        } else {
            Text(
                stringResource(R.string.offline_map_note),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        stringResource(R.string.map_download_prompt),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = onOpenSettings,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(stringResource(R.string.map_download_open_settings))
                    }
                }
            }
        }
        if (!app.locationTracker.hasPermission()) {
            Text(
                stringResource(R.string.location_permission_rationale),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = {
                if (app.locationTracker.hasPermission()) {
                    permissionDenied = false
                    startSharing()
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }) {
                Text(stringResource(R.string.share_location))
            }
            Button(onClick = {
                app.prefs.locationSharingEnabled = false
                LocationForegroundService.stop(app)
                app.locationTracker.stop()
                sharingNotice = null
            }) {
                Text(stringResource(R.string.stop_sharing))
            }
        }
        sharingNotice?.let { InfoCard(it) }
        if (permissionDenied) {
            InfoCard(stringResource(R.string.location_permission_denied))
            Button(
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) { Text(stringResource(R.string.open_settings)) }
        }
        if (app.locationTracker.hasPermission() && !backgroundGranted) {
            Text(
                stringResource(R.string.background_location_explanation),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Button(
                onClick = {
                    backgroundLocationLauncher.launch(
                        Manifest.permission.ACCESS_BACKGROUND_LOCATION
                    )
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) { Text(stringResource(R.string.request_background_location)) }
        }
        if (fix == null) {
            InfoCard(stringResource(R.string.no_location))
            if (app.locationTracker.hasPermission()) {
                Text(
                    stringResource(R.string.gps_off_hint),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Button(
                    onClick = { checkGpsOn() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) { Text(stringResource(R.string.gps_turn_on)) }
            }
        }
        LazyColumn {
            items(members) { member ->
                val point = lastPoints[member.id]
                val myFix = fix
                val distText = if (myFix != null && point != null) {
                    GeoMath.formatDistance(
                        GeoMath.distanceMeters(myFix.latitude, myFix.longitude, point.latitude, point.longitude)
                    )
                } else stringResource(R.string.last_known_location)
                val timeText = if (point != null) {
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(point.recordedAt))
                } else "—"
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(member.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${stringResource(R.string.distance)}: $distText • " +
                                "${stringResource(R.string.battery)}: " +
                                if (member.batteryLevel >= 0) "${member.batteryLevel}%" else stringResource(R.string.unknown),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "${stringResource(R.string.last_update)}: $timeText",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

private val RAJSHAHI_LATLNG = LatLng(24.41, 88.625)

private fun zoomForRange(rangeMeters: Int): Double = when (rangeMeters) {
    100 -> 16.0
    2000 -> 12.0
    else -> 14.0
}

/**
 * MapLibre MapView showing the local offline pack (v1.2).
 * Member dots are green (online) / red (offline) circles from the
 * GeoJsonSource; the blue dot is our own GPS fix. The camera follows
 * our position when it moves more than 100 m, and the range chips
 * re-zoom on the current centre.
 */
@Composable
private fun OfflineMapView(
    mbtilesPath: String,
    members: List<Member>,
    lastPoints: Map<String, LocationPoint>,
    fix: GpsFix?,
    selectedRange: Int,
    focusLat: Double? = null,
    focusLon: Double? = null,
    onRequestLocation: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var maplibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var centeredFix by remember { mutableStateOf<GpsFix?>(null) }
    var mapView by remember { mutableStateOf<MapView?>(null) }
    var focused by remember { mutableStateOf(false) }
    // v1.3b: 3D view — camera tilted 60° so buildings and roads read
    // in perspective, like Google Maps' 3D view.
    var is3d by remember { mutableStateOf(false) }

    // Moves the camera while keeping the current 3D tilt — the plain
    // newLatLngZoom calls used to reset the tilt to 0 on every move.
    fun moveCamera(map: MapLibreMap, target: LatLng, zoom: Double, durationMs: Int) {
        map.easeCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(target)
                    .zoom(zoom)
                    .tilt(if (is3d) 60.0 else 0.0)
                    .build()
            ),
            durationMs
        )
    }

    Box(modifier) {
        AndroidView(
            factory = { ctx ->
                MapLibre.getInstance(ctx)
                MapView(ctx).also { view ->
                    mapView = view
                    view.getMapAsync { map ->
                        maplibreMap = map
                        // v1.3a: wire the downloaded glyphs + sprite in so
                        // the map can draw street and place names offline.
                        val stylePaths = mapStyleAssetPaths(ctx)
                        map.setStyle(Style.Builder().fromJson(minimalStyleJson(stylePaths))) { style ->
                            buildMapStyle(style, mbtilesPath)
                            loadedStyle = style
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        // v1.3b: 3D toggle above the "Where am I" button — tilts the
        // camera to 60° (Google-Maps-like 3D) and back to flat.
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.End
        ) {
            FloatingActionButton(
                onClick = {
                    is3d = !is3d
                    val map = maplibreMap ?: return@FloatingActionButton
                    val target = map.cameraPosition.target ?: RAJSHAHI_LATLNG
                    val zoom = map.cameraPosition.zoom
                    map.easeCamera(
                        CameraUpdateFactory.newCameraPosition(
                            CameraPosition.Builder()
                                .target(target)
                                .zoom(zoom)
                                .tilt(if (is3d) 60.0 else 0.0)
                                .build()
                        ),
                        800
                    )
                }
            ) {
                Text(
                    "3D",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (is3d) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                )
            }
            // "Where am I" button (v1.3a): centres the map on our own GPS fix
            // right away; with no fix yet it starts the location flow.
            FloatingActionButton(
                onClick = {
                    val f = fix
                    if (f != null) {
                        maplibreMap?.let { moveCamera(it, LatLng(f.latitude, f.longitude), 15.0, 800) }
                    } else {
                        onRequestLocation()
                    }
                }
            ) {
                Icon(
                    Icons.Default.MyLocation,
                    contentDescription = stringResource(R.string.my_location)
                )
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val view = mapView ?: return@DisposableEffect onDispose { }
        view.onCreate(null)
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                Lifecycle.Event.ON_DESTROY -> view.onDestroy()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        // The observer only sees future events; drive the current state now.
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            view.onStart()
            view.onResume()
        } else if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            view.onStart()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            view.onStop()
            view.onDestroy()
        }
    }

    // Member dots + own position, refreshed whenever the data changes.
    LaunchedEffect(loadedStyle, members, lastPoints) {
        loadedStyle?.let { updateMemberMarkers(it, members, lastPoints) }
    }
    // A shared location (map-link message) centres the map once at
    // zoom 15 and holds it there — no auto-follow while viewing it.
    LaunchedEffect(loadedStyle) {
        val map = maplibreMap ?: return@LaunchedEffect
        if (loadedStyle == null) return@LaunchedEffect
        if (focusLat != null && focusLon != null && !focused) {
            focused = true
            moveCamera(map, LatLng(focusLat, focusLon), 15.0, 1000)
        }
    }
    LaunchedEffect(loadedStyle, fix) {
        val style = loadedStyle ?: return@LaunchedEffect
        updateOwnPosition(style, fix)
        if (focusLat != null && focusLon != null) return@LaunchedEffect
        val map = maplibreMap ?: return@LaunchedEffect
        val f = fix ?: return@LaunchedEffect
        val last = centeredFix
        val moved = last == null ||
            GeoMath.distanceMeters(last.latitude, last.longitude, f.latitude, f.longitude) > 100
        if (moved) {
            centeredFix = f
            moveCamera(map, LatLng(f.latitude, f.longitude), zoomForRange(selectedRange), 1000)
        }
    }
    // Range chip tap -> re-zoom on the focus point, else own fix,
    // else Rajshahi (the default pack area). v1.3b: with no fix yet the
    // whole district shows at zoom 12 — not zoom 16 on an empty spot.
    LaunchedEffect(selectedRange, loadedStyle) {
        val map = maplibreMap ?: return@LaunchedEffect
        if (loadedStyle == null) return@LaunchedEffect
        val f = fix
        val (target, zoom) = if (focusLat != null && focusLon != null) {
            LatLng(focusLat, focusLon) to zoomForRange(selectedRange)
        } else if (f != null) {
            LatLng(f.latitude, f.longitude) to zoomForRange(selectedRange)
        } else {
            RAJSHAHI_LATLNG to 12.0
        }
        moveCamera(map, target, zoom, 800)
    }
}
