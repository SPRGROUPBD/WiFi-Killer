package com.example.qibla

import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Qibla
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object QiblaMath {
    const val KAABA_LAT = 21.422487
    const val KAABA_LON = 39.826206
    private const val EARTH_RADIUS_KM = 6371.0

    /** Computes Qibla bearing in degrees clockwise from True North (0..360). */
    fun qiblaBearingDegrees(latitude: Double, longitude: Double): Double {
        val qibla = Qibla(Coordinates(latitude, longitude))
        return normalizeDegrees(qibla.direction)
    }

    /** Computes great-circle distance from (lat, lon) to the Kaaba in kilometers. */
    fun distanceToKaabaKm(latitude: Double, longitude: Double): Double {
        val lat1 = Math.toRadians(latitude)
        val lat2 = Math.toRadians(KAABA_LAT)
        val dLat = Math.toRadians(KAABA_LAT - latitude)
        val dLon = Math.toRadians(KAABA_LON - longitude)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun normalizeDegrees(deg: Double): Double {
        val mod = deg % 360.0
        return if (mod < 0.0) mod + 360.0 else mod
    }

    fun normalizeDegrees(deg: Float): Float = normalizeDegrees(deg.toDouble()).toFloat()

    /** Shortest signed rotation delta in degrees (-180..+180) from [from] to [to]. */
    fun shortestAngleDelta(from: Float, to: Float): Float {
        var delta = (to - from) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }

    /** True when device heading is within [toleranceDeg] of the Qibla bearing. */
    fun isAligned(headingDeg: Float, qiblaBearingDeg: Float, toleranceDeg: Float = 5f): Boolean {
        return kotlin.math.abs(shortestAngleDelta(headingDeg, qiblaBearingDeg)) <= toleranceDeg
    }

    fun cardinalLabel(degrees: Double, isBengali: Boolean): String {
        val normalized = normalizeDegrees(degrees)
        val index = (((normalized + 22.5) % 360.0) / 45.0).toInt() % 8
        return if (isBengali) {
            when (index) {
                0 -> "উত্তর"
                1 -> "উত্তর-পূর্ব"
                2 -> "পূর্ব"
                3 -> "দক্ষিণ-পূর্ব"
                4 -> "দক্ষিণ"
                5 -> "দক্ষিণ-পশ্চিম"
                6 -> "পশ্চিম"
                else -> "উত্তর-পশ্চিম"
            }
        } else {
            when (index) {
                0 -> "North"
                1 -> "NE"
                2 -> "East"
                3 -> "SE"
                4 -> "South"
                5 -> "SW"
                6 -> "West"
                else -> "NW"
            }
        }
    }
}
