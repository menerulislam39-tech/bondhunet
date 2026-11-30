package com.bondhunet.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One GPS fix. Null fields mean "no fix yet" — never invent a location. */
data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val bearingDegrees: Float,
    val speedMps: Float,
    val timestampMs: Long
)

/**
 * GPS + compass tracking. Uses FusedLocationProviderClient with high
 * accuracy while sharing is on. Compass heading comes from the rotation
 * vector sensor. [headingDegrees] is null until a sensor reading arrives.
 */
class LocationTracker(context: Context) {

    private val appContext = context.applicationContext
    private val fused: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)
    private val sensorManager =
        appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val _fix = MutableStateFlow<GpsFix?>(null)
    val fix: StateFlow<GpsFix?> = _fix.asStateFlow()

    private val _heading = MutableStateFlow<Float?>(null)
    val headingDegrees: StateFlow<Float?> = _heading.asStateFlow()

    private var tracking = false
    private var sensorListener: SensorEventListener? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc: Location = result.lastLocation ?: return
            _fix.value = GpsFix(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = loc.accuracy,
                bearingDegrees = if (loc.hasBearing()) loc.bearing else 0f,
                speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                timestampMs = loc.time
            )
        }
    }

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * v1.3b: seed the fix from the cached last-known location right away,
     * without waiting for a fresh GPS fix (Google Maps does the same —
     * the blue dot shows instantly, then live updates refine it).
     * No-op without permission, or when a fix already exists.
     */
    @SuppressLint("MissingPermission")
    fun seedLastKnown() {
        if (!hasPermission() || _fix.value != null) return
        fused.lastLocation.addOnSuccessListener { loc: Location? ->
            if (loc != null && _fix.value == null) {
                _fix.value = GpsFix(
                    loc.latitude, loc.longitude, loc.accuracy,
                    if (loc.hasBearing()) loc.bearing else 0f,
                    if (loc.hasSpeed()) loc.speed else 0f, loc.time
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (tracking || !hasPermission()) return
        tracking = true
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L)
            .setMinUpdateIntervalMillis(2_000L)
            .setMinUpdateDistanceMeters(5f)
            .build()
        fused.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        fused.lastLocation.addOnSuccessListener { loc: Location? ->
            if (loc != null && _fix.value == null) {
                _fix.value = GpsFix(
                    loc.latitude, loc.longitude, loc.accuracy,
                    if (loc.hasBearing()) loc.bearing else 0f,
                    if (loc.hasSpeed()) loc.speed else 0f, loc.time
                )
            }
        }
        startCompass()
    }

    fun stop() {
        if (!tracking) return
        tracking = false
        fused.removeLocationUpdates(locationCallback)
        sensorListener?.let { sensorManager.unregisterListener(it) }
        sensorListener = null
    }

    private fun startCompass() {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rotation = FloatArray(9)
                val orientation = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)
                var azimuth = Math.toDegrees(orientation[0].toDouble()).toFloat()
                if (azimuth < 0) azimuth += 360f
                _heading.value = azimuth
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }
        sensorListener = listener
        sensorManager.registerListener(
            listener, sensor, SensorManager.SENSOR_DELAY_UI
        )
    }
}
