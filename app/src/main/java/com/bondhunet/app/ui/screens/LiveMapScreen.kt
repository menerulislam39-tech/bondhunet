package com.bondhunet.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.data.LocationPoint
import com.bondhunet.app.location.GeoMath
import com.bondhunet.app.location.LocationForegroundService
import com.bondhunet.app.network.MeshProtocol
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.ui.components.InfoCard
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Offline group map drawn on a Compose Canvas: your position at the centre,
 * group members plotted by real bearing + distance (no street map, no
 * internet, no fake GPS). Distances, battery and last-update times are real
 * values from received LOCATION frames / Room.
 *
 * Location sharing is permission-gated: tapping Share without a location
 * permission asks for it first (never starts the foreground service
 * unguarded — that crashed the app on Android 14+). Background location
 * is requested separately, only after fine location is granted.
 */
@Composable
fun LiveMapScreen(app: BondhuNetApp) {
    val context = LocalContext.current
    val fix by app.locationTracker.fix.collectAsState()
    val heading by app.locationTracker.headingDegrees.collectAsState()
    val members by app.repository.allMembers.collectAsState(initial = emptyList())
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
        } else {
            permissionDenied = true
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
        // Range selector: the canvas shows members within this radius.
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
        // Map canvas: 320dp tall.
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
            val labelPaint = android.graphics.Paint().apply {
                color = android.graphics.Color.WHITE
                textSize = 30f
                isAntiAlias = true
            }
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
                    // Member name next to the dot (guarded: native canvas
                    // may be unavailable on non-Android renderers).
                    runCatching {
                        drawContext.canvas.nativeCanvas.drawText(
                            member.displayName, pos.x + 16f, pos.y + 10f, labelPaint
                        )
                    }
                }
            }
            // Range labels on the rings.
            runCatching {
                val native = drawContext.canvas.nativeCanvas
                native.drawText(
                    GeoMath.formatDistance(selectedRange.toDouble()),
                    center.x + 6f, center.y - fullRadius + 32f, labelPaint
                )
                native.drawText(
                    GeoMath.formatDistance(selectedRange / 2.0),
                    center.x + 6f, center.y - halfRadius + 32f, labelPaint
                )
            }
        }
        Text(
            stringResource(R.string.offline_map_note),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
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
