package com.kumpello.whereiseveryone.feature.map.permissions

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.kumpello.whereiseveryone.core.ui.components.AppDialog
import com.kumpello.whereiseveryone.core.ui.components.Button
import com.kumpello.whereiseveryone.core.ui.theme.AppSize
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme
import com.kumpello.whereiseveryone.feature.map.R
import com.kumpello.whereiseveryone.location.R as LocationR

@Composable
fun LocationPermissionDialog(
    modifier: Modifier = Modifier,
    showBackgroundHint: Boolean,
    showNotificationHint: Boolean,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    AppDialog(onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Surface(
                    modifier = Modifier.size(AppSize.touchTarget),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(LocationR.drawable.ic_share_location),
                            contentDescription = null,
                            modifier = Modifier.size(AppSize.icon),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.permissions_title),
                    style = typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.permissions_message),
                    style = typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
            }
            if (showBackgroundHint || showNotificationHint) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surfaceContainerLow,
                    contentColor = colors.onSurfaceVariant,
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        if (showBackgroundHint) {
                            Text(
                                text = stringResource(R.string.permission_background_location_hint),
                                style = typography.bodyMedium,
                            )
                        }
                        if (showNotificationHint) {
                            Text(
                                text = stringResource(R.string.permission_notifications_hint),
                                style = typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Button.Secondary(
                    modifier = Modifier.weight(1f),
                    text = stringResource(R.string.not_now),
                    onClick = onDismiss,
                )
                Button.Primary(
                    modifier = Modifier.weight(1f),
                    text = stringResource(R.string.permission_continue),
                    onClick = onContinue,
                )
            }
        }
    }
}

@Composable
fun BackgroundLocationDisclosure(
    backgroundPermissionOption: String?,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.background_location_disclosure_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(stringResource(R.string.background_location_disclosure_message))
                if (backgroundPermissionOption != null) {
                    Text(stringResource(R.string.background_location_disclosure_settings, backgroundPermissionOption))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onContinue) {
                Text(stringResource(R.string.permission_continue))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.not_now))
            }
        },
    )
}

@Preview(name = "Light", showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Dark", showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotificationPreview() {
    WhereIsEveryoneTheme {
        LocationPermissionDialog(
            showBackgroundHint = true,
            showNotificationHint = true,
            onContinue = {},
            onDismiss = {},
        )
    }
}

@Preview(name = "Background location", showBackground = true, widthDp = 360)
@Composable
private fun BackgroundLocationDisclosurePreview() {
    WhereIsEveryoneTheme {
        BackgroundLocationDisclosure(
            backgroundPermissionOption = "Allow all the time",
            onContinue = {},
            onDismiss = {},
        )
    }
}
