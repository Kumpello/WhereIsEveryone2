package com.kumpello.whereiseveryone.feature.main.location

import com.google.android.gms.location.DetectedActivity
import com.kumpello.whereiseveryone.data.model.LocationData
import com.kumpello.whereiseveryone.main.map.presentation.LocationForegroundService
import com.kumpello.whereiseveryone.main.map.presentation.backgroundLocationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationRefreshPolicyTest {
    @Test
    fun `paused sharing serves the visible map locally and stops GPS in background`() {
        assertTrue(shouldAcquireLocations(sharingEnabled = false, appForeground = true, backgroundLocationAllowed = true))
        assertFalse(shouldAcquireLocations(sharingEnabled = false, appForeground = false, backgroundLocationAllowed = true))
        assertTrue(shouldAcquireLocations(sharingEnabled = true, appForeground = false, backgroundLocationAllowed = true))
        assertTrue(shouldAcquireLocations(sharingEnabled = true, appForeground = true, backgroundLocationAllowed = true))
    }

    @Test
    fun `declining background location still lets the visible map acquire fixes`() {
        assertTrue(shouldAcquireLocations(sharingEnabled = true, appForeground = true, backgroundLocationAllowed = false))
        assertFalse(shouldAcquireLocations(sharingEnabled = true, appForeground = false, backgroundLocationAllowed = false))
    }
    @Test
    fun `charging takes priority over visibility and forced foreground`() {
        for (foreground in listOf(false, true)) for (forced in listOf(false, true)) for (car in listOf(false, true)) {
            assertEquals(LocationService.UpdateType.Charging, resolveLocationUpdateType(foreground, forced, isCharging = true, isCarMode = car))
        }
    }

    @Test
    fun `unplugging uses current visibility and respects forced foreground`() {
        assertEquals(LocationService.UpdateType.Background, resolveLocationUpdateType(false, false, false, false))
        assertEquals(LocationService.UpdateType.Foreground, resolveLocationUpdateType(true, false, false, false))
        assertEquals(LocationService.UpdateType.Foreground, resolveLocationUpdateType(false, true, false, false))
        assertEquals(LocationService.UpdateType.CarMode, resolveLocationUpdateType(false, false, false, true))
        assertEquals(LocationService.UpdateType.CarMode, resolveLocationUpdateType(false, true, false, true))
    }

    @Test
    fun `car mode is an acquisition state even when the Activity is stopped`() {
        assertEquals(LocationService.UpdateType.CarMode, resolveLocationUpdateType(false, false, false, true))
        assertEquals(LocationService.UpdateType.CarMode, resolveLocationUpdateType(true, false, false, true))
        assertEquals(1_000L, LocationService.UpdateType.CarMode.uploadIntervalMillis())
        assertEquals(1_000L, LocationService.UpdateType.Charging.uploadIntervalMillis())
        assertEquals(5_000L, LocationService.UpdateType.Foreground.uploadIntervalMillis())
        assertEquals(5_000L, LocationService.UpdateType.Background.uploadIntervalMillis())
    }

    @Test
    fun `only confident stationary and on-foot activity selects an adaptive profile`() {
        assertEquals(BackgroundMotion.Stationary, classifyBackgroundMotion(DetectedActivity.STILL, 75))
        assertEquals(BackgroundMotion.Walking, classifyBackgroundMotion(DetectedActivity.WALKING, 90))
        assertEquals(BackgroundMotion.Walking, classifyBackgroundMotion(DetectedActivity.ON_FOOT, 90))
        assertEquals(BackgroundMotion.Walking, classifyBackgroundMotion(DetectedActivity.RUNNING, 90))
        assertEquals(BackgroundMotion.Unknown, classifyBackgroundMotion(DetectedActivity.STILL, 74))
        assertEquals(BackgroundMotion.Unknown, classifyBackgroundMotion(DetectedActivity.IN_VEHICLE, 95))
    }

    @Test
    fun `background profiles use the requested cadences and preserve the unknown fallback`() {
        val fallback = LocationForegroundService.State().backgroundSettings

        assertSame(fallback, backgroundLocationSettings(fallback, BackgroundMotion.Unknown))
        assertEquals(
            fallback.copy(interval = 750_000L, minInterval = 600_000L, maxDelay = 0L),
            backgroundLocationSettings(fallback, BackgroundMotion.Stationary),
        )
        assertEquals(
            fallback.copy(interval = 150_000L, minInterval = 120_000L, maxDelay = 0L, maxAge = 75_000L),
            backgroundLocationSettings(fallback, BackgroundMotion.Walking),
        )
    }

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
