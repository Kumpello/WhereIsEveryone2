package com.kumpello.whereiseveryone.feature.main.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
    var expanded by rememberSaveable(friend.username) { mutableStateOf(false) }
    val location = friend.location
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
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
        val summary = listOfNotNull(
            friend.formattedDistance,
            if (location?.isCarMode == true) stringResource(R.string.car_mode) else null,
        ).joinToString(" · ")
        if (summary.isNotEmpty()) {
            Text(summary, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            text = if (location == null) {
                stringResource(R.string.friend_location_unavailable)
            } else {
                stringResource(R.string.friend_location_updated, location.lastUpdateTime, location.lastUpdateAge.displayName)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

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

        if (location != null || friend.friendSince != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (expanded) R.string.friend_details_hide else R.string.friend_details_more))
            }
            if (expanded) FriendLocationDetails(friend)
        }
    }
}

@Composable
private fun FriendLocationDetails(friend: Friend) {
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        friend.location?.let { loc ->
            DetailItem(label = stringResource(R.string.latitude_label), value = loc.lat.toString())
            DetailItem(label = stringResource(R.string.longitude_label), value = loc.lon.toString())
            loc.bearing?.let {
                DetailItem(label = stringResource(R.string.bearing_label), value = "$it°")
            }
            loc.rawAlt?.let {
                DetailItem(
                    label = stringResource(R.string.altitude_label),
                    value = "${loc.alt.displayName} (${it.toInt()}m)"
                )
            }
            loc.rawAccuracy?.let {
                DetailItem(
                    label = stringResource(R.string.accuracy_label),
                    value = "${loc.accuracy.displayName} (${String.format(locale, "%.2f", it)}m)"
                )
            }
            LocationUtils.formatSpeed(loc.speed)?.let {
                DetailItem(label = stringResource(R.string.speed_label), value = it)
            }
        }
        friend.friendSince?.let {
            DetailItem(label = stringResource(R.string.friend_since_label), value = it)
        }
    }
}

@Composable
private fun DetailItem(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        Text(
            label,
            modifier = Modifier.weight(0.45f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, modifier = Modifier.weight(0.55f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}

@Preview(name = "Light", showBackground = true, widthDp = 360)
@Preview(name = "Dark", showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
                    lat = 52.2297,
                    lon = 21.0122,
                    bearing = 45.0f,
                    alt = AltDifference.SOMEWHAT_SAME,
                    rawAlt = 100.0,
                    accuracy = AccuracyLevel.HIGH,
                    rawAccuracy = 5.0f,
                    speed = 10.0f,
                    lastUpdateTime = "12:34:56 03.06.2026",
                    lastUpdateAge = LastUpdateAge.FRESH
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
