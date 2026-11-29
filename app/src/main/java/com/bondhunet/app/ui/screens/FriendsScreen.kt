package com.bondhunet.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.bondhunet.app.ui.components.InfoCard

/**
 * Friend radar: a sweeping canvas with members plotted by real bearing and
 * distance from your GPS fix. The list below shows distance, battery and
 * online state from real mesh data.
 */
@Composable
fun FriendsScreen(app: BondhuNetApp) {
    val members by app.repository.allMembers.collectAsState(initial = emptyList())
    val fix by app.locationTracker.fix.collectAsState()
    var lastPoints by remember { mutableStateOf<Map<String, LocationPoint>>(emptyMap()) }

    LaunchedEffect(members) {
        val map = mutableMapOf<String, LocationPoint>()
        for (m in members) {
            app.repository.lastLocation(m.id)?.let { map[m.id] = it }
        }
        lastPoints = map
    }

    Column(Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .padding(16.dp)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f
            // Radar rings.
            drawCircle(color = Color(0xFF1E2632), radius = maxR, center = center)
            drawCircle(color = Color(0xFF2A3442), radius = maxR * 0.66f, center = center)
            drawCircle(color = Color(0xFF2A3442), radius = maxR * 0.33f, center = center)
            drawCircle(color = Color(0xFF00C853), radius = 8f, center = center)
            val myFix = fix
            if (myFix != null) {
                // 500 m maps to the outer ring.
                val scale = maxR / 500f
                for ((memberId, point) in lastPoints) {
                    val member = members.firstOrNull { it.id == memberId } ?: continue
                    val dist = GeoMath.distanceMeters(
                        myFix.latitude, myFix.longitude, point.latitude, point.longitude
                    )
                    if (dist > 500) continue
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
                        radius = 14f,
                        center = pos
                    )
                }
            }
        }
        Text(
            stringResource(R.string.radar),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        if (members.isEmpty()) {
            InfoCard(stringResource(R.string.no_friends_nearby))
        }
        LazyColumn {
            items(members) { member ->
                val point = lastPoints[member.id]
                val myFix = fix
                val distText = if (myFix != null && point != null) {
                    GeoMath.formatDistance(
                        GeoMath.distanceMeters(myFix.latitude, myFix.longitude, point.latitude, point.longitude)
                    ) + " " + stringResource(R.string.distance_away)
                } else "—"
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(member.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "$distText • ${stringResource(R.string.battery)}: " +
                                if (member.batteryLevel >= 0) "${member.batteryLevel}%" else stringResource(R.string.unknown),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            if (member.isOnline) stringResource(R.string.online)
                            else stringResource(R.string.device_offline),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (member.isOnline) Color(0xFF00C853) else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
