package com.kumpello.whereiseveryone.feature.main.ui.map

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.kumpello.whereiseveryone.core.ui.theme.AppSize
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.core.ui.theme.USER_PUCK_COLOR
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme
import com.kumpello.whereiseveryone.data.model.PointOfInterest
import com.kumpello.whereiseveryone.feature.main.R
import com.kumpello.whereiseveryone.feature.main.ui.components.rememberMaxDisplayRefreshRate
import com.kumpello.whereiseveryone.feature.main.ui.model.Friend
import com.kumpello.whereiseveryone.feature.main.ui.model.Location
import com.mapbox.geojson.Point
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.ImageHolder
import com.mapbox.maps.MapboxExperimental
import com.mapbox.maps.coroutine.styleLoadedEvents
import com.mapbox.maps.extension.compose.MapEffect
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.rememberMapState
import com.mapbox.maps.extension.compose.style.BooleanValue
import com.mapbox.maps.extension.compose.style.sources.generated.GeoJsonSourceState
import com.mapbox.maps.extension.compose.style.standard.MapboxStandardStyle
import com.mapbox.maps.extension.compose.style.standard.rememberStandardStyleState
import com.mapbox.maps.plugin.LocationPuck2D
import com.mapbox.maps.plugin.PuckBearing
import com.mapbox.maps.plugin.gestures.generated.GesturesSettings
import com.mapbox.maps.plugin.locationcomponent.DefaultLocationProvider
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.viewport.DEFAULT_FOLLOW_PUCK_VIEWPORT_STATE_PITCH
import com.mapbox.maps.plugin.viewport.data.DefaultViewportTransitionOptions
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.roundToInt

