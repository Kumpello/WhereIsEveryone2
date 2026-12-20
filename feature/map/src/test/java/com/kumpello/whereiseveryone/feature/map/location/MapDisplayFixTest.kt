package com.kumpello.whereiseveryone.feature.map.location

import com.kumpello.whereiseveryone.core.model.LocationData
import com.kumpello.whereiseveryone.location.LocationService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapDisplayFixTest {
    @Test
    fun `display correction preserves GPS vector and never replaces the acquired fix`() {
        val now = 1_800_000_000_000L
        val raw = LocationData(52.0, 21.0001, 90f, null, 10f, 20f, now, true)
        val snapped = raw.copy(lon = 21.0)
        val status = LocationService.Status(isCarMode = true)
        assertEquals(snapped, mapDisplayFix(raw, snapped, status, now))
        assertEquals(90f, raw.bearing)
        assertEquals(21.0001, raw.lon, 0.0)
        assertEquals(90f, mapDisplayFix(raw, snapped.copy(bearing = 180f, speed = 0f), status, now)!!.bearing)
        assertEquals(20f, mapDisplayFix(raw, snapped.copy(bearing = 180f, speed = 0f), status, now)!!.speed)
        assertEquals(raw, mapDisplayFix(raw, snapped, status.copy(isCarMode = false), now))
        assertEquals(raw, mapDisplayFix(raw, snapped, status.copy(isAppForeground = false), now))
        assertEquals(raw, mapDisplayFix(raw, snapped, status, now + 10_001))
        assertEquals(raw, mapDisplayFix(raw, snapped.copy(lastUpdate = now - 1_001), status, now))
        assertEquals(raw, mapDisplayFix(raw, snapped.copy(lastUpdate = now + 1), status, now))
        assertNull(mapDisplayFix(null, snapped, status, now))
    }
}
