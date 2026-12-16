package com.tommasoberlose.anotherwidget.ui.compose.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.ShortText
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.location.LocationDisplayPrecision
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyLevel
import com.tommasoberlose.anotherwidget.core.location.PrivacySettingsSnapshot
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.ui.compose.components.SegmentedChoiceRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingNavRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingSwitchRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupCard
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupDivider
import com.tommasoberlose.anotherwidget.ui.compose.components.SizeStepperRow
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBanner
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBannerSeverity
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTokens
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WeatherConfigViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockScreen(
    settings: SettingsSnapshot,
    onBack: () -> Unit,
    onToggleClock: (Boolean) -> Unit,
    onToggleAmPm: (Boolean) -> Unit,
    onClockSizeChange: (Float) -> Unit,
    onOpenTimeZonePicker: () -> Unit,
    onOpenClockAppPicker: () -> Unit
) {
    val clockSizeTitle = stringResource(R.string.compose_clock_size)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_home_clock_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.compose_nav_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            item {
                SettingsGroupCard(title = stringResource(R.string.compose_clock_group_display)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_clock_show),
                        leadingIcon = Icons.Rounded.Schedule,
                        checked = settings.showClock,
                        onCheckedChange = onToggleClock
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_clock_show_ampm),
                        subtitle = stringResource(R.string.compose_clock_show_ampm_subtitle),
                        leadingIcon = Icons.Rounded.HourglassTop,
                        checked = settings.showAMPMIndicator,
                        onCheckedChange = onToggleAmPm
                    )
                    SettingsGroupDivider()
                    SizeStepperRow(
                        title = clockSizeTitle,
                        value = settings.clockTextSize,
                        minValue = 12f,
                        maxValue = 300f,
                        onValueChange = onClockSizeChange,
                        unitSuffix = stringResource(R.string.compose_unit_sp),
                        decreaseContentDescription = stringResource(R.string.compose_action_decrease, clockSizeTitle),
                        increaseContentDescription = stringResource(R.string.compose_action_increase, clockSizeTitle)
                    )
                }
            }
            item {
                SettingsGroupCard(title = stringResource(R.string.compose_clock_group_tz_tap)) {
                    SettingNavRow(
                        title = stringResource(R.string.compose_clock_second_tz),
                        subtitle = settings.altTimezoneLabel.ifBlank { stringResource(R.string.compose_clock_second_tz_off) },
                        leadingIcon = Icons.Rounded.Public,
                        onClick = onOpenTimeZonePicker
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_clock_tap_action),
                        subtitle = stringResource(R.string.compose_clock_tap_action_subtitle),
                        leadingIcon = Icons.Rounded.TouchApp,
                        onClick = onOpenClockAppPicker
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    settings: SettingsSnapshot,
    hasCalendarPermission: Boolean,
    onBack: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onToggleEvents: (Boolean) -> Unit,
    onToggleAllDay: (Boolean) -> Unit,
    onToggleDeclined: (Boolean) -> Unit,
    onToggleInvited: (Boolean) -> Unit,
    onToggleAccepted: (Boolean) -> Unit,
    onToggleOnlyBusy: (Boolean) -> Unit,
    onToggleDiffTime: (Boolean) -> Unit,
    onToggleMultiLine: (Boolean) -> Unit,
    onTogglePagingArrows: (Boolean) -> Unit,
    onToggleOpenEventDetails: (Boolean) -> Unit,
    onSelectShowUntil: (Int) -> Unit,
    onOpenGlance: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_home_calendar_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.compose_nav_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            if (!hasCalendarPermission) {
                item {
                    StatusBanner(
                        title = stringResource(R.string.compose_calendar_perm_title),
                        message = stringResource(R.string.compose_calendar_perm_message),
                        severity = StatusBannerSeverity.WARNING,
                        primaryActionLabel = stringResource(R.string.compose_action_grant_permission),
                        onPrimaryAction = onRequestCalendarPermission
                    )
                }
            }
            item {
                SettingsGroupCard(title = stringResource(R.string.compose_calendar_group_events)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_show),
                        leadingIcon = Icons.Rounded.CalendarMonth,
                        checked = settings.showEvents,
                        onCheckedChange = onToggleEvents
                    )
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_calendar_look_ahead),
                        options = listOf(
                            6 to stringResource(R.string.compose_calendar_window_30m),
                            7 to stringResource(R.string.compose_calendar_window_1h),
                            0 to stringResource(R.string.compose_calendar_window_3h),
                            1 to stringResource(R.string.compose_calendar_window_6h),
                            2 to stringResource(R.string.compose_calendar_window_12h),
                            3 to stringResource(R.string.compose_calendar_window_1d),
                            4 to stringResource(R.string.compose_calendar_window_3d),
                            5 to stringResource(R.string.compose_calendar_window_7d)
                        ),
                        selected = settings.showUntil.coerceIn(0, 7),
                        onSelect = onSelectShowUntil
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_calendar_second_row_placement),
                        subtitle = if (settings.showEventsAsGlanceProvider) {
                            stringResource(R.string.compose_calendar_second_row_in_priority)
                        } else {
                            stringResource(R.string.compose_calendar_second_row_dedicated)
                        },
                        leadingIcon = Icons.Rounded.ViewAgenda,
                        onClick = onOpenGlance
                    )
                }
            }
            item {
                SettingsGroupCard(title = stringResource(R.string.compose_calendar_group_filters)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_all_day),
                        leadingIcon = Icons.Rounded.Today,
                        checked = settings.calendarAllDay,
                        onCheckedChange = onToggleAllDay
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_declined),
                        leadingIcon = Icons.Rounded.EventBusy,
                        checked = settings.showDeclinedEvents,
                        onCheckedChange = onToggleDeclined
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_invited),
                        leadingIcon = Icons.Rounded.MailOutline,
                        checked = settings.showInvitedEvents,
                        onCheckedChange = onToggleInvited
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_accepted),
                        leadingIcon = Icons.Rounded.CheckCircle,
                        checked = settings.showAcceptedEvents,
                        onCheckedChange = onToggleAccepted
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_only_busy),
                        leadingIcon = Icons.Rounded.WorkOutline,
                        checked = settings.showOnlyBusyEvents,
                        onCheckedChange = onToggleOnlyBusy
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_diff_time),
                        leadingIcon = Icons.Rounded.HourglassTop,
                        checked = settings.showDiffTime,
                        onCheckedChange = onToggleDiffTime
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_multiline),
                        leadingIcon = Icons.AutoMirrored.Rounded.ShortText,
                        checked = settings.showNextEventOnMultipleLines,
                        onCheckedChange = onToggleMultiLine
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_paging_arrows),
                        leadingIcon = Icons.Rounded.SwapHoriz,
                        checked = settings.showNextEvent,
                        onCheckedChange = onTogglePagingArrows
                    )
                }
            }
            item {
                SettingsGroupCard(title = stringResource(R.string.compose_calendar_group_tap)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_calendar_open_details),
                        subtitle = stringResource(R.string.compose_calendar_open_details_subtitle),
                        leadingIcon = Icons.Rounded.TouchApp,
                        checked = settings.openEventDetails,
                        onCheckedChange = onToggleOpenEventDetails
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    settings: SettingsSnapshot,
    draft: WeatherConfigViewModel.DraftState,
    hasLocationPermission: Boolean,
    onBack: () -> Unit,
    onToggleWeather: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenLocationPicker: () -> Unit,
    onClearManualLocation: () -> Unit,
    onUpdateHost: (String) -> Unit,
    onUpdateApiKey: (String) -> Unit,
    onMarkClearApiKey: () -> Unit,
    onUpdateAndroidRestriction: (Boolean) -> Unit,
    onTestCredentials: () -> Unit,
    onSaveCredentials: () -> Unit,
    onClearDraftSecrets: () -> Unit,
    onSelectTempUnit: (String) -> Unit,
    onSelectRefreshPeriod: (Int) -> Unit,
    onSelectIconPack: (Int) -> Unit,
    privacySettings: PrivacySettingsSnapshot = PrivacySettingsSnapshot(),
    onSelectPrivacyLevel: (LocationPrivacyLevel) -> Unit = {},
    onSelectDisplayPrecision: (LocationDisplayPrecision) -> Unit = {}
) {
    var showSwitchToAutoDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            onClearDraftSecrets()
        }
    }

    if (showSwitchToAutoDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchToAutoDialog = false },
            title = { Text(stringResource(R.string.compose_weather_switch_auto_title)) },
            text = { Text(stringResource(R.string.compose_weather_switch_auto_message, settings.customLocationAdd)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSwitchToAutoDialog = false
                        onClearManualLocation()
                    }
                ) { Text(stringResource(R.string.compose_weather_switch_auto_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchToAutoDialog = false }) {
                    Text(stringResource(R.string.compose_action_cancel))
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_home_weather_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.compose_nav_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            if (settings.weatherProviderError.isNotBlank()) {
                item {
                    StatusBanner(
                        title = stringResource(R.string.compose_weather_provider_error_title),
                        message = settings.weatherProviderError,
                        severity = StatusBannerSeverity.ERROR
                    )
                }
            }
            if (settings.weatherProviderLocationError.isNotBlank()) {
                item {
                    StatusBanner(
                        title = stringResource(R.string.compose_weather_location_error_title),
                        message = settings.weatherProviderLocationError,
                        severity = StatusBannerSeverity.WARNING
                    )
                }
            }
            if (!settings.isManualLocation && !hasLocationPermission) {
                item {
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

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_weather_group_location)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_weather_show),
                        leadingIcon = Icons.Rounded.WbSunny,
                        checked = settings.showWeather,
                        onCheckedChange = onToggleWeather
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_weather_location),
                        subtitle = if (settings.isManualLocation) {
                            stringResource(R.string.compose_home_weather_manual, settings.customLocationAdd)
                        } else {
                            stringResource(R.string.compose_home_weather_auto)
                        },
                        leadingIcon = Icons.Rounded.LocationOn,
                        onClick = onOpenLocationPicker
                    )
                    if (settings.isManualLocation) {
                        SettingsGroupDivider()
                        SettingNavRow(
                            title = stringResource(R.string.compose_weather_use_auto),
                            subtitle = stringResource(R.string.compose_weather_use_auto_subtitle),
                            leadingIcon = Icons.Rounded.MyLocation,
                            onClick = { showSwitchToAutoDialog = true }
                        )
                    }
                }
            }

            item {
                val activeLevelLabel = when (privacySettings.privacyLevel) {
                    LocationPrivacyLevel.ACCURATE -> stringResource(R.string.m3_privacy_level_accurate)
                    LocationPrivacyLevel.BALANCED -> stringResource(R.string.m3_privacy_level_balanced)
                    LocationPrivacyLevel.PRIVATE -> stringResource(R.string.m3_privacy_level_private)
                    LocationPrivacyLevel.STRICT -> stringResource(R.string.m3_privacy_level_strict)
                    LocationPrivacyLevel.CITY_ONLY -> stringResource(R.string.m3_privacy_level_city_only)
                    LocationPrivacyLevel.MANUAL -> stringResource(R.string.m3_privacy_level_city_only)
                }
                SettingsGroupCard(title = stringResource(R.string.m3_privacy_group_title)) {
                    Text(
                        text = if (settings.isManualLocation) {
                            stringResource(R.string.m3_privacy_current_summary_manual)
                        } else {
                            stringResource(R.string.m3_privacy_current_summary_auto, activeLevelLabel)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            horizontal = AnotherWidgetTokens.HorizontalPadding,
                            vertical = 12.dp
                        )
                    )
                    if (!settings.isManualLocation) {
                        SettingsGroupDivider()
                        SegmentedChoiceRow(
                            title = stringResource(R.string.m3_privacy_query_level_title),
                            options = listOf(
                                LocationPrivacyLevel.ACCURATE to stringResource(R.string.m3_privacy_level_accurate),
                                LocationPrivacyLevel.BALANCED to stringResource(R.string.m3_privacy_level_balanced),
                                LocationPrivacyLevel.PRIVATE to stringResource(R.string.m3_privacy_level_private),
                                LocationPrivacyLevel.STRICT to stringResource(R.string.m3_privacy_level_strict),
                                LocationPrivacyLevel.CITY_ONLY to stringResource(R.string.m3_privacy_level_city_only)
                            ),
                            selected = privacySettings.privacyLevel,
                            onSelect = onSelectPrivacyLevel
                        )
                    }
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = stringResource(R.string.m3_privacy_display_precision_title),
                        options = listOf(
                            LocationDisplayPrecision.CITY to stringResource(R.string.m3_privacy_display_city),
                            LocationDisplayPrecision.APPROXIMATE to stringResource(R.string.m3_privacy_display_approximate),
                            LocationDisplayPrecision.PRECISE to stringResource(R.string.m3_privacy_display_precise)
                        ),
                        selected = privacySettings.displayPrecision,
                        onSelect = onSelectDisplayPrecision
                    )
                    Text(
                        text = stringResource(R.string.m3_privacy_display_decoupled_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            horizontal = AnotherWidgetTokens.HorizontalPadding,
                            vertical = 8.dp
                        )
                    )
                    Box(
                        modifier = Modifier.padding(
                            horizontal = AnotherWidgetTokens.HorizontalPadding,
                            vertical = 10.dp
                        )
                    ) {
                        StatusBanner(
                            title = stringResource(R.string.m3_privacy_impact_title),
                            message = stringResource(R.string.m3_privacy_impact_message),
                            severity = StatusBannerSeverity.INFO
                        )
                    }
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_weather_group_qweather)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AnotherWidgetTokens.HorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    draft.clearApiKey -> stringResource(R.string.compose_weather_key_will_clear)
                                    settings.hasQWeatherApiKey -> stringResource(R.string.compose_weather_key_configured)
                                    else -> stringResource(R.string.compose_weather_key_not_set)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (settings.hasQWeatherApiKey && !draft.clearApiKey) {
                                OutlinedButton(onClick = onMarkClearApiKey) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.compose_weather_clear_key))
                                }
                            }
                        }
                        OutlinedTextField(
                            value = draft.host,
                            onValueChange = onUpdateHost,
                            label = { Text(stringResource(R.string.compose_weather_host_label)) },
                            leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = draft.apiKey,
                            onValueChange = onUpdateApiKey,
                            label = { Text(stringResource(R.string.compose_weather_key_label)) },
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        SettingSwitchRow(
                            title = stringResource(R.string.compose_weather_android_restriction),
                            subtitle = stringResource(R.string.compose_weather_android_restriction_subtitle),
                            leadingIcon = Icons.Rounded.Security,
                            checked = draft.androidRestriction,
                            onCheckedChange = onUpdateAndroidRestriction
                        )
                        if (draft.testMessage != null) {
                            StatusBanner(
                                title = stringResource(R.string.compose_weather_tested_input),
                                message = draft.testMessage,
                                severity = if (draft.testSuccess == true) {
                                    StatusBannerSeverity.INFO
                                } else {
                                    StatusBannerSeverity.ERROR
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onTestCredentials,
                                enabled = !draft.isTesting && !draft.isSaving,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NetworkCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (draft.isTesting) {
                                        stringResource(R.string.compose_weather_testing)
                                    } else {
                                        stringResource(R.string.compose_weather_test_connection)
                                    }
                                )
                            }
                            Button(
                                onClick = onSaveCredentials,
                                enabled = draft.canSave,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (draft.isSaving) {
                                        stringResource(R.string.compose_action_saving)
                                    } else {
                                        stringResource(R.string.compose_action_save)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_weather_group_units)) {
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_weather_temp_unit),
                        options = listOf("C" to "°C", "F" to "°F"),
                        selected = settings.weatherTempUnit,
                        onSelect = onSelectTempUnit
                    )
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_weather_refresh_interval),
                        options = listOf(
                            0 to stringResource(R.string.compose_calendar_window_30m),
                            1 to stringResource(R.string.compose_calendar_window_1h),
                            2 to stringResource(R.string.compose_calendar_window_3h),
                            3 to stringResource(R.string.compose_calendar_window_6h),
                            4 to stringResource(R.string.compose_calendar_window_12h),
                            5 to stringResource(R.string.compose_weather_interval_24h)
                        ),
                        selected = settings.weatherRefreshPeriod.coerceIn(0, 5),
                        onSelect = onSelectRefreshPeriod
                    )
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_weather_icon_pack),
                        options = listOf(
                            Constants.WeatherIconPack.DEFAULT.rawValue to stringResource(R.string.compose_weather_pack_default),
                            Constants.WeatherIconPack.MINIMAL.rawValue to stringResource(R.string.compose_weather_pack_minimal),
                            Constants.WeatherIconPack.COOL.rawValue to stringResource(R.string.compose_weather_pack_cool),
                            Constants.WeatherIconPack.GOOGLE_NEWS.rawValue to stringResource(R.string.compose_weather_pack_google_news)
                        ),
                        selected = settings.weatherIconPack.coerceIn(0, 3),
                        onSelect = onSelectIconPack
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlanceScreen(
    settings: SettingsSnapshot,
    orderedProviders: List<Constants.GlanceProviderId>,
    hasNotificationAccess: Boolean,
    hasActivityRecognitionPermission: Boolean,
    onBack: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onRequestActivityRecognitionPermission: () -> Unit,
    onMoveUp: (Constants.GlanceProviderId) -> Unit,
    onMoveDown: (Constants.GlanceProviderId) -> Unit,
    onToggleShowEventsAsGlance: (Boolean) -> Unit,
    onToggleNextAlarm: (Boolean) -> Unit,
    onToggleBattery: (Boolean) -> Unit,
    onToggleDailySteps: (Boolean) -> Unit,
    onToggleGreetings: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleMusic: (Boolean) -> Unit,
    onUpdateCustomNotes: (String) -> Unit,
    onOpenMusicFilter: () -> Unit,
    onOpenNotificationsFilter: () -> Unit,
    onOpenMediaFormat: () -> Unit
) {
    var notesDraft by rememberSaveable(settings.customNotes) { mutableStateOf(settings.customNotes) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_home_second_row_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.compose_nav_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            if (!hasNotificationAccess) {
                item {
                    StatusBanner(
                        title = stringResource(R.string.compose_glance_notification_perm_title),
                        message = stringResource(R.string.compose_glance_notification_perm_message),
                        severity = StatusBannerSeverity.WARNING,
                        primaryActionLabel = stringResource(R.string.compose_action_open_notification_access),
                        onPrimaryAction = onOpenNotificationAccessSettings
                    )
                }
            }

            if (settings.showDailySteps && !hasActivityRecognitionPermission) {
                item {
                    StatusBanner(
                        title = stringResource(R.string.compose_glance_activity_perm_title),
                        message = stringResource(R.string.compose_glance_activity_perm_message),
                        severity = StatusBannerSeverity.WARNING,
                        primaryActionLabel = stringResource(R.string.compose_action_grant_permission),
                        onPrimaryAction = onRequestActivityRecognitionPermission
                    )
                }
            }

            item {
                StatusBanner(
                    title = stringResource(R.string.compose_glance_priority_title),
                    message = stringResource(R.string.compose_glance_priority_message),
                    severity = StatusBannerSeverity.INFO
                )
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_glance_group_toggles)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_glance_events_in_second_row),
                        leadingIcon = Icons.Rounded.Event,
                        checked = settings.showEventsAsGlanceProvider,
                        onCheckedChange = onToggleShowEventsAsGlance
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_glance_playing_media),
                        leadingIcon = Icons.Rounded.MusicNote,
                        checked = settings.showMusic,
                        onCheckedChange = onToggleMusic,
                        onRowClick = onOpenMusicFilter
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_glance_notifications),
                        leadingIcon = Icons.Rounded.Notifications,
                        checked = settings.showNotifications,
                        onCheckedChange = onToggleNotifications,
                        onRowClick = onOpenNotificationsFilter
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_glance_next_alarm),
                        leadingIcon = Icons.Rounded.Alarm,
                        checked = settings.showNextAlarm,
                        onCheckedChange = onToggleNextAlarm
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_glance_battery),
                        leadingIcon = Icons.Rounded.BatteryChargingFull,
                        checked = settings.showBatteryCharging,
                        onCheckedChange = onToggleBattery
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_glance_steps),
                        leadingIcon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                        checked = settings.showDailySteps,
                        onCheckedChange = onToggleDailySteps
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_glance_greetings),
                        leadingIcon = Icons.Rounded.WavingHand,
                        checked = settings.showGreetings,
                        onCheckedChange = onToggleGreetings
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_glance_media_format),
                        subtitle = stringResource(R.string.compose_glance_media_format_subtitle),
                        leadingIcon = Icons.AutoMirrored.Rounded.ShortText,
                        onClick = onOpenMediaFormat
                    )
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_glance_custom_notes)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AnotherWidgetTokens.HorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = notesDraft,
                            onValueChange = { notesDraft = it },
                            label = { Text(stringResource(R.string.compose_glance_note_label)) },
                            leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilledTonalButton(
                            onClick = { onUpdateCustomNotes(notesDraft) },
                            modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.compose_glance_save_note))
                        }
                    }
                }
            }

            itemsIndexed(orderedProviders, key = { _, p -> p.id }) { index, provider ->
                SettingsGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AnotherWidgetTokens.HorizontalPadding, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = providerIcon(provider),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${index + 1}. ${stringResource(providerLabelRes(provider))}",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilledTonalIconButton(
                                onClick = { onMoveUp(provider) },
                                enabled = index > 0
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.compose_action_move_up)
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { onMoveDown(provider) },
                                enabled = index < orderedProviders.lastIndex
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.compose_action_move_down)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun providerLabelRes(id: Constants.GlanceProviderId): Int = when (id) {
    Constants.GlanceProviderId.PLAYING_SONG -> R.string.compose_glance_playing_media
    Constants.GlanceProviderId.NEXT_CLOCK_ALARM -> R.string.compose_glance_next_alarm
    Constants.GlanceProviderId.BATTERY_LEVEL_LOW -> R.string.compose_glance_battery
    Constants.GlanceProviderId.CUSTOM_INFO -> R.string.compose_glance_custom_notes
    Constants.GlanceProviderId.GOOGLE_FIT_STEPS -> R.string.compose_glance_steps
    Constants.GlanceProviderId.NOTIFICATIONS -> R.string.compose_glance_notifications
    Constants.GlanceProviderId.GREETINGS -> R.string.compose_glance_greetings
    Constants.GlanceProviderId.EVENTS -> R.string.compose_calendar_group_events
}

private fun providerIcon(id: Constants.GlanceProviderId): ImageVector = when (id) {
    Constants.GlanceProviderId.PLAYING_SONG -> Icons.Rounded.MusicNote
    Constants.GlanceProviderId.NEXT_CLOCK_ALARM -> Icons.Rounded.Alarm
    Constants.GlanceProviderId.BATTERY_LEVEL_LOW -> Icons.Rounded.BatteryChargingFull
    Constants.GlanceProviderId.CUSTOM_INFO -> Icons.Rounded.EditNote
    Constants.GlanceProviderId.GOOGLE_FIT_STEPS -> Icons.AutoMirrored.Rounded.DirectionsWalk
    Constants.GlanceProviderId.NOTIFICATIONS -> Icons.Rounded.Notifications
    Constants.GlanceProviderId.GREETINGS -> Icons.Rounded.WavingHand
    Constants.GlanceProviderId.EVENTS -> Icons.Rounded.Event
}
