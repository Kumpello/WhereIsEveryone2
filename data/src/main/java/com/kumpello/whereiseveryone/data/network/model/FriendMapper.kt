package com.kumpello.whereiseveryone.data.network.model

import com.kumpello.whereiseveryone.core.model.FriendLocalData
import com.kumpello.whereiseveryone.core.model.LocationData
import com.kumpello.whereiseveryone.core.model.toFriendState

internal fun FriendData.toLocalData() = FriendLocalData(
    username = username,
    status = status,
    state = state.toFriendState(),
    location = location?.let { loc ->
        LocationData(
            lat = loc.latitude,
            lon = loc.longitude,
            bearing = loc.bearing,
            alt = loc.altitude,
            accuracy = loc.accuracy,
            speed = loc.speed,
            lastUpdate = loc.last_update,
            isCarMode = loc.isCarMode,
        )
    },
    friendSince = friend_since,
    pointsOfInterest = pointsOfInterest.map { it.toPointOfInterest() },
)
