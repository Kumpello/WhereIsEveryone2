package com.kumpello.whereiseveryone.feature.map.ui

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kumpello.whereiseveryone.core.ui.R as UiR
import com.kumpello.whereiseveryone.core.ui.components.AppDialog
import com.kumpello.whereiseveryone.core.ui.components.Button
import com.kumpello.whereiseveryone.core.ui.theme.AppElevation
import com.kumpello.whereiseveryone.core.ui.theme.AppSize
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme
import com.kumpello.whereiseveryone.core.util.formatDistance
import com.kumpello.whereiseveryone.data.repository.RoadInterceptionEstimate
import com.kumpello.whereiseveryone.data.repository.RoadPoint
import com.kumpello.whereiseveryone.feature.map.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
internal fun CarSuggestionDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AppDialog(onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            Text(stringResource(R.string.car_suggestion_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.car_suggestion_description), style = MaterialTheme.typography.bodyLarge)
            Button.Primary(text = stringResource(R.string.enable_car_mode), onClick = onConfirm)
            Button.Secondary(text = stringResource(R.string.not_now), onClick = onDismiss)
        }
    }
}

@Composable
internal fun DrivingSpeedBadge(modifier: Modifier = Modifier, speedKmh: Double?) {
    val locale = LocalConfiguration.current.locales[0]
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = AppElevation.floating,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.DirectionsCar,
                contentDescription = stringResource(UiR.string.car_mode),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(AppSize.icon),
            )
            Text(
                modifier = Modifier.alignByBaseline(),
                text = speedKmh?.let { String.format(locale, "%.0f", it) } ?: "—",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                modifier = Modifier.alignByBaseline(),
                text = stringResource(R.string.kilometers_per_hour),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun CarTrackingDetails(info: CarTrackingInfo) {
    if (info.isLocationStale) {
        Text(stringResource(R.string.car_tracking_stale), style = MaterialTheme.typography.bodySmall)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
        val speed = info.friendSpeedKmh?.let { stringResource(R.string.friend_speed_format, it.roundToInt()) }
            ?: stringResource(R.string.friend_speed_unavailable)
        Text(speed, style = MaterialTheme.typography.bodySmall)
        info.speedDifferenceKmh?.let { difference ->
            val amount = abs(difference).roundToInt()
            val comparison = when {
                amount == 0 -> stringResource(R.string.speed_same)
                difference > 0 -> stringResource(R.string.speed_faster_format, amount)
                else -> stringResource(R.string.speed_slower_format, amount)
            }
            Text(comparison, style = MaterialTheme.typography.bodySmall)
        }
        if (info.isPredictive) {
            InterceptionDetails(info.interceptionEstimate)
        } else {
            val duration = info.travelSeconds?.let { formatTravelTime(it) }
            val distance = info.routeDistanceMeters?.let { formatDistance(it, LocalConfiguration.current.locales[0]) }
            Text(
                text = if (duration == null) stringResource(R.string.road_estimate_unavailable)
                else stringResource(R.string.drive_to_latest_location_format, listOfNotNull(duration, distance).joinToString(" • ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InterceptionDetails(estimate: RoadInterceptionEstimate?) {
    val locale = LocalConfiguration.current.locales[0]
    val text = when (estimate) {
        is RoadInterceptionEstimate.Intercept -> if (estimate.seconds == 0.0) stringResource(R.string.interception_together)
            else stringResource(R.string.interception_time_format, "${formatTravelTime(estimate.seconds)} • ${formatDistance(estimate.distanceMeters, locale)}")
        is RoadInterceptionEstimate.ArriveLater -> stringResource(
            R.string.arrival_later_time_format,
            "${formatTravelTime(estimate.arrivalSeconds)} • ${formatDistance(estimate.distanceMeters, locale)}",
        )
        RoadInterceptionEstimate.NotReachableAtCurrentSpeed -> stringResource(R.string.interception_not_moving)
        else -> stringResource(R.string.interception_unavailable)
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (estimate is RoadInterceptionEstimate.ArriveLater) {
        Text(
            stringResource(R.string.arrival_late_by_format, formatTravelTime(estimate.secondsAfterDriver)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (estimate is RoadInterceptionEstimate.Intercept || estimate is RoadInterceptionEstimate.ArriveLater) {
        Text(stringResource(R.string.interception_assumption), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun formatTravelTime(seconds: Double): String {
    if (seconds < 60) return stringResource(R.string.eta_seconds_format, ceil(seconds).toInt().coerceAtLeast(1))
    val minutes = ceil(seconds / 60.0).toInt()
    return if (minutes < 60) stringResource(R.string.eta_minutes_format, minutes)
    else stringResource(R.string.eta_hours_minutes_format, minutes / 60, minutes % 60)
}

@Composable
private fun TrackingPreviewSurface(info: CarTrackingInfo) {
    WhereIsEveryoneTheme {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(AppSpacing.sm)) {
                CarTrackingDetails(info)
            }
        }
    }
}

@Preview(name = "City", showBackground = true)
@Preview(name = "City • dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DrivingSpeedBadgePreview() {
    WhereIsEveryoneTheme { DrivingSpeedBadge(speedKmh = 48.6) }
}

@Preview(name = "Highway • large text", showBackground = true, fontScale = 1.3f)
@Composable
private fun HighwaySpeedPreview() {
    WhereIsEveryoneTheme { DrivingSpeedBadge(speedKmh = 120.0) }
}

@Preview(name = "Stopped", showBackground = true)
@Composable
private fun StoppedSpeedPreview() {
    WhereIsEveryoneTheme { DrivingSpeedBadge(speedKmh = 0.0) }
}

@Preview(name = "Speed unavailable", showBackground = true)
@Composable
private fun UnavailableSpeedPreview() {
    WhereIsEveryoneTheme { DrivingSpeedBadge(speedKmh = null) }
}

@Preview(name = "Light", showBackground = true, widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Dark", showBackground = true, widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CarSuggestionDialogPreview() {
    WhereIsEveryoneTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            CarSuggestionDialog(onConfirm = {}, onDismiss = {})
        }
    }
}

@Preview(name = "Latest location", widthDp = 248)
@Preview(name = "Latest location • dark", widthDp = 248, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CarTrackingDetailsPreview() {
    TrackingPreviewSurface(
        CarTrackingInfo(
            friendSpeedKmh = 72.0,
            speedDifferenceKmh = -8.0,
            travelSeconds = 360.0,
            routeDistanceMeters = 7200.0,
            isLocationStale = false,
        )
    )
}

@Preview(name = "Predicted meeting", widthDp = 248)
@Composable
private fun CarTrackingMeetingPreview() {
    TrackingPreviewSurface(
        CarTrackingInfo(
            friendSpeedKmh = 60.0,
            speedDifferenceKmh = 12.0,
            travelSeconds = null,
            routeDistanceMeters = null,
            isLocationStale = false,
            isPredictive = true,
            interceptionEstimate = RoadInterceptionEstimate.Intercept(
                seconds = 240.0,
                distanceMeters = 4800.0,
                point = RoadPoint(0.0, 0.0),
            ),
        )
    )
}

@Preview(name = "Arriving later • dark", widthDp = 248, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CarTrackingLateArrivalPreview() {
    TrackingPreviewSurface(
        CarTrackingInfo(
            friendSpeedKmh = 72.0,
            speedDifferenceKmh = -12.0,
            travelSeconds = null,
            routeDistanceMeters = null,
            isLocationStale = false,
            isPredictive = true,
            interceptionEstimate = RoadInterceptionEstimate.ArriveLater(
                arrivalSeconds = 420.0,
                secondsAfterDriver = 90.0,
                distanceMeters = 7000.0,
                point = RoadPoint(0.0, 0.0),
            ),
        )
    )
}

@Preview(name = "Matching speeds", widthDp = 248)
@Composable
private fun CarTrackingSameSpeedPreview() {
    TrackingPreviewSurface(
        CarTrackingInfo(
            friendSpeedKmh = 50.0,
            speedDifferenceKmh = -0.2,
            travelSeconds = 180.0,
            routeDistanceMeters = 2500.0,
            isLocationStale = false,
        )
    )
}

@Preview(name = "Route unavailable", widthDp = 248)
@Composable
private fun CarTrackingUnavailablePreview() {
    TrackingPreviewSurface(
        CarTrackingInfo(
            friendSpeedKmh = null,
            speedDifferenceKmh = null,
            travelSeconds = null,
            routeDistanceMeters = null,
            isLocationStale = false,
        )
    )
}

@Preview(name = "Stale location", widthDp = 248)
@Composable
private fun CarTrackingStalePreview() {
    TrackingPreviewSurface(
        CarTrackingInfo(
            friendSpeedKmh = null,
            speedDifferenceKmh = null,
            travelSeconds = null,
            routeDistanceMeters = null,
            isLocationStale = true,
        )
    )
}
