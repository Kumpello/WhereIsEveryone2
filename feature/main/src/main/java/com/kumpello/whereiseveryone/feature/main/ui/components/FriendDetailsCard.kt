package com.kumpello.whereiseveryone.feature.main.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.kumpello.whereiseveryone.core.ui.components.AppDialog
import com.kumpello.whereiseveryone.core.ui.components.Button
import com.kumpello.whereiseveryone.core.ui.theme.AppSize
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme
import com.kumpello.whereiseveryone.data.model.FriendState
import com.kumpello.whereiseveryone.feature.main.R
import com.kumpello.whereiseveryone.feature.main.ui.mapper.LocationUtils
import com.kumpello.whereiseveryone.feature.main.ui.model.AccuracyLevel
import com.kumpello.whereiseveryone.feature.main.ui.model.AltDifference
import com.kumpello.whereiseveryone.feature.main.ui.model.Friend
import com.kumpello.whereiseveryone.feature.main.ui.model.LastUpdateAge
import com.kumpello.whereiseveryone.feature.main.ui.model.Location

@Composable
fun FriendDetailsCard(
    friend: Friend,
    onDismiss: () -> Unit,
    onShowOnMap: (Friend) -> Unit,
    onSharingToggle: (Friend) -> Unit,
    onNavigate: ((Friend) -> Unit)? = null,
) {
    AppDialog(onDismiss = onDismiss) {
        FriendDetailsContent(
            friend = friend,
            onDismiss = onDismiss,
            onShowOnMap = onShowOnMap,
            onNavigate = onNavigate,
            onSharingToggle = onSharingToggle,
        )
    }
}

@Composable
private fun FriendDetailsContent(
    friend: Friend,
    onDismiss: () -> Unit,
    onShowOnMap: (Friend) -> Unit,
    onNavigate: ((Friend) -> Unit)?,
    onSharingToggle: (Friend) -> Unit,
) {
    val location = friend.location
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = friend.username,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(AppSize.touchTarget)) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                }
            }
            if (friend.status.isNotBlank()) {
                Text(friend.status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FriendLocationDetails(friend)
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            if (location != null) {
                Button.Primary(text = stringResource(R.string.show_friend_on_map)) { onShowOnMap(friend) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                TextButton(
                    onClick = { onSharingToggle(friend) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(if (friend.isPaused) R.string.resume_sharing else R.string.stop_sharing))
                }
                if (location != null && onNavigate != null) {
                    TextButton(onClick = { onNavigate(friend) }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.friend_details_navigate))
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendLocationDetails(friend: Friend) {
    val locale = LocalConfiguration.current.locales[0]
    val location = friend.location
    val lastUpdate = if (location == null) {
        stringResource(R.string.friend_location_unavailable)
    } else {
        stringResource(R.string.friend_location_update_value, location.lastUpdateTime, stringResource(location.lastUpdateAge.displayNameRes))
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
        maxItemsInEachRow = 2,
    ) {
        val cell = Modifier.weight(1f)
        friend.formattedDistance?.let {
            DetailItem(cell, stringResource(R.string.distance_label), it)
        }
        DetailItem(cell, stringResource(R.string.last_update_label), lastUpdate)
        location?.let { loc ->
            DetailItem(cell, stringResource(R.string.latitude_label), loc.lat.toString())
            DetailItem(cell, stringResource(R.string.longitude_label), loc.lon.toString())
            loc.bearing?.let {
                DetailItem(cell, stringResource(R.string.bearing_label), "$it°")
            }
            LocationUtils.formatSpeed(loc.speed, locale)?.let {
                DetailItem(cell, stringResource(R.string.speed_label), it)
            }
            loc.rawAlt?.let {
                DetailItem(
                    cell,
                    stringResource(R.string.altitude_label),
                    "${stringResource(loc.alt.displayNameRes)} (${it.toInt()} m)",
                )
            }
            loc.rawAccuracy?.let {
                DetailItem(
                    cell,
                    stringResource(R.string.accuracy_label),
                    "${stringResource(loc.accuracy.displayNameRes)} (${String.format(locale, "%.2f", it)} m)",
                )
            }
            if (loc.isCarMode) {
                DetailItem(cell, stringResource(R.string.car_mode), stringResource(R.string.friend_car_mode_on))
            }
        }
        friend.friendSince?.let {
            DetailItem(cell, stringResource(R.string.friend_since_label), it)
        }
    }
}

@Composable
private fun DetailItem(modifier: Modifier, label: String, value: String) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Preview(name = "Light", showBackground = true, widthDp = 312)
@Preview(name = "Dark", showBackground = true, widthDp = 312, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large text", showBackground = true, widthDp = 272, fontScale = 1.6f)
@Composable
fun FriendDetailsPreview() {
    WhereIsEveryoneTheme {
        FriendDetailsContent(
            friend = Friend(
                username = "JanuszAndrzejNowak",
                status = "Doing something cool",
                state = FriendState.ACCEPTED,
                formattedDistance = "1.3km",
                location = Location(
                    lat = 52.22971348526,
                    lon = 21.01223859272,
                    bearing = 45.0f,
                    alt = AltDifference.SOMEWHAT_SAME,
                    rawAlt = 100.0,
                    accuracy = AccuracyLevel.HIGH,
                    rawAccuracy = 5.0f,
                    speed = 10.0f,
                    lastUpdateTime = "12:34:56 03.06.2026",
                    lastUpdateAge = LastUpdateAge.FRESH,
                    isCarMode = true,
                ),
                friendSince = "01.01.2024"
            ),
            onDismiss = {},
            onShowOnMap = {},
            onNavigate = {},
            onSharingToggle = {}
        )
    }
}
