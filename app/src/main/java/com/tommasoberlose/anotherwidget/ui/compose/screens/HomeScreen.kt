package com.tommasoberlose.anotherwidget.ui.compose.screens

import android.text.format.DateFormat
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tommasoberlose.anotherwidget.core.rules.DateFormatRules
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingNavRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingSwitchRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupCard
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupDivider
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBanner
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBannerSeverity
import com.tommasoberlose.anotherwidget.ui.compose.components.WidgetPreviewCard
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTokens
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WidgetConfigSessionViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    settings: SettingsSnapshot,
    sessionState: WidgetConfigSessionViewModel.SessionState,
    onToggleClock: (Boolean) -> Unit,
    onToggleCalendar: (Boolean) -> Unit,
    onToggleWeather: (Boolean) -> Unit,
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
                title = { Text("Another Widget") },
                actions = {
                    TextButton(onClick = onOpenAppSettings) {
                        Text("Settings")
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
                                title = "Widget render failed",
                                message = sessionState.outcome.reason,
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
                                    modifier = Modifier.height(20.dp).width(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text("Add ${sessionState.sizeLabel} widget")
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
            // I08: Only split into two panes when width >= 840dp AND live preview is enabled.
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
                        onToggleClock = onToggleClock,
                        onToggleCalendar = onToggleCalendar,
                        onToggleWeather = onToggleWeather,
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
                    onToggleClock = onToggleClock,
                    onToggleCalendar = onToggleCalendar,
                    onToggleWeather = onToggleWeather,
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
    onToggleClock: (Boolean) -> Unit,
    onToggleCalendar: (Boolean) -> Unit,
    onToggleWeather: (Boolean) -> Unit,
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

        if (settings.showXiaomiWarning) {
            item(key = "xiaomi_tip") {
                StatusBanner(
                    title = "Background updates tip",
                    message = "Allow unrestricted battery usage so scheduled widget refreshes stay timely.",
                    severity = StatusBannerSeverity.INFO,
                    secondaryActionLabel = "Dismiss",
                    onSecondaryAction = onDismissXiaomiWarning
                )
            }
        }

        item(key = "content_group") {
            SettingsGroupCard(title = "Content") {
                SettingSwitchRow(
                    title = "Clock",
                    subtitle = if (settings.showClock) {
                        val tz = settings.altTimezoneLabel.ifBlank { "System time" }
                        "${settings.clockTextSize.toInt()} sp · $tz"
                    } else {
                        "Hidden"
                    },
                    checked = settings.showClock,
                    onCheckedChange = onToggleClock,
                    onRowClick = onOpenClock
                )
                SettingsGroupDivider()
                SettingSwitchRow(
                    title = "Calendar",
                    subtitle = if (settings.showEvents) {
                        if (settings.showEventsAsGlanceProvider) "Shown in Second Row" else "Dedicated event row"
                    } else {
                        "Hidden"
                    },
                    checked = settings.showEvents,
                    onCheckedChange = onToggleCalendar,
                    onRowClick = onOpenCalendar
                )
                SettingsGroupDivider()
                SettingSwitchRow(
                    title = "Weather",
                    subtitle = if (settings.showWeather) {
                        if (settings.isManualLocation) "Manual · ${settings.customLocationAdd}" else "Automatic location"
                    } else {
                        "Hidden"
                    },
                    checked = settings.showWeather,
                    onCheckedChange = onToggleWeather,
                    onRowClick = onOpenWeather
                )
                SettingsGroupDivider()
                SettingNavRow(
                    title = "Second Row",
                    subtitle = "Priority order & candidate details",
                    onClick = onOpenGlance
                )
            }
        }

        item(key = "appearance_group") {
            SettingsGroupCard(title = "Appearance") {
                SettingNavRow(
                    title = "Layout, Font & Date",
                    subtitle = "Alignment, sizes (${settings.textMainSize.toInt()}/${settings.textSecondSize.toInt()} sp), shadows, date pattern",
                    onClick = onOpenAppearance
                )
            }
        }

        item(key = "actions_group") {
            SettingsGroupCard(title = "Interactions & App") {
                SettingNavRow(
                    title = "Tap Actions",
                    subtitle = "Calendar, weather & clock targets",
                    onClick = onOpenTapActions
                )
                SettingsGroupDivider()
                SettingNavRow(
                    title = "App Settings",
                    subtitle = "Theme, Refresh Now, Backup & Restore, Diagnostics",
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
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val locale = Locale.getDefault()
    val dateLine = if (settings.dateFormat.isNotBlank()) {
        when (val res = DateFormatRules.validateAndFormat(
            pattern = settings.dateFormat,
            epochMillis = nowMillis,
            locale = locale,
            capitalizeWords = settings.isDateCapitalize,
            uppercase = settings.isDateUppercase
        )) {
            is DateFormatRules.ValidationResult.Valid -> res.formatted
            is DateFormatRules.ValidationResult.Invalid ->
                SimpleDateFormat("EEEE, MMM d", locale).format(Date(nowMillis))
        }
    } else {
        DateFormatRules.applyCasing(
            SimpleDateFormat("EEEE, MMM d", locale).format(Date(nowMillis)),
            locale = locale,
            capitalizeWords = settings.isDateCapitalize,
            uppercase = settings.isDateUppercase
        )
    }

    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val clockPattern = when {
        is24Hour -> "HH:mm"
        settings.showAMPMIndicator -> "h:mm a"
        else -> "h:mm"
    }
    val clockLine = SimpleDateFormat(clockPattern, locale).format(Date(nowMillis))
    val align = when (settings.widgetAlign) {
        0 -> Alignment.Start
        1 -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val textAlign = when (settings.widgetAlign) {
        0 -> TextAlign.Start
        1 -> TextAlign.End
        else -> TextAlign.Center
    }

    WidgetPreviewCard(
        badgeText = "${sessionState.sizeLabel} · Changes apply to all sizes",
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = align
        ) {
            if (settings.showClock) {
                Text(
                    text = clockLine,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = settings.clockTextSize.coerceIn(18f, 44f).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = textAlign
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = dateLine,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = settings.textMainSize.coerceIn(14f, 28f).sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = textAlign
            )
            val secondarySummary = buildList {
                if (settings.showWeather) {
                    if (settings.weatherIcon.isNotBlank()) {
                        val displayTemp = when {
                            settings.weatherRealTempUnit == "C" && settings.weatherTempUnit == "F" ->
                                settings.weatherTemp * 9f / 5f + 32f
                            settings.weatherRealTempUnit == "F" && settings.weatherTempUnit == "C" ->
                                (settings.weatherTemp - 32f) * 5f / 9f
                            else -> settings.weatherTemp
                        }
                        add("${displayTemp.roundToInt()}°${settings.weatherTempUnit}")
                    } else if (settings.isManualLocation) {
                        add("${settings.customLocationAdd} (awaiting weather)")
                    } else {
                        add("Weather pending")
                    }
                }
                if (settings.showEvents) {
                    add("Calendar active")
                }
            }.joinToString(" · ")
            if (secondarySummary.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = secondarySummary,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = settings.textSecondSize.coerceIn(12f, 20f).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = textAlign
                )
            }
        }
    }
}
