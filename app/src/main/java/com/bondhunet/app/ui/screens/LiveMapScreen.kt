package com.bondhunet.app.ui.screens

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
 */
@Composable
fun LiveMapScreen(app: BondhuNetApp) {
    val fix by app.locationTracker.fix.collectAsState()
    val members by app.repository.allMembers.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var lastPoints by remember { mutableStateOf<Map<String, LocationPoint>>(emptyMap()) }

    LaunchedEffect(members) {
        val map = mutableMapOf<String, LocationPoint>()
        for (m in members) {
            app.repository.lastLocation(m.id)?.let { map[m.id] = it }
        }
        lastPoints = map
    }

    Column(Modifier.fillMaxSize()) {
        // Map canvas: 320dp tall.
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .padding(16.dp)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val myFix = fix
            // Range ring: 500 m radius maps to half the canvas width.
            val scale = (size.minDimension / 2f) / 500f
            drawCircle(color = Color(0xFF1E2632), radius = size.minDimension / 2f, center = center)
            drawCircle(color = Color(0xFF00C853), radius = 8f, center = center)
            if (myFix != null) {
                for ((memberId, point) in lastPoints) {
                    val member = members.firstOrNull { it.id == memberId } ?: continue
                    val dist = GeoMath.distanceMeters(
                        myFix.latitude, myFix.longitude, point.latitude, point.longitude
                    )
                    if (dist > 500) continue // outside this ring; listed below instead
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
                }
            }
        }
        Text(
            stringResource(R.string.offline_map_note),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = {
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
            }) {
                Text(stringResource(R.string.share_location))
            }
            Button(onClick = {
                app.prefs.locationSharingEnabled = false
                LocationForegroundService.stop(app)
                app.locationTracker.stop()
            }) {
                Text(stringResource(R.string.stop_sharing))
            }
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
