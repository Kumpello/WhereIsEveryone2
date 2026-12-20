package com.kumpello.whereiseveryone.data.local.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.kumpello.whereiseveryone.core.model.FriendLocalData
import com.kumpello.whereiseveryone.core.model.LocationData
import com.kumpello.whereiseveryone.core.model.toFriendState

@Entity(tableName = "friends")
internal data class FriendDatabaseEntity(
    @PrimaryKey val username: String,
    val status: String,
    val state: String,
    @Embedded val location: UserInfoEntity?,
    val friendSince: Long?
)

internal data class UserInfoEntity(
    val latitude: Double,
    val longitude: Double,
    val bearing: Float?,
    val altitude: Double?,
    val accuracy: Float?,
    val speed: Float?,
    val lastUpdate: Long,
    val isCarMode: Boolean = false,
)

internal fun FriendLocalData.toDatabaseEntity() = FriendDatabaseEntity(
    username = username,
    status = status,
    state = state.state,
    location = location?.let {
        UserInfoEntity(
            latitude = it.lat,
            longitude = it.lon,
            bearing = it.bearing,
            altitude = it.alt,
            accuracy = it.accuracy,
            speed = it.speed,
            lastUpdate = it.lastUpdate,
            isCarMode = it.isCarMode,
        )
    },
    friendSince = friendSince
)

internal fun FriendDatabaseEntity.toDomain() = FriendLocalData(
    username = username,
    status = status,
    state = state.toFriendState(),
    location = location?.let {
        LocationData(
            lat = it.latitude,
            lon = it.longitude,
            bearing = it.bearing,
            alt = it.altitude,
            accuracy = it.accuracy,
            speed = it.speed,
            lastUpdate = it.lastUpdate,
            isCarMode = it.isCarMode,
        )
    },
    friendSince = friendSince
)
