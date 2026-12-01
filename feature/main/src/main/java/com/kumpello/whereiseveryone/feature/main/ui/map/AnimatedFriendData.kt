package com.kumpello.whereiseveryone.feature.main.ui.map

data class AnimatedFriendData(
    val lat: Double,
    val lon: Double,
    val bearing: Double,
    val opacity: Double,
    val speed: Double,
    val hasBearing: Boolean = true,
    val accuracyMeters: Double? = null,
    val isCarMode: Boolean = false,
    val labelPriority: Int = 0,
)
