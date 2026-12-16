package com.tommasoberlose.anotherwidget.ui.compose.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.rules.DateFormatRules
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.ui.compose.components.RealWidgetPreview
import com.tommasoberlose.anotherwidget.ui.compose.components.SegmentedChoiceRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingNavRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingSwitchRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupCard
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupDivider
import com.tommasoberlose.anotherwidget.ui.compose.components.SizeStepperRow
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBanner
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBannerSeverity
import com.tommasoberlose.anotherwidget.ui.compose.components.WidgetPreviewCard
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceScreen(
    settings: SettingsSnapshot,
    onBack: () -> Unit,
    onSelectAlign: (Int) -> Unit,
    onToggleDividers: (Boolean) -> Unit,
    onMainSizeChange: (Float) -> Unit,
    onSecondSizeChange: (Float) -> Unit,
    onSelectFont: (Int) -> Unit,
    onOpenCustomFontPicker: () -> Unit,
    onSelectShadow: (level: Int, isDark: Boolean) -> Unit,
    onSaveDateFormat: (String) -> Unit,
    onSelectDateCasing: (capitalize: Boolean, uppercase: Boolean) -> Unit,
    validateDatePattern: (String) -> DateFormatRules.ValidationResult
) {
    var datePatternDraft by rememberSaveable(settings.dateFormat) { mutableStateOf(settings.dateFormat) }
    var editingDarkShadow by rememberSaveable { mutableStateOf(false) }

    val dateValidation = remember(datePatternDraft, settings.isDateCapitalize, settings.isDateUppercase) {
        if (datePatternDraft.isBlank()) null else validateDatePattern(datePatternDraft)
    }

    val currentCasingMode = when {
        settings.isDateUppercase -> 2
        settings.isDateCapitalize -> 1
        else -> 0
    }

    val mainSizeTitle = stringResource(R.string.compose_appearance_main_size)
    val secondSizeTitle = stringResource(R.string.compose_appearance_second_size)
    val spUnit = stringResource(R.string.compose_unit_sp)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_appearance_title)) },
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
        val previewBadge = stringResource(R.string.compose_preview_badge, "4×1")
        val previewContentDesc = stringResource(R.string.compose_preview_content_desc)
        val settingsList: @Composable (Modifier, Boolean) -> Unit = { listModifier, includeInlinePreview ->
            LazyColumn(
                modifier = listModifier,
                contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
            ) {
                if (includeInlinePreview) {
                    item(key = "inline_appearance_preview") {
                        WidgetPreviewCard(
                            badgeText = previewBadge,
                            previewContentDescription = previewContentDesc,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RealWidgetPreview(
                                settings = settings,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            item {
                SettingsGroupCard(title = stringResource(R.string.compose_appearance_group_layout)) {
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_appearance_alignment),
                        options = listOf(
                            Constants.WidgetAlign.LEFT.rawValue to stringResource(R.string.compose_appearance_align_left),
                            Constants.WidgetAlign.CENTER.rawValue to stringResource(R.string.compose_appearance_align_center),
                            Constants.WidgetAlign.RIGHT.rawValue to stringResource(R.string.compose_appearance_align_right)
                        ),
                        selected = settings.widgetAlign,
                        onSelect = onSelectAlign
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_appearance_dividers),
                        leadingIcon = Icons.Rounded.HorizontalRule,
                        checked = settings.showDividers,
                        onCheckedChange = onToggleDividers
                    )
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_appearance_group_typography)) {
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_appearance_font_family),
                        options = buildList {
                            add(0 to stringResource(R.string.compose_appearance_font_system))
                            add(Constants.CUSTOM_FONT_GOOGLE_SANS to stringResource(R.string.compose_appearance_font_google_sans))
                            if (settings.customFontFile.isNotBlank()) {
                                add(Constants.CUSTOM_FONT_DOWNLOADED to stringResource(R.string.compose_appearance_font_custom))
                            }
                        },
                        selected = settings.customFont.let {
                            if (it == Constants.CUSTOM_FONT_DOWNLOADED && settings.customFontFile.isBlank()) {
                                Constants.CUSTOM_FONT_GOOGLE_SANS
                            } else {
                                it.coerceIn(0, Constants.CUSTOM_FONT_DOWNLOADED)
                            }
                        },
                        onSelect = onSelectFont
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_appearance_browse_fonts),
                        subtitle = settings.customFontName.ifBlank {
                            stringResource(R.string.compose_appearance_browse_fonts_subtitle)
                        },
                        leadingIcon = Icons.Rounded.FontDownload,
                        onClick = onOpenCustomFontPicker
                    )
                    SettingsGroupDivider()
                    SizeStepperRow(
                        title = mainSizeTitle,
                        value = settings.textMainSize,
                        minValue = 8f,
                        maxValue = 200f,
                        onValueChange = onMainSizeChange,
                        unitSuffix = spUnit,
                        decreaseContentDescription = stringResource(R.string.compose_action_decrease, mainSizeTitle),
                        increaseContentDescription = stringResource(R.string.compose_action_increase, mainSizeTitle)
                    )
                    SettingsGroupDivider()
                    SizeStepperRow(
                        title = secondSizeTitle,
                        value = settings.textSecondSize,
                        minValue = 8f,
                        maxValue = 200f,
                        onValueChange = onSecondSizeChange,
                        unitSuffix = spUnit,
                        decreaseContentDescription = stringResource(R.string.compose_action_decrease, secondSizeTitle),
                        increaseContentDescription = stringResource(R.string.compose_action_increase, secondSizeTitle)
                    )
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_appearance_shadow_theme),
                        options = listOf(
                            false to stringResource(R.string.compose_appearance_theme_light),
                            true to stringResource(R.string.compose_appearance_theme_dark)
                        ),
                        selected = editingDarkShadow,
                        onSelect = { editingDarkShadow = it }
                    )
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = if (editingDarkShadow) {
                            stringResource(R.string.compose_appearance_shadow_dark)
                        } else {
                            stringResource(R.string.compose_appearance_shadow_light)
                        },
                        options = listOf(
                            0 to stringResource(R.string.compose_appearance_shadow_off),
                            1 to stringResource(R.string.compose_appearance_shadow_normal),
                            2 to stringResource(R.string.compose_appearance_shadow_strong)
                        ),
                        selected = if (editingDarkShadow) settings.textShadowDark else settings.textShadow,
                        onSelect = { level -> onSelectShadow(level, editingDarkShadow) }
                    )
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_appearance_group_date)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AnotherWidgetTokens.HorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = datePatternDraft,
                            onValueChange = { datePatternDraft = it.take(128) },
                            label = { Text(stringResource(R.string.compose_appearance_date_pattern_label)) },
                            leadingIcon = { Icon(Icons.Rounded.DateRange, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        when (dateValidation) {
                            is DateFormatRules.ValidationResult.Valid -> {
                                Text(
                                    text = stringResource(R.string.compose_appearance_date_preview, dateValidation.formatted),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            is DateFormatRules.ValidationResult.Invalid -> {
                                StatusBanner(
                                    title = stringResource(R.string.compose_appearance_date_invalid_title),
                                    message = stringResource(R.string.compose_date_format_invalid),
                                    severity = StatusBannerSeverity.ERROR
                                )
                            }
                            null -> {
                                Text(
                                    text = stringResource(R.string.compose_appearance_date_default_hint),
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
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.compose_appearance_save_date))
                        }
                    }
                    SettingsGroupDivider()
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_appearance_date_casing),
                        options = listOf(
                            0 to stringResource(R.string.compose_appearance_casing_normal),
                            1 to stringResource(R.string.compose_appearance_casing_capitalize),
                            2 to stringResource(R.string.compose_appearance_casing_uppercase)
                        ),
                        selected = currentCasingMode,
                        onSelect = { mode ->
                            when (mode) {
                                2 -> onSelectDateCasing(false, true)
                                1 -> onSelectDateCasing(true, false)
                                else -> onSelectDateCasing(false, false)
                            }
                        }
                    )
                }
            }
        }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            if (maxWidth >= 840.dp) {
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
                            .padding(vertical = 12.dp)
                    ) {
                        WidgetPreviewCard(
                            badgeText = previewBadge,
                            previewContentDescription = previewContentDesc,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RealWidgetPreview(
                                settings = settings,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    settingsList(Modifier.weight(0.58f).fillMaxHeight(), false)
                }
            } else if (maxHeight >= 560.dp) {
                Column(modifier = Modifier.fillMaxSize()) {
                    WidgetPreviewCard(
                        badgeText = previewBadge,
                        previewContentDescription = previewContentDesc,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .padding(
                                start = AnotherWidgetTokens.HorizontalPadding,
                                end = AnotherWidgetTokens.HorizontalPadding,
                                top = 8.dp,
                                bottom = 4.dp
                            )
                    ) {
                        RealWidgetPreview(
                            settings = settings,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    settingsList(Modifier.weight(1f).fillMaxWidth(), false)
                }
            } else {
                settingsList(Modifier.fillMaxSize(), true)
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
                title = { Text(stringResource(R.string.compose_home_tap_actions_title)) },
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
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            item {
                SettingsGroupCard(title = stringResource(R.string.compose_tap_group_targets)) {
                    SettingNavRow(
                        title = stringResource(R.string.compose_tap_date_title),
                        subtitle = stringResource(R.string.compose_tap_date_subtitle),
                        leadingIcon = Icons.Rounded.CalendarMonth,
                        onClick = onOpenCalendarAppPicker
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_tap_weather_title),
                        subtitle = stringResource(R.string.compose_tap_weather_subtitle),
                        leadingIcon = Icons.Rounded.WbSunny,
                        onClick = onOpenWeatherAppPicker
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_tap_clock_title),
                        subtitle = stringResource(R.string.compose_clock_tap_action_subtitle),
                        leadingIcon = Icons.Rounded.Schedule,
                        onClick = onOpenClockAppPicker
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_tap_event_title),
                        subtitle = stringResource(R.string.compose_tap_event_subtitle),
                        leadingIcon = Icons.Rounded.Event,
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
    onToggleShowWallpaper: (Boolean) -> Unit,
    onRefreshNow: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onToggleDebugMode: (Boolean) -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit
) {
    var showClearLogsDialog by remember { mutableStateOf(false) }

    if (showClearLogsDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogsDialog = false },
            title = { Text(stringResource(R.string.compose_settings_clear_logs_title)) },
            text = { Text(stringResource(R.string.compose_settings_clear_logs_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearLogsDialog = false
                        onClearDiagnosticLogs()
                    }
                ) { Text(stringResource(R.string.compose_action_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearLogsDialog = false }) {
                    Text(stringResource(R.string.compose_action_cancel))
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_home_app_settings_title)) },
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
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(AnotherWidgetTokens.HorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            item {
                SettingsGroupCard(title = stringResource(R.string.compose_settings_group_preview_theme)) {
                    SegmentedChoiceRow(
                        title = stringResource(R.string.compose_settings_app_theme),
                        options = listOf(
                            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM to stringResource(R.string.compose_settings_theme_system),
                            AppCompatDelegate.MODE_NIGHT_NO to stringResource(R.string.compose_appearance_theme_light),
                            AppCompatDelegate.MODE_NIGHT_YES to stringResource(R.string.compose_appearance_theme_dark)
                        ),
                        selected = settings.darkThemePreference,
                        onSelect = onSelectDarkTheme
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_settings_show_preview),
                        leadingIcon = Icons.Rounded.Visibility,
                        checked = settings.showPreview,
                        onCheckedChange = onToggleShowPreview
                    )
                    SettingsGroupDivider()
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_settings_show_wallpaper),
                        leadingIcon = Icons.Rounded.Wallpaper,
                        checked = settings.showWallpaper,
                        onCheckedChange = onToggleShowWallpaper
                    )
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_settings_group_data)) {
                    SettingNavRow(
                        title = stringResource(R.string.compose_settings_refresh_now),
                        subtitle = stringResource(R.string.compose_settings_refresh_now_subtitle),
                        leadingIcon = Icons.Rounded.Refresh,
                        onClick = onRefreshNow
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_settings_backup_restore),
                        subtitle = stringResource(R.string.compose_settings_backup_restore_subtitle),
                        leadingIcon = Icons.Rounded.Backup,
                        onClick = onOpenBackupRestore
                    )
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.compose_settings_group_diagnostics)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.compose_settings_debug_mode),
                        subtitle = stringResource(R.string.compose_settings_debug_mode_subtitle),
                        leadingIcon = Icons.Rounded.BugReport,
                        checked = settings.debugMode,
                        onCheckedChange = onToggleDebugMode
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_settings_clear_logs),
                        subtitle = stringResource(R.string.compose_settings_clear_logs_subtitle),
                        leadingIcon = Icons.Rounded.DeleteOutline,
                        onClick = { showClearLogsDialog = true }
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_settings_feedback),
                        subtitle = stringResource(R.string.compose_settings_feedback_subtitle),
                        leadingIcon = Icons.Rounded.Feedback,
                        onClick = onOpenFeedback
                    )
                    SettingsGroupDivider()
                    SettingNavRow(
                        title = stringResource(R.string.compose_settings_privacy),
                        subtitle = stringResource(R.string.compose_settings_privacy_subtitle),
                        leadingIcon = Icons.Rounded.PrivacyTip,
                        onClick = onOpenPrivacyPolicy
                    )
                }
            }
        }
    }
}
