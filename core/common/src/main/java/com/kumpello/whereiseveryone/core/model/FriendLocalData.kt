package com.kumpello.whereiseveryone.core.model

data class FriendLocalData(
    val username: String,
    val status: String,
    val state: FriendState,
    val location: LocationData?,
    val friendSince: Long?,
    val pointsOfInterest: List<PointOfInterest> = emptyList(),
)
