package com.kumpello.whereiseveryone.location

internal fun resolveLocationUpdateType(
    appForeground: Boolean,
    forcedForeground: Boolean,
    isCharging: Boolean,
    isCarMode: Boolean,
): LocationService.UpdateType = when {
    isCharging -> LocationService.UpdateType.Charging
    isCarMode -> LocationService.UpdateType.CarMode
    appForeground || forcedForeground -> LocationService.UpdateType.Foreground
    else -> LocationService.UpdateType.Background
}

internal fun shouldAcquireLocations(
    sharingEnabled: Boolean,
    appForeground: Boolean,
    backgroundLocationAllowed: Boolean,
) = appForeground || (sharingEnabled && backgroundLocationAllowed)

internal fun LocationService.UpdateType.uploadIntervalMillis(): Long = when (this) {
    LocationService.UpdateType.Charging, LocationService.UpdateType.CarMode -> 1_000L
    LocationService.UpdateType.Foreground, LocationService.UpdateType.Background -> 5_000L
}
