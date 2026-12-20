package com.kumpello.whereiseveryone.core.ui.mapper

import com.kumpello.whereiseveryone.core.ui.model.AccuracyLevel
import com.kumpello.whereiseveryone.core.ui.model.AltDifference
import com.kumpello.whereiseveryone.core.ui.model.LastUpdateAge
import com.kumpello.whereiseveryone.core.util.formatDistance
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationUtilsTest {

    @Test
    fun `distance and speed use the selected language for decimals`() {
        val polish = Locale.forLanguageTag("pl-PL")
        assertEquals("7,20 km", formatDistance(7200.0, polish))
        assertEquals("7.20 km", formatDistance(7200.0, Locale.ENGLISH))
        assertEquals("36,0 km/h", LocationUtils.formatSpeed(10f, polish))
        assertEquals("36.0 km/h", LocationUtils.formatSpeed(10f, Locale.ENGLISH))
    }

    @Test
    fun `convertAccuracy returns correct level`() {
        assertEquals(AccuracyLevel.PERFECT, LocationUtils.convertAccuracy(2f))
        assertEquals(AccuracyLevel.HIGH, LocationUtils.convertAccuracy(5f))
        assertEquals(AccuracyLevel.MEDIUM, LocationUtils.convertAccuracy(10f))
        assertEquals(AccuracyLevel.LOW, LocationUtils.convertAccuracy(20f))
        assertEquals(AccuracyLevel.TRAGIC, LocationUtils.convertAccuracy(40f))
        assertEquals(AccuracyLevel.UNKNOWN, LocationUtils.convertAccuracy(null))
    }

    @Test
    fun `convertAlt returns correct AltDifference`() {
        assertEquals(AltDifference.SOMEWHAT_SAME, LocationUtils.convertAlt(100.0, 120.0))
        assertEquals(AltDifference.WAY_HIGHER, LocationUtils.convertAlt(100.0, 160.0))
        assertEquals(AltDifference.WAY_LOWER, LocationUtils.convertAlt(100.0, 40.0))
    }

    @Test
    fun `convertLastUpdate returns correct age`() {
        val now = System.currentTimeMillis()
        assertEquals(LastUpdateAge.FRESH, LocationUtils.convertLastUpdate(now - 10_000, now))
        assertEquals(LastUpdateAge.NEW, LocationUtils.convertLastUpdate(now - 120_000, now))
        assertEquals(LastUpdateAge.OLD_AS_FUCK, LocationUtils.convertLastUpdate(now - 4_000_000, now))
    }
}
