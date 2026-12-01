package com.kumpello.whereiseveryone.feature.main.ui.map

import androidx.compose.runtime.mutableStateMapOf
import com.kumpello.whereiseveryone.data.model.FriendState
import com.kumpello.whereiseveryone.feature.main.ui.mapper.LocationUtils
import com.kumpello.whereiseveryone.feature.main.ui.model.AccuracyLevel
import com.kumpello.whereiseveryone.feature.main.ui.model.AltDifference
import com.kumpello.whereiseveryone.feature.main.ui.model.Friend
import com.kumpello.whereiseveryone.feature.main.ui.model.LastUpdateAge
import com.kumpello.whereiseveryone.feature.main.ui.model.Location
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendFeatureUpdatesTest {
    private val position = AnimatedFriendData(
        lat = 52.2296756,
        lon = 21.0122287,
        bearing = 359.0,
        opacity = 0.75,
        speed = 2.0,
    )

    @Test
    fun `initial feature has stable ID and retains precise coordinates and styling`() {
        val updates = FriendFeatureUpdates { 0xFF012345.toInt() }
        val changes = updates.update(mapOf("alice" to position))
        val feature = changes.added.single()
        val point = feature.geometry() as Point
        assertEquals("marker:alice", feature.id())
        assertEquals(position.lat, point.latitude(), 0.0)
        assertEquals(position.lon, point.longitude(), 0.0)
        assertEquals("alice", feature.getStringProperty("id"))
        assertEquals("avatar-alice", feature.getStringProperty("avatarId"))
        assertEquals(position.bearing, feature.getNumberProperty("bearing").toDouble(), 0.0)
        assertEquals(position.opacity, feature.getNumberProperty("opacity").toDouble(), 0.0)
        assertEquals(position.speed, feature.getNumberProperty("speed").toDouble(), 0.0)
        assertTrue(changes.updated.isEmpty())
        assertTrue(changes.removed.isEmpty())
    }

    @Test
    fun `identical snapshot submits no work`() {
        val updates = FriendFeatureUpdates { 0 }
        updates.update(mapOf("alice" to position))
        val changes = updates.update(mapOf("alice" to position.copy()))
        assertTrue(changes.added.isEmpty())
        assertTrue(changes.updated.isEmpty())
        assertTrue(changes.removed.isEmpty())
    }

    @Test
    fun `animation state snapshots stay immutable while the live map changes`() {
        val state = mutableStateMapOf("alice" to position)
        val snapshot = state.toMap()
        val updates = FriendFeatureUpdates { 0 }
        updates.update(snapshot)
        state["alice"] = position.copy(speed = 3.0)
        assertEquals(position, snapshot.getValue("alice"))
        val changes = updates.update(state.toMap())
        assertEquals("marker:alice", changes.updated.single().id())
        assertEquals(3.0, changes.updated.single().getNumberProperty("speed").toDouble(), 0.0)
    }

    @Test
    fun `one moving friend among a thousand rebuilds only its point and accuracy area`() {
        var colorComputations = 0
        val updates = FriendFeatureUpdates { colorComputations++; 0 }
        val located = position.copy(accuracyMeters = 30.0)
        val friends = (1..1000).associate { "friend-$it" to located }
        assertEquals(2000, updates.update(friends).added.size)

        val moved = located.copy(lat = located.lat + 0.000001)
        val changes = updates.update(friends + ("friend-500" to moved))
        assertEquals(listOf("marker:friend-500", "accuracy:friend-500"), changes.updated.map { it.id() })
        assertTrue(changes.added.isEmpty())
        assertTrue(changes.removed.isEmpty())
        assertEquals(1000, colorComputations)
    }

    @Test
    fun `adding removing and updating friends are separate operations`() {
        val updates = FriendFeatureUpdates { 0 }
        updates.update(mapOf("alice" to position, "bob" to position))
        val changes = updates.update(mapOf(
            "alice" to position.copy(opacity = 0.3),
            "charlie" to position,
        ))
        assertEquals("marker:charlie", changes.added.single().id())
        assertEquals("marker:alice", changes.updated.single().id())
        assertEquals(listOf("marker:bob"), changes.removed)
    }

    @Test
    fun `previously submitted features are not mutated by later animation frames`() {
        val updates = FriendFeatureUpdates { 0 }
        val first = updates.update(mapOf("alice" to position)).added.single()
        val second = updates.update(mapOf("alice" to position.copy(bearing = 1.0))).updated.single()
        assertEquals(359.0, first.getNumberProperty("bearing").toDouble(), 0.0)
        assertEquals(1.0, second.getNumberProperty("bearing").toDouble(), 0.0)
    }

    @Test
    fun `clearing friends removes features and releases their cached colors`() {
        var colorComputations = 0
        val updates = FriendFeatureUpdates { colorComputations++; 0 }
        updates.update(mapOf("alice" to position))
        assertEquals(listOf("marker:alice"), updates.update(emptyMap()).removed)
        assertEquals("marker:alice", updates.update(mapOf("alice" to position)).added.single().id())
        assertEquals(2, colorComputations)
    }

    @Test
    fun `missing GPS course updates only its friend and north remains a valid direction`() {
        val updates = FriendFeatureUpdates { 0 }
        val north = position.copy(bearing = 0.0)
        val first = updates.update(mapOf("driver" to north, "other" to position))
        val original = first.added.single { it.id() == "marker:driver" }
        assertTrue(original.getBooleanProperty("hasBearing"))
        assertEquals(0.0, original.getNumberProperty("bearing").toDouble(), 0.0)

        val unknown = updates.update(mapOf("driver" to north.copy(hasBearing = false), "other" to position))
        val changed = unknown.updated.single()
        assertEquals("marker:driver", changed.id())
        assertEquals(false, changed.getBooleanProperty("hasBearing"))
        assertTrue(original.getBooleanProperty("hasBearing"))
        assertTrue(unknown.added.isEmpty())
        assertTrue(unknown.removed.isEmpty())
        val restored = updates.update(mapOf("driver" to north, "other" to position))
        assertTrue(restored.updated.single().getBooleanProperty("hasBearing"))
    }


    @Test
    fun `accuracy boundary is a meter radius even across the antimeridian`() {
        val updates = FriendFeatureUpdates { 0xFF012345.toInt() }
        val located = position.copy(lon = 179.9999, accuracyMeters = 30.0)
        val features = updates.update(mapOf("alice" to located)).added
        val area = features.single { it.id() == "accuracy:alice" }
        val ring = (area.geometry() as Polygon).coordinates().single()
        assertEquals("#012345", area.getStringProperty("color"))
        assertEquals(located.opacity, area.getNumberProperty("opacity").toDouble(), 0.0)
        assertEquals(ring.first(), ring.last())
        assertTrue(ring.any { it.longitude() > 180.0 })
        ring.forEach { point ->
            val distance = LocationUtils.calculateDistance(
                located.lat, located.lon, null, point.latitude(), point.longitude(), null
            )
            assertEquals(30.0, distance, 0.001)
        }
    }

    @Test
    fun `heading or label priority changes do not rebuild an accuracy area`() {
        val updates = FriendFeatureUpdates { 0 }
        val located = position.copy(accuracyMeters = 30.0)
        updates.update(mapOf("alice" to located))
        val changes = updates.update(mapOf("alice" to located.copy(bearing = 0.0, labelPriority = 4)))
        val point = changes.updated.single()
        assertEquals("marker:alice", point.id())
        assertEquals(4, point.getNumberProperty("labelPriority").toInt())
    }

    @Test
    fun `missing and invalid accuracy remove the area without removing the marker`() {
        val updates = FriendFeatureUpdates { 0 }
        val located = position.copy(accuracyMeters = 30.0)
        updates.update(mapOf("alice" to located))

        for (invalid in listOf(null, 0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val unknown = updates.update(mapOf("alice" to position.copy(accuracyMeters = invalid)))
            assertEquals(listOf("accuracy:alice"), unknown.removed)
            assertTrue(unknown.added.isEmpty())
            val restored = updates.update(mapOf("alice" to located))
            assertEquals("accuracy:alice", restored.added.single().id())
        }

        assertEquals(listOf("marker:alice", "accuracy:alice"), updates.update(emptyMap()).removed)
    }

    @Test
    fun `label priority puts the selected friend first then newest fixes with stable ties`() {
        val older = friend("older", 1000L)
        val selected = friend("selected", 999L)
        val late = friend("late", 1001L)
        val early = friend("early", 1001L)
        val noFix = friend("no-fix", 1002L).copy(location = null)
        val priorities = friendLabelPriorities(listOf(older, selected, late, early, noFix), "selected")
        assertEquals(mapOf("selected" to 0, "early" to 1, "late" to 2, "older" to 3), priorities)
    }

    private fun friend(username: String, lastUpdate: Long) = Friend(
        username = username,
        status = "",
        state = FriendState.ACCEPTED,
        location = Location(
            lat = position.lat,
            lon = position.lon,
            bearing = null,
            alt = AltDifference.SOMEWHAT_SAME,
            rawAlt = null,
            accuracy = AccuracyLevel.UNKNOWN,
            rawAccuracy = null,
            speed = null,
            lastUpdateTime = "",
            lastUpdateAge = LastUpdateAge.FRESH,
            lastUpdateMillis = lastUpdate,
        )
    )
}
