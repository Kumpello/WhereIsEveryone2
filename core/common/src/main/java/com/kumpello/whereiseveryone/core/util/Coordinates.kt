package com.kumpello.whereiseveryone.core.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

fun calculateDistance(
    lat1: Double, lon1: Double, alt1: Double?,
    lat2: Double, lon2: Double, alt2: Double?
): Double {
    val r = 6371e3 // Earth's radius in meters
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val deltaPhi = Math.toRadians(lat2 - lat1)
    val deltaLambda = Math.toRadians(lon2 - lon1)

    val a = sin(deltaPhi / 2).pow(2.0) +
            cos(phi1) * cos(phi2) *
            sin(deltaLambda / 2).pow(2.0)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))

    val horizontalDistance = r * c
    val verticalDistance = (alt2 ?: 0.0) - (alt1 ?: 0.0)

    return sqrt(horizontalDistance.pow(2.0) + verticalDistance.pow(2.0))
}

fun calculateBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val deltaLambda = Math.toRadians(lon2 - lon1)

    val y = sin(deltaLambda) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)

    val theta = atan2(y, x)
    val bearing = (Math.toDegrees(theta) + 360) % 360

    return bearing.toFloat()
}
