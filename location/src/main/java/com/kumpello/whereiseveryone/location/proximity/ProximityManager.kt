package com.kumpello.whereiseveryone.location.proximity

import com.kumpello.whereiseveryone.core.util.calculateDistance
import com.kumpello.whereiseveryone.data.model.FriendsResponse
import com.kumpello.whereiseveryone.data.repository.FriendsStateRepository
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesKey
import com.kumpello.whereiseveryone.data.repository.preferences.PreferencesManager
import com.kumpello.whereiseveryone.location.LocationService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class ProximityManager(
    private val locationService: LocationService,
    private val friendsManager: FriendsStateRepository,
    private val preferencesManager: PreferencesManager,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) {

    suspend fun observeNearbyFriends(): Flow<List<String>> {
        return combine(
            locationService.observeLocation(),
            friendsManager.observeFriends(),
            preferencesManager.observe(PreferencesKey.ProximityDistance).map { it ?: 50 }
        ) { userLocation, friendsResponse, threshold ->
            if (userLocation == null || friendsResponse !is FriendsResponse.FriendsData) {
                return@combine emptyList<String>()
            }

            val now = System.currentTimeMillis()
            friendsResponse.positions.filter { friend ->
                val friendLocation = friend.location ?: return@filter false
                if (!isRecentForProximity(friendLocation.lastUpdate, now)) {
                    return@filter false
                }

                calculateDistance(
                    userLocation.latitude, userLocation.longitude, userLocation.altitude,
                    friendLocation.lat, friendLocation.lon, friendLocation.alt,
                ) <= threshold
            }.map { it.username }.sorted()
        }.distinctUntilChanged().flowOn(defaultDispatcher)
    }
}

internal fun isRecentForProximity(lastUpdate: Long, now: Long): Boolean =
    now - lastUpdate < 30 * 60_000L
