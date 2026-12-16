package com.tommasoberlose.anotherwidget.ui.compose.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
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
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Clock") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back") }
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
                SettingsGroupCard(title = "Display") {
                    SettingSwitchRow(
                        title = "Show clock",
                        checked = settings.showClock,
                        onCheckedChange = onToggleClock
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Show AM/PM indicator",
                        subtitle = "Displayed in 12-hour format",
                        checked = settings.showAMPMIndicator,
                        onCheckedChange = onToggleAmPm
                    )
                    SettingsGroupDivider()
                    SizeStepperRow(
                        title = "Clock text size",
                        value = settings.clockTextSize,
                        minValue = 12f,
                        maxValue = 300f,
                        onValueChange = onClockSizeChange
                    )
                }
            }
            item {
                SettingsGroupCard(title = "Time zone & tap target") {
                    SettingNavRow(
                        title = "Second time zone",
                        subtitle = settings.altTimezoneLabel.ifBlank { "System time only" },
                        onClick = onOpenTimeZonePicker
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Clock tap action",
                        subtitle = "Choose app opened on clock tap",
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
                title = { Text("Calendar") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back") }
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
                        title = "Calendar permission needed",
                        message = "Grant Read Calendar access to display upcoming events on your widget.",
                        severity = StatusBannerSeverity.WARNING,
                        primaryActionLabel = "Allow",
                        onPrimaryAction = onRequestCalendarPermission
                    )
                }
            }
            item {
                SettingsGroupCard(title = "Calendar events") {
                    SettingSwitchRow(
                        title = "Show calendar events",
                        checked = settings.showEvents,
                        onCheckedChange = onToggleEvents
                    )
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = "Look-ahead window",
                        options = listOf(
                            6 to "30m",
                            7 to "1h",
                            0 to "3h",
                            1 to "6h",
                            2 to "12h",
                            3 to "1d",
                            4 to "3d",
                            5 to "7d"
                        ),
                        selected = settings.showUntil.coerceIn(0, 7),
                        onSelect = onSelectShowUntil
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Second Row placement",
                        subtitle = if (settings.showEventsAsGlanceProvider) {
                            "Events participate in Second Row priority"
                        } else {
                            "Events use the dedicated event row"
                        },
                        onClick = onOpenGlance
                    )
                }
            }
            item {
                SettingsGroupCard(title = "Filters & display") {
                    SettingSwitchRow(
                        title = "Show all-day events",
                        checked = settings.calendarAllDay,
                        onCheckedChange = onToggleAllDay
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Show declined events",
                        checked = settings.showDeclinedEvents,
                        onCheckedChange = onToggleDeclined
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Show invited events",
                        checked = settings.showInvitedEvents,
                        onCheckedChange = onToggleInvited
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Show accepted events",
                        checked = settings.showAcceptedEvents,
                        onCheckedChange = onToggleAccepted
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Show only busy events",
                        checked = settings.showOnlyBusyEvents,
                        onCheckedChange = onToggleOnlyBusy
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Show time remaining",
                        checked = settings.showDiffTime,
                        onCheckedChange = onToggleDiffTime
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Allow multi-line event title",
                        checked = settings.showNextEventOnMultipleLines,
                        onCheckedChange = onToggleMultiLine
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Show event paging arrows",
                        checked = settings.showNextEvent,
                        onCheckedChange = onTogglePagingArrows
                    )
                }
            }
            item {
                SettingsGroupCard(title = "Event tap behavior") {
                    SettingSwitchRow(
                        title = "Open event details on tap",
                        subtitle = "Single owner for calendar event click action (off = open calendar day)",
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
    onSelectIconPack: (Int) -> Unit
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
            title = { Text("Switch to automatic location?") },
            text = { Text("This clears the selected manual city (${settings.customLocationAdd}) and resumes device location checks.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSwitchToAutoDialog = false
                        onClearManualLocation()
                    }
                ) { Text("Switch to auto") }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchToAutoDialog = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Weather") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back") }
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
                        title = "Weather provider error",
                        message = settings.weatherProviderError,
                        severity = StatusBannerSeverity.ERROR
                    )
                }
            }
            if (settings.weatherProviderLocationError.isNotBlank()) {
                item {
                    StatusBanner(
                        title = "Location error",
                        message = settings.weatherProviderLocationError,
                        severity = StatusBannerSeverity.WARNING
                    )
                }
            }
            if (!settings.isManualLocation && !hasLocationPermission) {
                item {
                    StatusBanner(
                        title = "Location permission needed",
                        message = "Grant location permission for automatic weather, or pick a manual city.",
                        severity = StatusBannerSeverity.WARNING,
                        primaryActionLabel = "Allow",
                        onPrimaryAction = onRequestLocationPermission,
                        secondaryActionLabel = "Pick city",
                        onSecondaryAction = onOpenLocationPicker
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Weather & location") {
                    SettingSwitchRow(
                        title = "Show weather",
                        checked = settings.showWeather,
                        onCheckedChange = onToggleWeather
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Location",
                        subtitle = if (settings.isManualLocation) {
                            "Manual · ${settings.customLocationAdd}"
                        } else {
                            "Automatic location"
                        },
                        onClick = onOpenLocationPicker
                    )
                    if (settings.isManualLocation) {
                        SettingsGroupDivider()
                        SettingNavRow(
                            title = "Use automatic location",
                            subtitle = "Clears manual city and resumes GPS/network checks",
                            onClick = { showSwitchToAutoDialog = true }
                        )
                    }
                }
            }

            item {
                SettingsGroupCard(title = "QWeather credentials") {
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
                                    draft.clearApiKey -> "Stored API key will be cleared on Save"
                                    settings.hasQWeatherApiKey -> "API key configured (leave blank to keep)"
                                    else -> "API key not set"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (settings.hasQWeatherApiKey && !draft.clearApiKey) {
                                TextButton(onClick = onMarkClearApiKey) {
                                    Text("Clear key")
                                }
                            }
                        }
                        OutlinedTextField(
                            value = draft.host,
                            onValueChange = onUpdateHost,
                            label = { Text("API Host") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = draft.apiKey,
                            onValueChange = onUpdateApiKey,
                            label = { Text("New API Key (in-memory until Save)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        SettingSwitchRow(
                            title = "Android app restriction",
                            subtitle = "Send package & signing cert headers",
                            checked = draft.androidRestriction,
                            onCheckedChange = onUpdateAndroidRestriction
                        )
                        if (draft.testMessage != null) {
                            StatusBanner(
                                title = "Tested input",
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
                                Text(if (draft.isTesting) "Testing…" else "Test connection")
                            }
                            Button(
                                onClick = onSaveCredentials,
                                enabled = draft.canSave,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                            ) {
                                Text(if (draft.isSaving) "Saving…" else "Save")
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = "Units, refresh & icons") {
                    SegmentedChoiceRow(
                        title = "Temperature unit",
                        options = listOf("C" to "°C", "F" to "°F"),
                        selected = settings.weatherTempUnit,
                        onSelect = onSelectTempUnit
                    )
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = "Check interval (3h forecast cache reused)",
                        options = listOf(0 to "30m", 1 to "1h", 2 to "3h", 3 to "6h", 4 to "12h", 5 to "24h"),
                        selected = settings.weatherRefreshPeriod.coerceIn(0, 5),
                        onSelect = onSelectRefreshPeriod
                    )
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = "Weather icon pack",
                        options = listOf(
                            Constants.WeatherIconPack.DEFAULT.rawValue to "Default",
                            Constants.WeatherIconPack.MINIMAL.rawValue to "Minimal",
                            Constants.WeatherIconPack.COOL.rawValue to "Cool",
                            Constants.WeatherIconPack.GOOGLE_NEWS.rawValue to "Google News"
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
    onBack: () -> Unit,
    onMoveUp: (Constants.GlanceProviderId) -> Unit,
    onMoveDown: (Constants.GlanceProviderId) -> Unit,
    onToggleShowEventsAsGlance: (Boolean) -> Unit,
    onToggleNextAlarm: (Boolean) -> Unit,
    onToggleBattery: (Boolean) -> Unit,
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
                title = { Text("Second Row") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back") }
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
                StatusBanner(
                    title = "Priority order",
                    message = "Dedicated calendar event takes precedence when active unless routed to Second Row. First available candidate from top to bottom is displayed.",
                    severity = StatusBannerSeverity.INFO
                )
            }

            item {
                SettingsGroupCard(title = "Candidate toggles") {
                    SettingSwitchRow(
                        title = "Calendar events in Second Row",
                        checked = settings.showEventsAsGlanceProvider,
                        onCheckedChange = onToggleShowEventsAsGlance
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Playing media",
                        checked = settings.showMusic,
                        onCheckedChange = onToggleMusic,
                        onRowClick = onOpenMusicFilter
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Notifications",
                        checked = settings.showNotifications,
                        onCheckedChange = onToggleNotifications,
                        onRowClick = onOpenNotificationsFilter
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Next alarm",
                        checked = settings.showNextAlarm,
                        onCheckedChange = onToggleNextAlarm
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Battery & charging",
                        checked = settings.showBatteryCharging,
                        onCheckedChange = onToggleBattery
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Greetings",
                        checked = settings.showGreetings,
                        onCheckedChange = onToggleGreetings
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Media info format",
                        subtitle = "Customize title, artist & album template",
                        onClick = onOpenMediaFormat
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Custom notes") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AnotherWidgetTokens.HorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = notesDraft,
                            onValueChange = { notesDraft = it },
                            label = { Text("Custom note text") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilledTonalButton(
                            onClick = { onUpdateCustomNotes(notesDraft) },
                            modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                        ) {
                            Text("Save note")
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
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${index + 1}. ${providerLabel(provider)}",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { onMoveUp(provider) },
                                enabled = index > 0,
                                modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                            ) { Text("Up") }
                            TextButton(
                                onClick = { onMoveDown(provider) },
                                enabled = index < orderedProviders.lastIndex,
                                modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                            ) { Text("Down") }
                        }
                    }
                }
            }
        }
    }
}

private fun providerLabel(id: Constants.GlanceProviderId): String = when (id) {
    Constants.GlanceProviderId.PLAYING_SONG -> "Playing Media"
    Constants.GlanceProviderId.NEXT_CLOCK_ALARM -> "Next Alarm"
    Constants.GlanceProviderId.BATTERY_LEVEL_LOW -> "Battery & Charging"
    Constants.GlanceProviderId.CUSTOM_INFO -> "Custom Notes"
    Constants.GlanceProviderId.GOOGLE_FIT_STEPS -> "Daily Steps"
    Constants.GlanceProviderId.NOTIFICATIONS -> "Notifications"
    Constants.GlanceProviderId.GREETINGS -> "Greetings"
    Constants.GlanceProviderId.EVENTS -> "Calendar Events"
}
