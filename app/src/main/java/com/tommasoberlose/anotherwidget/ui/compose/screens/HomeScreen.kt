package com.tommasoberlose.anotherwidget.ui.compose.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.ui.compose.components.RealWidgetPreview
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingNavRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingSwitchRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupCard
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupDivider
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBanner
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBannerSeverity
import com.tommasoberlose.anotherwidget.ui.compose.components.WidgetPreviewCard
import com.tommasoberlose.anotherwidget.ui.compose.navigation.PermissionStatus
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTokens
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WidgetConfigSessionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    settings: SettingsSnapshot,
    sessionState: WidgetConfigSessionViewModel.SessionState,
    permissionStatus: PermissionStatus,
    onToggleClock: (Boolean) -> Unit,
    onToggleCalendar: (Boolean) -> Unit,
    onToggleWeather: (Boolean) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenLocationPicker: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenClock: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenWeather: () -> Unit,
    onOpenGlance: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenTapActions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onConfirmAddWidget: () -> Unit,
    onDismissXiaomiWarning: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    FilledTonalIconButton(
                        onClick = onOpenAppSettings,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.compose_nav_settings)
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (sessionState.isConfigureMode) {
                Surface(
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = AnotherWidgetTokens.HorizontalPadding, vertical = 12.dp)
                    ) {
                        if (sessionState.outcome is WidgetConfigSessionViewModel.ConfigOutcome.RenderFailed) {
                            StatusBanner(
                                title = stringResource(R.string.compose_render_failed_title),
                                message = stringResource(R.string.compose_render_failed_message),
                                severity = StatusBannerSeverity.ERROR
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Button(
                            onClick = onConfirmAddWidget,
                            enabled = !sessionState.isConfirming,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(AnotherWidgetTokens.MinTouchTarget)
                        ) {
                            if (sessionState.isConfirming) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.compose_add_widget_cta, sessionState.sizeLabel))
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            val isExpandedTwoPane = maxWidth >= 840.dp && settings.showPreview
            if (isExpandedTwoPane) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = AnotherWidgetTokens.HorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight()
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.Top
                    ) {
                        LiveWidgetPreviewSection(settings = settings, sessionState = sessionState)
                    }
                    HomeSettingsList(
                        settings = settings,
                        showInlinePreview = false,
                        sessionState = sessionState,
                        permissionStatus = permissionStatus,
                        onToggleClock = onToggleClock,
                        onToggleCalendar = onToggleCalendar,
                        onToggleWeather = onToggleWeather,
                        onRequestCalendarPermission = onRequestCalendarPermission,
                        onRequestLocationPermission = onRequestLocationPermission,
                        onOpenLocationPicker = onOpenLocationPicker,
                        onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                        onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                        onOpenClock = onOpenClock,
                        onOpenCalendar = onOpenCalendar,
                        onOpenWeather = onOpenWeather,
                        onOpenGlance = onOpenGlance,
                        onOpenAppearance = onOpenAppearance,
                        onOpenTapActions = onOpenTapActions,
                        onOpenAppSettings = onOpenAppSettings,
                        onDismissXiaomiWarning = onDismissXiaomiWarning,
                        modifier = Modifier.weight(0.58f)
                    )
                }
            } else {
                HomeSettingsList(
                    settings = settings,
                    showInlinePreview = settings.showPreview,
                    sessionState = sessionState,
                    permissionStatus = permissionStatus,
                    onToggleClock = onToggleClock,
                    onToggleCalendar = onToggleCalendar,
                    onToggleWeather = onToggleWeather,
                    onRequestCalendarPermission = onRequestCalendarPermission,
                    onRequestLocationPermission = onRequestLocationPermission,
                    onOpenLocationPicker = onOpenLocationPicker,
                    onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                    onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                    onOpenClock = onOpenClock,
                    onOpenCalendar = onOpenCalendar,
                    onOpenWeather = onOpenWeather,
                    onOpenGlance = onOpenGlance,
                    onOpenAppearance = onOpenAppearance,
                    onOpenTapActions = onOpenTapActions,
                    onOpenAppSettings = onOpenAppSettings,
                    onDismissXiaomiWarning = onDismissXiaomiWarning,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun HomeSettingsList(
    settings: SettingsSnapshot,
    showInlinePreview: Boolean,
    sessionState: WidgetConfigSessionViewModel.SessionState,
    permissionStatus: PermissionStatus,
    onToggleClock: (Boolean) -> Unit,
    onToggleCalendar: (Boolean) -> Unit,
    onToggleWeather: (Boolean) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenLocationPicker: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenClock: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenWeather: () -> Unit,
    onOpenGlance: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenTapActions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismissXiaomiWarning: () -> Unit,
    modifier: Modifier = Modifier
) {
    val systemTimeLabel = stringResource(R.string.compose_home_system_time)
    val hiddenLabel = stringResource(R.string.compose_home_hidden)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            horizontal = AnotherWidgetTokens.HorizontalPadding,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
    ) {
        if (showInlinePreview) {
            item(key = "preview") {
                LiveWidgetPreviewSection(settings = settings, sessionState = sessionState)
            }
        }

        if (settings.showXiaomiWarning && !permissionStatus.isIgnoringBatteryOptimizations) {
            item(key = "xiaomi_tip") {
                StatusBanner(
                    title = stringResource(R.string.compose_battery_tip_title),
                    message = stringResource(R.string.compose_battery_tip_message),
                    severity = StatusBannerSeverity.INFO,
                    primaryActionLabel = stringResource(R.string.compose_action_open_settings),
                    onPrimaryAction = onOpenBatteryOptimizationSettings,
                    secondaryActionLabel = stringResource(R.string.compose_action_dismiss),
                    onSecondaryAction = onDismissXiaomiWarning
                )
            }
        }

        if (settings.showEvents && !permissionStatus.hasCalendar) {
            item(key = "home_calendar_perm") {
                StatusBanner(
                    title = stringResource(R.string.compose_calendar_perm_title),
                    message = stringResource(R.string.compose_calendar_perm_message),
                    severity = StatusBannerSeverity.WARNING,
                    primaryActionLabel = stringResource(R.string.compose_action_grant_permission),
                    onPrimaryAction = onRequestCalendarPermission
                )
            }
        }

        if (settings.showWeather && !settings.isManualLocation && !permissionStatus.hasLocation) {
            item(key = "home_location_perm") {
                StatusBanner(
                    title = stringResource(R.string.compose_weather_perm_title),
                    message = stringResource(R.string.compose_weather_perm_message),
                    severity = StatusBannerSeverity.WARNING,
                    primaryActionLabel = stringResource(R.string.compose_action_allow_location),
                    onPrimaryAction = onRequestLocationPermission,
                    secondaryActionLabel = stringResource(R.string.compose_weather_pick_city),
                    onSecondaryAction = onOpenLocationPicker
                )
            }
        }

        if ((settings.showMusic || settings.showNotifications) && !permissionStatus.hasNotificationAccess) {
            item(key = "home_notification_perm") {
                StatusBanner(
                    title = stringResource(R.string.compose_glance_notification_perm_title),
                    message = stringResource(R.string.compose_glance_notification_perm_message),
                    severity = StatusBannerSeverity.WARNING,
                    primaryActionLabel = stringResource(R.string.compose_action_open_notification_access),
                    onPrimaryAction = onOpenNotificationAccessSettings
                )
            }
        }

        item(key = "content_group") {
            SettingsGroupCard(title = stringResource(R.string.compose_group_content)) {
                SettingSwitchRow(
                    title = stringResource(R.string.compose_home_clock_title),
                    subtitle = if (settings.showClock) {
                        val tz = settings.altTimezoneLabel.ifBlank { systemTimeLabel }
                        stringResource(R.string.compose_home_clock_subtitle, settings.clockTextSize.toInt(), tz)
                    } else {
                        hiddenLabel
                    },
                    leadingIcon = Icons.Rounded.Schedule,
                    checked = settings.showClock,
                    onCheckedChange = onToggleClock,
                    onRowClick = onOpenClock
                )
                SettingsGroupDivider()
                SettingSwitchRow(
                    title = stringResource(R.string.compose_home_calendar_title),
                    subtitle = when {
                        !permissionStatus.hasCalendar -> stringResource(R.string.compose_perm_calendar_needed_short)
                        settings.showEvents && settings.showEventsAsGlanceProvider ->
                            stringResource(R.string.compose_home_calendar_second_row)
                        settings.showEvents ->
                            stringResource(R.string.compose_home_calendar_dedicated)
                        else -> hiddenLabel
                    },
                    leadingIcon = Icons.Rounded.CalendarMonth,
                    checked = settings.showEvents,
                    onCheckedChange = onToggleCalendar,
                    onRowClick = onOpenCalendar
                )
                SettingsGroupDivider()
                SettingSwitchRow(
                    title = stringResource(R.string.compose_home_weather_title),
                    subtitle = when {
                        !settings.showWeather -> hiddenLabel
                        settings.isManualLocation ->
                            stringResource(R.string.compose_home_weather_manual, settings.customLocationAdd)
                        !permissionStatus.hasLocation ->
                            stringResource(R.string.compose_perm_location_needed_short)
                        else -> stringResource(R.string.compose_home_weather_auto)
                    },
                    leadingIcon = Icons.Rounded.WbSunny,
                    checked = settings.showWeather,
                    onCheckedChange = onToggleWeather,
                    onRowClick = onOpenWeather
                )
                SettingsGroupDivider()
                SettingNavRow(
                    title = stringResource(R.string.compose_home_second_row_title),
                    subtitle = if ((settings.showMusic || settings.showNotifications) && !permissionStatus.hasNotificationAccess) {
                        stringResource(R.string.compose_perm_notification_needed_short)
                    } else {
                        stringResource(R.string.compose_home_second_row_subtitle)
                    },
                    leadingIcon = Icons.Rounded.ViewAgenda,
                    onClick = onOpenGlance
                )
            }
        }

        item(key = "appearance_group") {
            SettingsGroupCard(title = stringResource(R.string.compose_group_appearance)) {
                SettingNavRow(
                    title = stringResource(R.string.compose_home_appearance_title),
                    subtitle = stringResource(
                        R.string.compose_home_appearance_subtitle,
                        settings.textMainSize.toInt(),
                        settings.textSecondSize.toInt()
                    ),
                    leadingIcon = Icons.Rounded.Palette,
                    onClick = onOpenAppearance
                )
            }
        }

        item(key = "actions_group") {
            SettingsGroupCard(title = stringResource(R.string.compose_group_interactions_app)) {
                SettingNavRow(
                    title = stringResource(R.string.compose_home_tap_actions_title),
                    subtitle = stringResource(R.string.compose_home_tap_actions_subtitle),
                    leadingIcon = Icons.Rounded.TouchApp,
                    onClick = onOpenTapActions
                )
                SettingsGroupDivider()
                SettingNavRow(
                    title = stringResource(R.string.compose_home_app_settings_title),
                    subtitle = stringResource(R.string.compose_home_app_settings_subtitle),
                    leadingIcon = Icons.Rounded.Tune,
                    onClick = onOpenAppSettings
                )
            }
        }
    }
}

@Composable
fun LiveWidgetPreviewSection(
    settings: SettingsSnapshot,
    sessionState: WidgetConfigSessionViewModel.SessionState,
    modifier: Modifier = Modifier
) {
    WidgetPreviewCard(
        badgeText = stringResource(R.string.compose_preview_badge, sessionState.sizeLabel),
        previewContentDescription = stringResource(R.string.compose_preview_content_desc),
        modifier = modifier
    ) {
        RealWidgetPreview(
            settings = settings,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
