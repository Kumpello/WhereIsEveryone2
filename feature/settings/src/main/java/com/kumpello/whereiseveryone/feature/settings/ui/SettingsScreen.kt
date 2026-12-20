package com.kumpello.whereiseveryone.feature.settings.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.google.android.gms.oss.licenses.v2.OssLicensesMenuActivity
import com.kumpello.whereiseveryone.core.common.R as CommonR
import com.kumpello.whereiseveryone.core.ui.R as UiR
import com.kumpello.whereiseveryone.core.ui.components.Button
import com.kumpello.whereiseveryone.core.ui.components.ScreenHeader
import com.kumpello.whereiseveryone.core.ui.components.rememberMaxDisplayRefreshRate
import com.kumpello.whereiseveryone.core.ui.model.MapFpsLimit
import com.kumpello.whereiseveryone.core.ui.theme.AppSize
import com.kumpello.whereiseveryone.core.ui.theme.AppSpacing
import com.kumpello.whereiseveryone.core.ui.theme.WhereIsEveryoneTheme
import com.kumpello.whereiseveryone.feature.settings.R
import com.kumpello.whereiseveryone.location.hasActivityRecognitionPermission
import kotlin.math.ln
import kotlin.math.pow
import timber.log.Timber

@Composable
fun SettingsScreen(
    navController: NavController,
    versionName: String,
    onLoggedOut: () -> Unit,
    viewModel: SettingsViewModel,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val onLinkUnavailable = {
        Toast.makeText(context, R.string.settings_link_unavailable, Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(viewModel) {
        viewModel.action.collect { action ->
            when (action) {
                SettingsViewModel.Action.BackToMap -> navController.popBackStack()
                is SettingsViewModel.Action.Toast -> Toast.makeText(
                    context,
                    action.id,
                    Toast.LENGTH_SHORT,
                ).show()

                SettingsViewModel.Action.NavigateToAuth -> {
                    onLoggedOut()
                }
            }
        }
    }

    SettingsScreen(
        viewState = state,
        maxRefreshRate = rememberMaxDisplayRefreshRate(),
        versionName = versionName,
        trigger = viewModel::trigger,
        onBack = { navController.popBackStack() },
        onSupport = { openSettingsLink(uriHandler, "https://where-is-everyone.com/support/", onLinkUnavailable) },
        onPrivacyPolicy = { openSettingsLink(uriHandler, "https://where-is-everyone.com/privacy/", onLinkUnavailable) },
        onLicenses = { context.startActivity(Intent(context, OssLicensesMenuActivity::class.java)) },
        backgroundActivityPermission = { BackgroundActivityPermission() },
    )
}

internal fun openSettingsLink(uriHandler: UriHandler, uri: String, onUnavailable: () -> Unit) {
    try {
        uriHandler.openUri(uri)
    } catch (_: IllegalArgumentException) {
        // UriHandler's exception message contains the URI; log only the safe operation.
        Timber.tag("Settings").w("Unable to open settings link")
        onUnavailable()
    }
}

@Composable
private fun SettingsScreen(
    viewState: SettingsViewModel.ViewState,
    maxRefreshRate: Float,
    versionName: String,
    onBack: () -> Unit = {},
    onSupport: () -> Unit = {},
    onPrivacyPolicy: () -> Unit = {},
    onLicenses: () -> Unit = {},
    backgroundActivityPermission: @Composable () -> Unit = {},
    trigger: (SettingsViewModel.Event) -> Unit,
) {
    val minDistance = 10f
    val maxDistance = 2000f
    val sliderValue = ln(viewState.proximityDistance.toFloat().coerceIn(minDistance, maxDistance) / minDistance) / ln(maxDistance / minDistance)
    val proximityLabel = stringResource(R.string.proximity_distance_label)
    val distanceLabel = stringResource(R.string.distance_m_format, viewState.proximityDistance)

    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ScreenHeader(
                title = stringResource(R.string.settings_title),
                onBack = onBack,
                modifier = Modifier.widthIn(max = AppSize.contentMaxWidth).padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            item {
                SettingsCard {
                    SectionTitle(stringResource(CommonR.string.location_sharing))
                    SettingToggle(
                        title = stringResource(R.string.location_service_label),
                        description = stringResource(R.string.location_service_description),
                        checked = viewState.isLocationServiceRunning,
                        onToggle = { trigger(SettingsViewModel.Event.SwitchLocationServiceState) }
                    )
                    if (viewState.isLocationServiceRunning) {
                        SettingToggle(
                            title = stringResource(CommonR.string.location_sharing),
                            description = stringResource(R.string.sharing_description),
                            checked = viewState.isSharingEnabled,
                            onToggle = { trigger(SettingsViewModel.Event.ToggleSharing) }
                        )
                    }
                    backgroundActivityPermission()
                }
            }
            item {
                SettingsCard {
                    SettingToggle(
                        title = stringResource(UiR.string.car_mode),
                        description = stringResource(R.string.car_mode_description),
                        checked = viewState.isCarMode,
                        onToggle = { trigger(SettingsViewModel.Event.ToggleCarMode) },
                    )
                }
            }
            item {
                MapFpsLimitSetting(
                    selectedLimit = viewState.mapFpsLimit.forDisplay(maxRefreshRate),
                    maxRefreshRate = maxRefreshRate,
                    onSelect = { trigger(SettingsViewModel.Event.ChangeMapFpsLimit(it)) },
                )
            }
            item {
                SettingsCard {
                    SectionTitle(proximityLabel)
                    Text(
                        text = distanceLabel,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.proximity_distance_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = sliderValue,
                        onValueChange = { value ->
                            val distance = minDistance * (maxDistance / minDistance).pow(value)
                            trigger(SettingsViewModel.Event.ChangeProximityDistance(distance.toInt().coerceIn(10, 2000)))
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.semantics {
                            contentDescription = proximityLabel
                            stateDescription = distanceLabel
                        }
                    )
                }
            }
            item {
                SettingsCard {
                    SectionTitle(stringResource(R.string.account_section_title))
                    Button.Secondary(text = stringResource(viewState.deleteLocationDataId), destructive = true) {
                        trigger(SettingsViewModel.Event.ClearData)
                    }
                    Button.Secondary(text = stringResource(viewState.logoutTextId)) {
                        trigger(SettingsViewModel.Event.Logout)
                    }
                }
            }
            item {
                SettingsCard {
                    AboutSection(
                        versionName = versionName,
                        onSupport = onSupport,
                        onPrivacyPolicy = onPrivacyPolicy,
                        onLicenses = onLicenses,
                    )
                }
            }
        }
    }
}

@Composable
private fun BackgroundActivityPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    val activity = LocalActivity.current ?: return
    val permission = Manifest.permission.ACTIVITY_RECOGNITION
    var isGranted by remember(activity) { mutableStateOf(activity.hasActivityRecognitionPermission()) }
    var needsAppSettings by rememberSaveable { mutableStateOf(value = false) }
    var showRationale by rememberSaveable { mutableStateOf(value = false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        isGranted = granted
        needsAppSettings = !granted && !activity.shouldShowRequestPermissionRationale(permission)
    }
    LifecycleResumeEffect(activity) {
        isGranted = activity.hasActivityRecognitionPermission()
        if (isGranted) needsAppSettings = false
        onPauseOrDispose {}
    }

    BackgroundActivityPermissionContent(isGranted = isGranted, needsAppSettings = needsAppSettings) {
        when {
            activity.shouldShowRequestPermissionRationale(permission) -> showRationale = true
            needsAppSettings -> {
                val uri = Uri.fromParts("package", activity.packageName, null)
                try {
                    activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(activity, R.string.settings_activity_permission_settings_unavailable, Toast.LENGTH_SHORT).show()
                }
            }
            else -> launcher.launch(permission)
        }
    }

    if (showRationale) {
        AlertDialog(
            onDismissRequest = { showRationale = false },
            title = { Text(stringResource(R.string.settings_adaptive_background_refresh)) },
            text = { Text(stringResource(R.string.settings_activity_permission_description)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRationale = false
                        launcher.launch(permission)
                    },
                ) {
                    Text(stringResource(R.string.allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRationale = false }) {
                    Text(stringResource(UiR.string.dismiss))
                }
            },
        )
    }
}

@Composable
private fun BackgroundActivityPermissionContent(
    isGranted: Boolean,
    needsAppSettings: Boolean,
    onAction: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
        Text(
            text = stringResource(R.string.settings_adaptive_background_refresh),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.settings_activity_permission_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isGranted) {
            Text(
                text = stringResource(R.string.settings_activity_permission_granted),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            TextButton(onClick = onAction) {
                Text(stringResource(
                    if (needsAppSettings) R.string.settings_activity_permission_open_settings
                    else R.string.settings_activity_permission_allow
                ))
            }
        }
    }
}

@Composable
private fun MapFpsLimitSetting(
    selectedLimit: MapFpsLimit,
    maxRefreshRate: Float,
    onSelect: (MapFpsLimit) -> Unit,
) {
    SettingsCard {
        SectionTitle(stringResource(R.string.map_fps_limit))
        Text(
            text = stringResource(R.string.map_fps_limit_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.selectableGroup()) {
            MapFpsLimit.entries.forEach { limit ->
                val enabled = limit.isSupported(maxRefreshRate)
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSize.touchTarget)
                        .selectable(
                            selected = selectedLimit == limit,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(limit) },
                        )
                        .padding(vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    RadioButton(selected = selectedLimit == limit, onClick = null, enabled = enabled)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.map_fps_format, limit.fps),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                        )
                        if (!enabled) {
                            Text(
                                text = stringResource(R.string.map_fps_requires_refresh_rate, limit.fps),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.widthIn(max = AppSize.contentMaxWidth).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            content = content
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

@Composable
private fun SettingToggle(title: String, description: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = AppSize.touchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })
            .padding(vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun AboutSection(
    versionName: String,
    onSupport: () -> Unit,
    onPrivacyPolicy: () -> Unit,
    onLicenses: () -> Unit,
) {
    SectionTitle(stringResource(R.string.about_title))
    Text(
        text = stringResource(R.string.about_description),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    TextButton(onClick = onSupport) {
        Text(stringResource(R.string.settings_support))
    }
    TextButton(onClick = onPrivacyPolicy) {
        Text(stringResource(R.string.settings_privacy_policy))
    }
    TextButton(onClick = onLicenses) {
        Text(stringResource(R.string.settings_licenses))
    }
    Text(
        text = stringResource(R.string.version_format, versionName),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Preview(name = "About, light", showBackground = true, widthDp = 360)
@Preview(name = "About, dark", showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "About, large text", showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun AboutSectionPreview() {
    WhereIsEveryoneTheme {
        SettingsCard {
            AboutSection(versionName = "Preview", onSupport = {}, onPrivacyPolicy = {}, onLicenses = {})
        }
    }
}

@Preview(name = "Light", showBackground = true, widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Dark", showBackground = true, widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large text", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 2f)
@Preview(name = "Landscape", showBackground = true, widthDp = 740, heightDp = 360)
@Composable
fun SettingsPreview() {
    WhereIsEveryoneTheme {
        SettingsScreen(
            maxRefreshRate = 60f,
            versionName = "Preview",
            backgroundActivityPermission = {
                BackgroundActivityPermissionContent(isGranted = false, needsAppSettings = false, onAction = {})
            },
            viewState = SettingsViewModel.ViewState(
                isLocationServiceRunning = true,
                isSharingEnabled = true,
                locationSwitchTextId = R.string.settings_stop_location_service,
                sharingSwitchTextId = R.string.settings_stop_sharing_location,
                deleteLocationDataId = R.string.settings_delete_location_data,
                logoutTextId = R.string.settings_logout,
                proximityDistance = 50
            )
        ) {}
    }
}

@Preview(name = "60 Hz display", showBackground = true, widthDp = 360)
@Preview(name = "60 Hz display, dark", showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "60 Hz display, large text", showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun MapFpsLimit60HzPreview() {
    WhereIsEveryoneTheme {
        MapFpsLimitSetting(selectedLimit = MapFpsLimit.FPS_60, maxRefreshRate = 60f, onSelect = {})
    }
}

@Preview(name = "90 Hz display", showBackground = true, widthDp = 360)
@Composable
private fun MapFpsLimit90HzPreview() {
    WhereIsEveryoneTheme {
        MapFpsLimitSetting(selectedLimit = MapFpsLimit.FPS_90, maxRefreshRate = 90f, onSelect = {})
    }
}

@Preview(name = "120 Hz display", showBackground = true, widthDp = 360)
@Composable
private fun MapFpsLimit120HzPreview() {
    WhereIsEveryoneTheme {
        MapFpsLimitSetting(selectedLimit = MapFpsLimit.FPS_120, maxRefreshRate = 120f, onSelect = {})
    }
}