@OptIn(MapboxExperimental::class)
@Composable
fun Map(
    modifier: Modifier = Modifier,
    state: MapSettings,
    actions: Flow<MapViewModel.Action>,
    friendsPositions: List<Friend>,
    event: (MapViewModel.Event) -> Unit,
    trackCameraBearing: Boolean = true,
    isCarMode: Boolean = false,
    pointsOfInterest: List<PointOfInterest> = emptyList(),
    showPointsOfInterest: Boolean = true,
    friendLocationToShow: Location? = null,
    selectedFriendUsername: String? = null,
) {
    if (LocalInspectionMode.current) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.DarkGray),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.map_placeholder),
                color = androidx.compose.ui.graphics.Color.White
            )
        }
        return
    }

    val fpsLimit = state.fpsLimit.forDisplay(rememberMaxDisplayRefreshRate())
    val roadAheadPadding = LocalWindowInfo.current.containerSize.height * 0.35
    val mapViewportState = rememberMapViewportState {
        if (friendLocationToShow == null) {
            transitionToFollowPuckState(
                followPuckViewportStateOptions = followPuckOptions(state.zoom, isCarMode, roadAheadPadding)
            )
        }
    }
    val mapState = rememberMapState {
        gesturesState.gesturesSettings = GesturesSettings {
            rotateEnabled = true
            pinchToZoomEnabled = true
            pitchEnabled = true
        }
    }

    val currentEvent by rememberUpdatedState(event)
    val currentCarMode by rememberUpdatedState(isCarMode)
    val currentRoadAheadPadding by rememberUpdatedState(roadAheadPadding)
    LaunchedEffect(isCarMode, roadAheadPadding) {
        if (friendLocationToShow != null) return@LaunchedEffect
        mapViewportState.transitionToFollowPuckState(
            followPuckViewportStateOptions = followPuckOptions(state.zoom, isCarMode, roadAheadPadding),
            defaultTransitionOptions = DefaultViewportTransitionOptions.Builder().maxDurationMs(500L).build(),
        )
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, mapViewportState, friendLocationToShow) {
        val location = friendLocationToShow ?: return@LaunchedEffect
        snapshotFlow { mapViewportState.mapViewportStatus != null }.first { it }
        lifecycle.withResumed {
            mapViewportState.idle()
            mapViewportState.setCameraOptions {
                center(Point.fromLngLat(location.lon, location.lat))
                zoom(state.zoom)
                padding(EdgeInsets(0.0, 0.0, 0.0, 0.0))
            }
            currentEvent(MapViewModel.Event.FriendShownOnMap(location))
        }
    }
    val standardStyle = rememberStandardStyleState {
        configurationsState.apply {
            showRoadLabels = BooleanValue(true)
            showPointOfInterestLabels = BooleanValue(!isCarMode)
            showTransitLabels = BooleanValue(!isCarMode)
            showPedestrianRoads = BooleanValue(!isCarMode)
            show3dObjects = BooleanValue(!isCarMode)
        }
    }
    LaunchedEffect(mapViewportState, trackCameraBearing) {
        if (!trackCameraBearing) return@LaunchedEffect
        snapshotFlow { mapViewportState.cameraState?.bearing ?: 0.0 }
            .map { it.roundToInt() }
            .distinctUntilChanged()
            .collect { bearing ->
                currentEvent(MapViewModel.Event.OnCameraUpdate(bearing.toDouble()))
            }
    }

    LaunchedEffect(actions) {
        actions.collect { action ->
            when (action) {
                is MapViewModel.Action.CenterMap -> {
                    mapViewportState.transitionToFollowPuckState(
                        followPuckViewportStateOptions = followPuckOptions(action.zoom, currentCarMode, currentRoadAheadPadding),
                        defaultTransitionOptions = DefaultViewportTransitionOptions.Builder()
                            .maxDurationMs(500L).build()
                    )
                }

                is MapViewModel.Action.Zoom -> {
                    Timber.tag("MAP_UI").d("Zooming to: %s", action.zoom)
                    mapViewportState.transitionToFollowPuckState(
                        followPuckViewportStateOptions = followPuckOptions(action.zoom, currentCarMode, currentRoadAheadPadding),
                        defaultTransitionOptions = DefaultViewportTransitionOptions.Builder()
                            .maxDurationMs(50L).build()
                    )
                }

                else -> Unit
            }
        }
    }

    MapboxMap(
        modifier.fillMaxSize(),
        mapViewportState = mapViewportState,
        mapState = mapState,
        onMapLongClickListener = { point ->
            currentEvent(MapViewModel.Event.OnMapLongClick(point.latitude(), point.longitude()))
            true
        },
        scaleBar = {
            MapScaleBar()
        },
        compass = {
            MapCompass()
        },
        logo = {
            Logo(
                modifier = Modifier
                    .safeDrawingPadding()
                    .padding(
                        start = AppSpacing.sm,
                        bottom = AppSize.mapControl + AppSpacing.lg,
                    )
            )
        },
        attribution = {
            Attribution(
                modifier = Modifier
                    .safeDrawingPadding()
                    .padding(
                        start = AppSpacing.sm,
                        bottom = AppSize.mapControl + AppSpacing.lg,
                    )
            )
        },
        style = {
            MapboxStandardStyle(
                standardStyleState = standardStyle,
                topSlot = {
                    if (showPointsOfInterest) {
                        PointsOfInterestLayer(pointsOfInterest) { currentEvent(MapViewModel.Event.OnPointClick(it)) }
                    }
                }
            )
        }
    ) {
        MapEffect(fpsLimit) { mapView ->
            mapView.setMaximumFps(fpsLimit.fps)
        }

        val context = LocalContext.current
        val puckImages by produceState<PuckImages?>(null, context) {
            value = withContext(Dispatchers.Default) {
                PuckImages(
                    avatar = createAvatarBitmap(null, USER_PUCK_COLOR, sizePx = 120),
                    carAvatar = createCarAvatarBitmap(context, USER_PUCK_COLOR, sizePx = 120),
                    bearing = createTintedBitmap(context, R.drawable.ic_map_friend_ring_sdf, USER_PUCK_COLOR, sizePx = 270),
                )
            }
        }

        MapEffect(puckImages, isCarMode) { mapView ->
            val images = puckImages ?: return@MapEffect
            val map = mapView.mapboxMap
            map.styleLoadedEvents.map { Unit }
                .onStart { if (map.style != null) emit(Unit) }
                .collect {
                    mapView.location.updateSettings {
                        enabled = true
                        locationPuck = LocationPuck2D(
                            topImage = ImageHolder.from(if (isCarMode) images.carAvatar else images.avatar),
                            bearingImage = ImageHolder.from(images.bearing),
                            shadowImage = null,
                            // Keep SDK tracking and animation; draw the visible marker as symbols.
                            opacity = 0f,
                        )
                        puckBearingEnabled = true
                        puckBearing = if (isCarMode) PuckBearing.COURSE else PuckBearing.HEADING
                        slot = null
                        layerAbove = null
                        layerBelow = null
                    }
                    (mapView.location.getLocationProvider() as? DefaultLocationProvider)
                        ?.locationAnimatorOptions { duration = 500L }
                }
        }
        // Use the same layer stack so friend markers and labels draw over the visible puck.
        // Animation updates own the source, so its transient data stays out of saved state.
        val friendsSource = remember { GeoJsonSourceState() }
        FriendAccuracyLayers(friendsSource)
        puckImages?.let { images ->
            UserLocationMarker(
                avatar = if (isCarMode) images.carAvatar else images.avatar,
                bearing = images.bearing,
            )
        }
        FriendMarkerLayers(
            sourceState = friendsSource,
            friends = friendsPositions,
            selectedUsername = selectedFriendUsername,
            onFriendClick = { currentEvent(MapViewModel.Event.OnFriendClick(it)) },
            onFriendLongClick = { currentEvent(MapViewModel.Event.OnFriendLongClick(it)) },
        )
    }
}

private fun followPuckOptions(zoom: Double, driving: Boolean, roadAheadPadding: Double) =
    FollowPuckViewportStateOptions.Builder()
        .zoom(zoom)
        .pitch(if (driving) 60.0 else DEFAULT_FOLLOW_PUCK_VIEWPORT_STATE_PITCH)
        .padding(EdgeInsets(if (driving) roadAheadPadding else 0.0, 0.0, 0.0, 0.0))
        .build()

private data class PuckImages(
    val avatar: Bitmap,
    val carAvatar: Bitmap,
    val bearing: Bitmap,
)

@Preview(name = "Light", showBackground = true, widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Dark", showBackground = true, widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MapPreview() {
    WhereIsEveryoneTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Map(
                modifier = Modifier.fillMaxSize(),
                state = MapSettings(),
                actions = emptyFlow(),
                friendsPositions = emptyList(),
                event = {}
            )
        }
    }
}
