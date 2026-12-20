package com.kumpello.whereiseveryone.core.ui.mapper

import com.kumpello.whereiseveryone.core.model.LocationData
import com.kumpello.whereiseveryone.core.ui.model.AltDifference
import com.kumpello.whereiseveryone.core.ui.model.Location

class MapLocationUseCase {
    fun execute(data: LocationData): Location {
        return Location(
            lat = data.lat,
            lon = data.lon,
            bearing = data.bearing,
            alt = AltDifference.SOMEWHAT_SAME,
            accuracy = LocationUtils.convertAccuracy(data.accuracy),
            lastUpdateTime = LocationUtils.formatLastUpdate(data.lastUpdate),
            lastUpdateAge = LocationUtils.convertLastUpdate(data.lastUpdate),
            rawAlt = data.alt,
            rawAccuracy = data.accuracy,
            speed = data.speed,
            isCarMode = data.isCarMode,
            lastUpdateMillis = data.lastUpdate,
        )
    }
}
