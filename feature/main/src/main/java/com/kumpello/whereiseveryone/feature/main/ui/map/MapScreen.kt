package com.kumpello.whereiseveryone.feature.main.ui.map

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.kumpello.whereiseveryone.core.presentation.ScreenState
import com.kumpello.whereiseveryone.core.ui.components.AppDialog
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme
import com.kumpello.whereiseveryone.feature.main.navigation.MainRoute
import com.kumpello.whereiseveryone.feature.main.ui.components.LocationPermissionDialog
import com.kumpello.whereiseveryone.feature.main.location.LocationService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.compose.koinInject

@Composable
fun MapScreen(
    navController: NavController,
    screenViewModel: MapScreenViewModel,
    mapViewModel: MapViewModel,
    onNavigationIconPositioned: (MainRoute, Offset) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val screenState by screenViewModel.state.collectAsStateWithLifecycle()
    val mapState by mapViewModel.state.collectAsStateWithLifecycle()
    val locationService: LocationService = koinInject()

    LifecycleStartEffect(mapViewModel, locationService) {
        mapViewModel.trigger(MapViewModel.Event.OnMapVisibilityChanged(true))
        onStopOrDispose {
            locationService.setMapDisplayLocation(null)
            mapViewModel.trigger(MapViewModel.Event.OnMapVisibilityChanged(false))
        }
    }
    LaunchedEffect(locationService, mapState.isCarMode, mapState.mapDisplayLocation) {
        locationService.setMapDisplayLocation(mapState.mapDisplayLocation.takeIf { mapState.isCarMode })
    }

    LaunchedEffect(screenViewModel) {
        screenViewModel.action.collect { action ->
            when (action) {
                MapScreenViewModel.Action.NavigateFriends -> navController.navigate(MainRoute.Friends())
                MapScreenViewModel.Action.NavigateSettings -> navController.navigate(MainRoute.Settings)
                is MapScreenViewModel.Action.Toast -> Toast.makeText(
                    context,
                    action.id,
                    Toast.LENGTH_SHORT
                ).show()

                is MapScreenViewModel.Action.ShowPermissionSettings -> { /* Handle in Activity */
                }
            }
        }
    }

    BackHandler(screenState.screenState != ScreenState.Map) {
        screenViewModel.trigger(MapScreenViewModel.Event.BackToMap)
    }

    MapScreenContent(
        screenViewState = screenState,
        mapState = mapState,
        mapActions = mapViewModel.action,
        onNavigationIconPositioned = onNavigationIconPositioned,
        onScreenEvent = screenViewModel::trigger,
        onMapEvent = mapViewModel::trigger
    )
}

@Composable
private fun MapScreenContent(
    screenViewState: MapScreenViewModel.ViewState,
    mapState: MapViewModel.ViewState,
    mapActions: Flow<MapViewModel.Action>,
    onScreenEvent: (MapScreenViewModel.Event) -> Unit,
    onMapEvent: (MapViewModel.Event) -> Unit,
    onNavigationIconPositioned: (MainRoute, Offset) -> Unit = { _, _ -> }
) {
    Box(modifier = Modifier.fillMaxSize()) {
        MapContent(
            modifier = Modifier.fillMaxSize(),
            state = mapState,
            actions = mapActions,
            onEvent = onMapEvent
        ) { pointCount, onOpenPoints ->
            MapTopControls(
                modifier = Modifier.align(Alignment.TopEnd),
                pointCount = pointCount,
                onOpenPoints = onOpenPoints,
                incomingFriendRequestCount = screenViewState.incomingFriendRequestCount,
                onNavigationIconPositioned = onNavigationIconPositioned,
                onEvent = onScreenEvent
            )
        }

        if (screenViewState.screenState is ScreenState.Message) {
            AppDialog(onDismiss = { onScreenEvent(MapScreenViewModel.Event.BackToMap) }) {
                MessageFloatingCard(
                    onMessageSent = { onScreenEvent(MapScreenViewModel.Event.BackToMap) },
                    onClose = { onScreenEvent(MapScreenViewModel.Event.BackToMap) }
                )
            }
        }

        if (screenViewState.showPermissionNotification) {
            LocationPermissionDialog(
                showBackgroundHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    screenViewState.permissions[Manifest.permission.ACCESS_BACKGROUND_LOCATION] == false,
                showNotificationHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    screenViewState.permissions[Manifest.permission.POST_NOTIFICATIONS] == false,
                onContinue = { onScreenEvent(MapScreenViewModel.Event.OnPermissionAllow) },
                onDismiss = { onScreenEvent(MapScreenViewModel.Event.OnPermissionDeny) },
            )
        }

        if (screenViewState.showFindMeDialog) {
            FindMeDialog(
                isForcedEnabled = screenViewState.isForcedForegroundEnabled,
                endTime = screenViewState.forcedForegroundEndTime,
                onDismiss = { onScreenEvent(MapScreenViewModel.Event.DismissFindMeDialog) },
                onEnable = { seconds -> onScreenEvent(MapScreenViewModel.Event.EnableForcedForeground(seconds)) },
                onDisable = { onScreenEvent(MapScreenViewModel.Event.DisableForcedForeground) }
            )
        }

        MapBottomControls(
            modifier = Modifier.align(Alignment.BottomEnd),
            onEvent = onMapEvent
        )
    }
}

@Preview(showBackground = true)
@Composable
fun MapScreenPreview() {
    WhereIsEveryoneTheme {
        MapScreenContent(
            screenViewState = MapScreenViewModel.ViewState(
                showPermissionNotification = true,
                permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    mapOf(
                        Manifest.permission.ACCESS_BACKGROUND_LOCATION to false,
                        Manifest.permission.POST_NOTIFICATIONS to false,
                    )
                } else {
                    emptyMap()
                },
                screenState = ScreenState.Map,
                showFindMeDialog = false,
                isForcedForegroundEnabled = false,
                forcedForegroundEndTime = null
            ),
            mapState = previewMapState,
            mapActions = emptyFlow(),
            onScreenEvent = {},
            onMapEvent = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
fun MapScreenMessagePreview() {
    WhereIsEveryoneTheme {
        MapScreenContent(
            screenViewState = MapScreenViewModel.ViewState(
                showPermissionNotification = false,
                permissions = emptyMap(),
                screenState = ScreenState.Message,
                showFindMeDialog = false,
                isForcedForegroundEnabled = false,
                forcedForegroundEndTime = null
            ),
            mapState = previewMapState,
            mapActions = emptyFlow(),
            onScreenEvent = {},
            onMapEvent = {},
        )
    }
}
