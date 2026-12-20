package com.kumpello.whereiseveryone.core.ui.mapper

import com.kumpello.whereiseveryone.core.ui.model.AccuracyLevel
import com.kumpello.whereiseveryone.core.ui.model.AltDifference
import com.kumpello.whereiseveryone.core.ui.model.LastUpdateAge
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object LocationUtils {

    fun convertAccuracy(accuracy: Float?): AccuracyLevel {
        if (accuracy == null) return AccuracyLevel.UNKNOWN
        return when {
            accuracy > 30f -> AccuracyLevel.TRAGIC
            accuracy > 15f -> AccuracyLevel.LOW
            accuracy > 7.5f -> AccuracyLevel.MEDIUM
            accuracy > 3f -> AccuracyLevel.HIGH
            else -> AccuracyLevel.PERFECT
        }
    }

    fun convertAlt(userAlt: Double?, friendAlt: Double?): AltDifference {
        if (userAlt == null || friendAlt == null) return AltDifference.SOMEWHAT_SAME
        val difference = friendAlt - userAlt
        return when {
            difference < -50.0 -> AltDifference.WAY_LOWER
            difference > 50.0 -> AltDifference.WAY_HIGHER
            else -> AltDifference.SOMEWHAT_SAME
        }
    }

    fun convertLastUpdate(lastUpdate: Long, now: Long = System.currentTimeMillis()): LastUpdateAge {
        val duration = now - lastUpdate
        return when {
            duration < 60_000L -> LastUpdateAge.FRESH
            duration < 300_000L -> LastUpdateAge.NEW
            duration < 900_000L -> LastUpdateAge.SOMEWHAT_NEW
            duration < 1_800_000L -> LastUpdateAge.SOMEWHAT_OLD
            duration < 3_600_000L -> LastUpdateAge.OLD
            else -> LastUpdateAge.OLD_AS_FUCK
        }
    }

    fun formatLastUpdate(timestamp: Long): String {
        val javaInstant = Instant.ofEpochMilli(timestamp)
        val formatter = DateTimeFormatter.ofPattern("HH:mm:ss dd.MM.yyyy")
            .withZone(ZoneId.systemDefault())
        return formatter.format(javaInstant)
    }

    fun formatDate(timestamp: Long): String {
        val javaInstant = Instant.ofEpochMilli(timestamp)
        val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
            .withZone(ZoneId.systemDefault())
        return formatter.format(javaInstant)
    }

    fun formatSpeed(speed: Float?, locale: Locale = Locale.getDefault()): String? {
        if (speed == null) return null
        val kmh = speed * 3.6f
        return String.format(locale, "%.1f km/h", kmh)
    }
}
