package com.kumpello.whereiseveryone.feature.main.ui.map

import com.kumpello.whereiseveryone.feature.main.ui.model.Friend
import com.mapbox.geojson.Feature
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val ACCURACY_CIRCLE_VERTICES = 64

internal fun friendLabelPriorities(
    friends: Collection<Friend>,
    selectedUsername: String?,
): Map<String, Int> = friends.asSequence()
    .filter { friend -> friend.location != null }
    .sortedWith(
        compareByDescending<Friend> { it.username == selectedUsername }
            .thenByDescending { it.location?.lastUpdateMillis }
            .thenBy { it.username },
    )
    .mapIndexed { priority, friend -> friend.username to priority }
    .toMap()

/** Tracks point and accuracy area changes for Mapbox's partial GeoJSON updates. */
internal class FriendFeatureUpdates(
    private val colorForId: (String) -> Int = ::colorForUsername,
) {
    private var previous: Map<String, AnimatedFriendData> = emptyMap()
    private val colors = mutableMapOf<String, String>()
    private val accuracyAreas = mutableMapOf<String, Polygon>()

    fun update(friends: Map<String, AnimatedFriendData>): Changes {
        val added = mutableListOf<Feature>()
        val updated = mutableListOf<Feature>()
        val removed = mutableListOf<String>()

        previous.keys.filter { it !in friends }.forEach { id ->
            removed += markerId(id)
            if (accuracyAreas.remove(id) != null) removed += accuracyId(id)
            colors.remove(id)
        }

        friends.forEach { (id, data) ->
            val old = previous[id]
            if (old == data) return@forEach

            val color = colors.getOrPut(id) {
                "#" + (colorForId(id) and 0xFFFFFF).toString(16).padStart(6, '0')
            }
            val marker = Feature.fromGeometry(Point.fromLngLat(data.lon, data.lat), null, markerId(id)).apply {
                addStringProperty("id", id)
                addStringProperty("avatarId", "avatar-$id")
                addNumberProperty("bearing", data.bearing)
                addBooleanProperty("hasBearing", data.hasBearing)
                addNumberProperty("opacity", data.opacity)
                addNumberProperty("speed", data.speed)
                addBooleanProperty("isCarMode", data.isCarMode)
                addNumberProperty("labelPriority", data.labelPriority)
            }
            (if (old == null) added else updated).add(marker)

            val oldArea = accuracyAreas[id]
            val positionChanged = old == null || old.lat != data.lat || old.lon != data.lon
            val newArea = if (positionChanged || old.accuracyMeters != data.accuracyMeters) {
                accuracyPolygon(data)
            } else {
                oldArea
            }
            if (newArea == null) {
                if (accuracyAreas.remove(id) != null) removed += accuracyId(id)
            } else if (oldArea !== newArea || old?.opacity != data.opacity) {
                accuracyAreas[id] = newArea
                val area = Feature.fromGeometry(newArea, null, accuracyId(id)).apply {
                    addStringProperty("color", color)
                    addNumberProperty("opacity", data.opacity)
                }
                (if (oldArea == null) added else updated).add(area)
            }
        }

        previous = friends
        return Changes(added, updated, removed)
    }

    data class Changes(
        val added: List<Feature>,
        val updated: List<Feature>,
        val removed: List<String>,
    )
}

private fun markerId(id: String) = "marker:$id"

private fun accuracyId(id: String) = "accuracy:$id"

private fun accuracyPolygon(data: AnimatedFriendData): Polygon? {
    val radius = data.accuracyMeters?.takeIf { it > 0.0 && it < PI * EARTH_RADIUS_METERS } ?: return null
    val latitude = Math.toRadians(data.lat)
    val angularDistance = radius / EARTH_RADIUS_METERS
    val sinLatitude = sin(latitude)
    val cosLatitude = cos(latitude)
    val sinDistance = sin(angularDistance)
    val cosDistance = cos(angularDistance)

    // Keep the ring's longitudes continuous near the antimeridian so Mapbox can wrap it.
    val ring = buildList(ACCURACY_CIRCLE_VERTICES + 1) {
        repeat(ACCURACY_CIRCLE_VERTICES) { index ->
            val bearing = -2.0 * PI * index / ACCURACY_CIRCLE_VERTICES
            val north = sinDistance * cos(bearing)
            val east = sinDistance * sin(bearing)
            val outward = cosLatitude * cosDistance - sinLatitude * north
            val height = sinLatitude * cosDistance + cosLatitude * north
            add(
                Point.fromLngLat(
                    data.lon + Math.toDegrees(atan2(east, outward)),
                    Math.toDegrees(atan2(height, hypot(outward, east))),
                )
            )
        }
        add(first())
    }
    return Polygon.fromLngLats(listOf(ring))
}
