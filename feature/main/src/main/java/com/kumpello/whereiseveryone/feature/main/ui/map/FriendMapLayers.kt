package com.kumpello.whereiseveryone.feature.main.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kumpello.whereiseveryone.core.ui.theme.AppSize
import com.kumpello.whereiseveryone.feature.main.R
import com.kumpello.whereiseveryone.feature.main.ui.model.Friend
import com.mapbox.geojson.FeatureCollection
import com.mapbox.maps.MapboxDelicateApi
import com.mapbox.maps.MapboxExperimental
import com.mapbox.maps.coroutine.styleLoadedEvents
import com.mapbox.maps.extension.compose.MapEffect
import com.mapbox.maps.extension.compose.style.BooleanValue
import com.mapbox.maps.extension.compose.style.ColorValue
import com.mapbox.maps.extension.compose.style.DoubleValue
import com.mapbox.maps.extension.compose.style.layers.Filter
import com.mapbox.maps.extension.compose.style.layers.FormattedValue
import com.mapbox.maps.extension.compose.style.layers.ImageValue
import com.mapbox.maps.extension.compose.style.layers.generated.FillLayer
import com.mapbox.maps.extension.compose.style.layers.generated.IconPitchAlignmentValue
import com.mapbox.maps.extension.compose.style.layers.generated.IconRotationAlignmentValue
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayer
import com.mapbox.maps.extension.compose.style.layers.generated.SymbolLayer
import com.mapbox.maps.extension.compose.style.layers.generated.TextAnchorValue
import com.mapbox.maps.extension.compose.style.layers.generated.TextPitchAlignmentValue
import com.mapbox.maps.extension.compose.style.layers.generated.TextRotationAlignmentValue
import com.mapbox.maps.extension.compose.style.rememberStyleImage
import com.mapbox.maps.extension.compose.style.sources.generated.GeoJsonSourceState
import com.mapbox.maps.extension.style.expressions.generated.Expression
import com.mapbox.maps.extension.style.sources.addGeoJSONSourceFeatures
import com.mapbox.maps.extension.style.sources.generated.GeoJsonSource
import com.mapbox.maps.extension.style.sources.getSourceAs
import com.mapbox.maps.extension.style.sources.removeGeoJSONSourceFeatures
import com.mapbox.maps.extension.style.sources.updateGeoJSONSourceFeatures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.roundToInt

private const val FRIEND_DOT_SIZE_DP = 10.0
private const val FRIEND_CAR_SIZE_DP = 14.0
private const val FRIEND_NAME_GAP_DP = 4.0
private const val AVATAR_UPLOAD_BATCH_SIZE = 32
private val pointFeatures = Expression.eq(Expression.geometryType(), Expression.literal("Point"))
private val accuracyFeatures = Expression.eq(Expression.geometryType(), Expression.literal("Polygon"))
private val friendOpacity = Expression.get("opacity")

@Composable
internal fun FriendAccuracyLayers(sourceState: GeoJsonSourceState) {
    val friendColor = ColorValue(Expression.toColor(Expression.get("color")))
    FillLayer(sourceState = sourceState, layerId = "friends-accuracy-fill") {
        filter = Filter(accuracyFeatures)
        fillColor = friendColor
        fillOutlineColor = ColorValue(Color.Transparent)
        fillOpacity = DoubleValue(Expression.product(friendOpacity, Expression.literal(0.1)))
        fillEmissiveStrength = DoubleValue(1.0)
    }
    LineLayer(sourceState = sourceState, layerId = "friends-accuracy-outline") {
        filter = Filter(accuracyFeatures)
        lineColor = friendColor
        lineOpacity = DoubleValue(friendOpacity)
        lineWidth = DoubleValue(1.0)
        lineEmissiveStrength = DoubleValue(1.0)
    }
}

