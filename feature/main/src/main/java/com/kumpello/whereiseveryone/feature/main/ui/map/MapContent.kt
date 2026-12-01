package com.kumpello.whereiseveryone.feature.main.ui.map

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.ui.tooling.preview.Preview
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme
import com.kumpello.whereiseveryone.feature.main.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import com.kumpello.whereiseveryone.core.ui.theme.AppSize
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.feature.main.ui.components.FriendDetailsCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun MapContent(
    modifier: Modifier = Modifier,
    state: MapViewModel.ViewState,
    actions: Flow<MapViewModel.Action>,
    onEvent: (MapViewModel.Event) -> Unit,
    topControls: @Composable BoxScope.(pointCount: Int, onOpenPoints: () -> Unit) -> Unit = { _, _ -> },
) {
    if (LocalInspectionMode.current) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.map_placeholder))
            topControls(0) {}
        }
        return
    }

    val windowSize = LocalWindowInfo.current.containerSize
    val landscape = windowSize.width > windowSize.height
    val navigationMaxWidth = if (landscape) {
        with(LocalDensity.current) { windowSize.width.toDp() / 2 }
    } else {
        AppSize.formMaxWidth
    }

    Box(modifier = modifier.fillMaxSize()) {
        Map(
            modifier = Modifier.fillMaxSize(),
            state = state.mapSettings,
            actions = actions,
            friendsPositions = state.friends,
            event = onEvent,
            trackCameraBearing = state.navigatingFriend != null || state.navigatingPoint != null,
            isCarMode = state.isCarMode,
            pointsOfInterest = state.points,
            showPointsOfInterest = state.pointsOfInterest.showLayer,
            friendLocationToShow = state.friendLocationToShow,
            selectedFriendUsername = state.selectedFriend?.username,
        )

        topControls(state.pointsOfInterest.ownPoints.size) {
            onEvent(MapViewModel.Event.ShowPointManager)
        }
        if (state.pointsOfInterest.showManager) PointManagerDialog(state.pointsOfInterest, onEvent)
        if (state.pointsOfInterest.draft != null) PointEditorDialog(state.pointsOfInterest, onEvent)
        state.selectedPoint?.let { point ->
            if (state.pointsOfInterest.deleteConfirmationId == point.id) {
                DeletePointDialog(point, state.pointsOfInterest, onEvent)
            } else {
                PointDetailsDialog(point, onEvent)
            }
        }

        if (state.isCarMode) {
            DrivingSpeedCard(
                speedKmh = state.speedKmh,
                modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding()
                    .padding(end = AppSpacing.md, bottom = AppSpacing.xxl + AppSpacing.xl)
                    .width(AppSize.touchTarget * 3 + AppSpacing.md),
            )
        }

        if (state.showCarSuggestion) {
            CarSuggestionDialog(
                onConfirm = { onEvent(MapViewModel.Event.AcceptCarSuggestion) },
                onDismiss = { onEvent(MapViewModel.Event.DismissCarSuggestion) },
            )
        }

        state.selectedFriend?.let { friend ->
            FriendDetailsCard(
                friend = friend,
                onDismiss = { onEvent(MapViewModel.Event.DismissFriendDetails) },
                onShowOnMap = { onEvent(MapViewModel.Event.ShowFriendOnMap(it)) },
                onNavigate = { onEvent(MapViewModel.Event.NavigateToFriend(it)) },
                onSharingToggle = { onEvent(MapViewModel.Event.ToggleSharing(it.username)) }
            )
        }

        val navigationBearing = state.bearingToFriend ?: state.bearingToPoint
        val navigationName = state.navigatingFriend?.username ?: state.navigatingPoint?.name
        if (navigationName != null && navigationBearing != null) {
            NavigationCompass(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .safeDrawingPadding()
                    .widthIn(max = navigationMaxWidth)
                    .padding(
                        top = if (landscape) AppSpacing.md else AppSpacing.xxl * 2,
                        start = AppSpacing.md,
                        end = AppSpacing.md
                    ),
                bearing = navigationBearing,
                friendName = navigationName,
                distance = state.navigatingFriend?.formattedDistance ?: state.distanceToPoint,
                carTrackingInfo = state.carTrackingInfo,
                onCancel = { onEvent(MapViewModel.Event.CancelNavigation) }
            )
        }
    }
}

internal val previewMapState = MapViewModel.ViewState(
    selectedFriend = null,
    navigatingFriend = null,
    bearingToFriend = null,
    mapSettings = MapSettings(),
    user = null,
    friends = emptyList(),
)

@Preview(name = "Light", showBackground = true, widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Dark", showBackground = true, widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MapContentPreview() {
    WhereIsEveryoneTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            MapContent(
                modifier = Modifier.fillMaxSize(),
                state = previewMapState,
                actions = emptyFlow(),
                onEvent = {},
            )
        }
    }
}
