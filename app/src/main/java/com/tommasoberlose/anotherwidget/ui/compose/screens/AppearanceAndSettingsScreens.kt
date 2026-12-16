package com.tommasoberlose.anotherwidget.ui.compose.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tommasoberlose.anotherwidget.core.rules.DateFormatRules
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceScreen(
    settings: SettingsSnapshot,
    onBack: () -> Unit,
    onSelectAlign: (Int) -> Unit,
    onMainSizeChange: (Float) -> Unit,
    onSecondSizeChange: (Float) -> Unit,
    onSelectFont: (Int) -> Unit,
    onSaveDateFormat: (String) -> Unit,
    onToggleDateCapitalize: (Boolean) -> Unit,
    onToggleDateUppercase: (Boolean) -> Unit,
    validateDatePattern: (String) -> DateFormatRules.ValidationResult
) {
    var datePatternDraft by remember(settings.dateFormat) { mutableStateOf(settings.dateFormat) }
    val dateValidation = remember(datePatternDraft, settings.isDateCapitalize, settings.isDateUppercase) {
        if (datePatternDraft.isBlank()) null else validateDatePattern(datePatternDraft)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Appearance") },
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
                .imePadding(),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            item {
                SettingsGroupCard(title = "Layout") {
                    SegmentedChoiceRow(
                        title = "Widget alignment",
                        options = listOf(
                            Constants.WidgetAlign.LEFT.rawValue to "Left",
                            Constants.WidgetAlign.CENTER.rawValue to "Center",
                            Constants.WidgetAlign.RIGHT.rawValue to "Right"
                        ),
                        selected = settings.widgetAlign,
                        onSelect = onSelectAlign
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Typography") {
                    SegmentedChoiceRow(
                        title = "Font family",
                        options = listOf(
                            0 to "System",
                            Constants.CUSTOM_FONT_GOOGLE_SANS to "Google Sans",
                            Constants.CUSTOM_FONT_DOWNLOADED to "Custom"
                        ),
                        selected = settings.customFont.coerceIn(0, Constants.CUSTOM_FONT_DOWNLOADED),
                        onSelect = onSelectFont
                    )
                    SettingsGroupDivider()
                    SizeStepperRow(
                        title = "Main line size",
                        value = settings.textMainSize,
                        minValue = 8f,
                        maxValue = 200f,
                        onValueChange = onMainSizeChange
                    )
                    SettingsGroupDivider()
                    SizeStepperRow(
                        title = "Second line size",
                        value = settings.textSecondSize,
                        minValue = 8f,
                        maxValue = 200f,
                        onValueChange = onSecondSizeChange
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Date format") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AnotherWidgetTokens.HorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = datePatternDraft,
                            onValueChange = { datePatternDraft = it },
                            label = { Text("Custom SimpleDateFormat pattern (blank = default)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        when (dateValidation) {
                            is DateFormatRules.ValidationResult.Valid -> {
                                Text(
                                    text = "Preview: ${dateValidation.formatted}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            is DateFormatRules.ValidationResult.Invalid -> {
                                StatusBanner(
                                    title = "Invalid date pattern",
                                    message = dateValidation.reason,
                                    severity = StatusBannerSeverity.ERROR
                                )
                            }
                            null -> {
                                Text(
                                    text = "Using localized default date format",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = { onSaveDateFormat(datePatternDraft) },
                            enabled = datePatternDraft.isBlank() || dateValidation is DateFormatRules.ValidationResult.Valid,
                            modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                        ) {
                            Text("Save date format")
                        }
                    }
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Capitalize words",
                        checked = settings.isDateCapitalize,
                        onCheckedChange = onToggleDateCapitalize
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Uppercase date",
                        checked = settings.isDateUppercase,
                        onCheckedChange = onToggleDateUppercase
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TapActionsScreen(
    onBack: () -> Unit,
    onOpenCalendarAppPicker: () -> Unit,
    onOpenWeatherAppPicker: () -> Unit,
    onOpenClockAppPicker: () -> Unit,
    onOpenCalendarScreen: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Tap Actions") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back") }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            item {
                SettingsGroupCard(title = "Widget click targets") {
                    SettingNavRow(
                        title = "Date / Calendar tap",
                        subtitle = "Choose app opened on date tap",
                        onClick = onOpenCalendarAppPicker
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Weather tap",
                        subtitle = "Choose app opened on weather tap",
                        onClick = onOpenWeatherAppPicker
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Clock tap",
                        subtitle = "Choose app opened on clock tap",
                        onClick = onOpenClockAppPicker
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Event tap behavior",
                        subtitle = "Managed in Calendar settings",
                        onClick = onOpenCalendarScreen
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    settings: SettingsSnapshot,
    onBack: () -> Unit,
    onSelectDarkTheme: (Int) -> Unit,
    onToggleShowPreview: (Boolean) -> Unit,
    onRefreshNow: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onToggleDebugMode: (Boolean) -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("App Settings") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back") }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            item {
                SettingsGroupCard(title = "Preview & theme") {
                    SegmentedChoiceRow(
                        title = "App theme",
                        options = listOf(
                            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM to "System",
                            AppCompatDelegate.MODE_NIGHT_NO to "Light",
                            AppCompatDelegate.MODE_NIGHT_YES to "Dark"
                        ),
                        selected = settings.darkThemePreference,
                        onSelect = onSelectDarkTheme
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = "Show live preview",
                        checked = settings.showPreview,
                        onCheckedChange = onToggleShowPreview
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Data & maintenance") {
                    SettingNavRow(
                        title = "Refresh widget now",
                        subtitle = "Re-sync weather, calendar & media",
                        onClick = onRefreshNow
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Backup & Restore",
                        subtitle = "Export or import JSON v1 settings",
                        onClick = onOpenBackupRestore
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Diagnostics & links") {
                    SettingSwitchRow(
                        title = "Debug mode",
                        subtitle = "Opt-in local diagnostic logging",
                        checked = settings.debugMode,
                        onCheckedChange = onToggleDebugMode
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Feedback & Issues",
                        subtitle = "Open project issue tracker",
                        onClick = onOpenFeedback
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = "Privacy policy",
                        subtitle = "Read privacy policy",
                        onClick = onOpenPrivacyPolicy
                    )
                }
            }
        }
    }
}