@OptIn(MapboxExperimental::class)
@Composable
internal fun FriendMarkerLayers(
    sourceState: GeoJsonSourceState,
    friends: List<Friend>,
    selectedUsername: String?,
    onFriendClick: (Friend) -> Unit,
    onFriendLongClick: (Friend) -> Unit,
) {
    val friendsById = remember(friends) { friends.associateBy(Friend::username) }
    val currentFriends by rememberUpdatedState(friendsById)
    val currentOnFriendClick by rememberUpdatedState(onFriendClick)
    val currentOnFriendLongClick by rememberUpdatedState(onFriendLongClick)
    val labelPriorities = remember(friendsById, selectedUsername) {
        friendLabelPriorities(friendsById.values, selectedUsername)
    }
    val displayedFriends = remember { mutableStateMapOf<String, AnimatedFriendData>() }
    val avatarModes = remember(friendsById) {
        buildMap {
            friendsById.values.forEach { friend ->
                friend.location?.let { put(friend.username, it.isCarMode) }
            }
        }
    }

    // Animation frames update the source from a coroutine.
    friendsById.values.forEach { friend ->
        val location = friend.location ?: return@forEach
        val bearing = location.bearing?.takeIf { it.isFinite() }
        val target = AnimatedFriendData(
            lat = location.lat,
            lon = location.lon,
            bearing = bearing?.toDouble() ?: 0.0,
            opacity = location.lastUpdateAge.opacity,
            speed = location.speed?.takeIf { it.isFinite() }?.toDouble() ?: 0.0,
            hasBearing = bearing != null,
            accuracyMeters = location.rawAccuracy?.toDouble(),
            isCarMode = location.isCarMode,
            labelPriority = labelPriorities.getValue(friend.username),
        )
        key(friend.username) {
            AnimatedFriendEffect(
                id = friend.username,
                target = target,
                onUpdate = { displayedFriends[friend.username] = it },
                onRemoved = { displayedFriends.remove(friend.username) },
            )
        }
    }

    UploadFriendMarkerImages(avatarModes)
    val bearingImage = rememberStyleImage(
        imageId = "friend-heading",
        resourceId = R.drawable.ic_map_friend_heading,
    )
    val isCarMode = Expression.get("isCarMode")
    SymbolLayer(sourceState = sourceState, layerId = "friends-heading") {
        filter = Filter(
            Expression.all(
                pointFeatures,
                Expression.toBoolean(Expression.get("hasBearing")),
                Expression.gte(Expression.get("speed"), Expression.literal(1.0)),
            ),
        )
        iconImage = ImageValue(bearingImage)
        iconSize = DoubleValue(Expression.switchCase(isCarMode, Expression.literal(1.25), Expression.literal(1.0)))
        iconRotate = DoubleValue(Expression.get("bearing"))
        iconRotationAlignment = IconRotationAlignmentValue.MAP
        iconPitchAlignment = IconPitchAlignmentValue.VIEWPORT
        iconOpacity = DoubleValue(friendOpacity)
        iconAllowOverlap = BooleanValue(true)
        iconIgnorePlacement = BooleanValue(true)
        iconOcclusionOpacity = DoubleValue(1.0)
        iconEmissiveStrength = DoubleValue(1.0)
    }

    val density = LocalDensity.current
    val tapPadding = with(density) {
        ((AppSize.touchTarget - FRIEND_DOT_SIZE_DP.dp) / 2).toPx().toDouble()
    }
    SymbolLayer(sourceState = sourceState, layerId = "friends-avatar-layer") {
        filter = Filter(pointFeatures)
        iconImage = ImageValue(Expression.get("avatarId"))
        iconRotationAlignment = IconRotationAlignmentValue.VIEWPORT
        iconPitchAlignment = IconPitchAlignmentValue.VIEWPORT
        iconOpacity = DoubleValue(friendOpacity)
        iconAllowOverlap = BooleanValue(true)
        iconIgnorePlacement = BooleanValue(true)
        iconOcclusionOpacity = DoubleValue(1.0)
        iconEmissiveStrength = DoubleValue(1.0)

        interactionsState.onClicked(radius = tapPadding) { feature, _ ->
            val friend = currentFriends[feature.properties.getString("id")] ?: return@onClicked false
            currentOnFriendClick(friend)
            true
        }
        interactionsState.onLongClicked(radius = tapPadding) { feature, _ ->
            val friend = currentFriends[feature.properties.getString("id")] ?: return@onLongClicked false
            currentOnFriendLongClick(friend)
            true
        }
    }

    val nameSize = with(density) { 13.sp.toDp().value.toDouble() }
    val dotNameOffset = ((FRIEND_DOT_SIZE_DP / 2.0) + FRIEND_NAME_GAP_DP) / nameSize
    val carNameOffset = ((FRIEND_CAR_SIZE_DP / 2.0) + FRIEND_NAME_GAP_DP) / nameSize
    SymbolLayer(sourceState = sourceState, layerId = "friends-names") {
        filter = Filter(pointFeatures)
        textField = FormattedValue(Expression.get("id"))
        textSize = DoubleValue(nameSize)
        textAnchor = TextAnchorValue.BOTTOM
        textRadialOffset = DoubleValue(
            Expression.switchCase(
                isCarMode,
                Expression.literal(carNameOffset),
                Expression.literal(dotNameOffset),
            )
        )
        textRotationAlignment = TextRotationAlignmentValue.VIEWPORT
        textPitchAlignment = TextPitchAlignmentValue.VIEWPORT
        textColor = ColorValue(Color.Black)
        textHaloColor = ColorValue(Color.White)
        textHaloWidth = DoubleValue(1.0)
        textOpacity = DoubleValue(friendOpacity)
        textEmissiveStrength = DoubleValue(1.0)
        textOcclusionOpacity = DoubleValue(1.0)
        // Lower sort keys are placed first. The separate marker layer always shows its icons.
        symbolSortKey = DoubleValue(Expression.get("labelPriority"))
    }

    UpdateFriendsGeoJsonSource(displayedFriends, sourceState)
}

