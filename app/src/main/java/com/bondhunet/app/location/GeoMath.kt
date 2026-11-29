package com.bondhunet.app.location

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure geodesic math — no network, no fake data. */
object GeoMath {
    private const val EARTH_RADIUS_M = 6_371_000.0

    /** Haversine distance in meters. */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow2() +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow2()
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_M * c
    }

    /** Initial bearing from point 1 to point 2, in degrees 0..360 (0 = north). */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(Math.toRadians(lat2))
        val x = cos(Math.toRadians(lat1)) * sin(Math.toRadians(lat2)) -
            sin(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /**
     * Relative direction of a friend given my heading (compass, 0 = north)
     * and the bearing to the friend. Returns one of RIGHT / LEFT / AHEAD /
     * BEHIND. Angles are normalised to -180..180.
     */
    enum class RelativeDirection { AHEAD, RIGHT, BEHIND, LEFT }

    fun relativeDirection(myHeadingDegrees: Double, bearingToFriendDegrees: Double): RelativeDirection {
        var diff = (bearingToFriendDegrees - myHeadingDegrees) % 360
        if (diff > 180) diff -= 360
        if (diff < -180) diff += 360
        return when {
            diff >= -45 && diff < 45 -> RelativeDirection.AHEAD
            diff >= 45 && diff < 135 -> RelativeDirection.RIGHT
            diff >= 135 || diff < -135 -> RelativeDirection.BEHIND
            else -> RelativeDirection.LEFT
        }
    }

    fun formatDistance(meters: Double): String {
        return if (meters < 1000) "${meters.toInt()} m" else "%.1f km".format(meters / 1000)
    }

    private fun Double.pow2(): Double = this * this
}
