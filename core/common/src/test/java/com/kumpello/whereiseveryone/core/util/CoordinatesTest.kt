package com.kumpello.whereiseveryone.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CoordinatesTest {
    @Test
    fun `calculateDistance returns reasonable results`() {
        // Distance between (0,0) and (1,0) is approx 111.19 km = 111190 m
        val dist = calculateDistance(0.0, 0.0, 0.0, 1.0, 0.0, 0.0)
        assertEquals(111194.9, dist, 1.0)
    }

    @Test
    fun `calculateBearing returns correct degrees`() {
        // (0,0) to (1,0) is North (0 deg)
        assertEquals(0f, calculateBearing(0.0, 0.0, 1.0, 0.0), 0.1f)
        // (0,0) to (0,1) is East (90 deg)
        assertEquals(90f, calculateBearing(0.0, 0.0, 0.0, 1.0), 0.1f)
    }
}