@Composable
private fun UploadFriendMarkerImages(avatarModes: Map<String, Boolean>) {
    val context = LocalContext.current
    val currentAvatarModes by rememberUpdatedState(avatarModes)
    MapEffect(context) { mapView ->
        val map = mapView.mapboxMap
        val pixelRatio = map.pixelRatio
        map.styleLoadedEvents.map { map.style }
            .onStart { emit(map.style) }
            .filterNotNull()
            .collectLatest { style ->
                val uploaded = mutableMapOf<String, Boolean>()
                snapshotFlow { currentAvatarModes }.collect { modes ->
                    (uploaded.keys - modes.keys).forEach { username ->
                        style.removeStyleImage("avatar-$username")
                        uploaded.remove(username)
                    }
                    val changed = modes.keys.filter { uploaded[it] != modes.getValue(it) }
                    changed.chunked(AVATAR_UPLOAD_BATCH_SIZE).forEach { batch ->
                        val images = withContext(Dispatchers.Default) {
                            batch.associateWith { username ->
                                val color = colorForUsername(username)
                                if (modes.getValue(username)) {
                                    createTintedBitmap(
                                        context, R.drawable.ic_map_car, color,
                                        sizePx = (FRIEND_CAR_SIZE_DP * pixelRatio).roundToInt(),
                                    )
                                } else {
                                    createAvatarBitmap(null, color, sizePx = (FRIEND_DOT_SIZE_DP * pixelRatio).roundToInt())
                                }
                            }
                        }
                        images.forEach { (username, bitmap) ->
                            style.addImage("avatar-$username", bitmap)
                                .onError { Timber.tag("MAP_UI").w("Unable to add friend marker image") }
                                .onValue { uploaded[username] = modes.getValue(username) }
                        }
                    }
                }
            }
    }
}

/**
 * Build changed features on a worker and send batches to Mapbox. Reset the collection
 * only when a style loads because a full replacement also discards queued partial updates.
 */
@OptIn(MapboxExperimental::class, MapboxDelicateApi::class)
@Composable
private fun UpdateFriendsGeoJsonSource(
    displayedFriends: SnapshotStateMap<String, AnimatedFriendData>,
    sourceState: GeoJsonSourceState,
) {
    MapEffect(sourceState) { mapView ->
        val map = mapView.mapboxMap
        map.styleLoadedEvents.map { map.style }
            .onStart { emit(map.style) }
            .filterNotNull()
            .collectLatest { style ->
                val source = style.getSourceAs<GeoJsonSource>(sourceState.sourceId)
                    ?: return@collectLatest
                val features = FriendFeatureUpdates()
                var initialized = false
                snapshotFlow { displayedFriends.toMap() }
                    .conflate()
                    .map(features::update)
                    .flowOn(Dispatchers.Default)
                    .collect { changes ->
                        if (!initialized) {
                            source.featureCollection(FeatureCollection.fromFeatures(changes.added))
                            initialized = true
                        } else {
                            if (changes.removed.isNotEmpty()) source.removeGeoJSONSourceFeatures(changes.removed)
                            if (changes.added.isNotEmpty()) source.addGeoJSONSourceFeatures(changes.added)
                            if (changes.updated.isNotEmpty()) source.updateGeoJSONSourceFeatures(changes.updated)
                        }
                    }
            }
    }
}
