package com.tommasoberlose.anotherwidget.ui.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTokens

/**
 * Elevated preview container (`surfaceContainerHigh`, 24dp corners) hosting the live read-only
 * widget preview and optional session-size badge ("4x1 / 5x1 · Changes apply to all sizes").
 */
@Composable
fun WidgetPreviewCard(
    badgeText: String? = null,
    modifier: Modifier = Modifier,
    previewContentDescription: String = "Widget live preview",
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = previewContentDescription
            },
        shape = RoundedCornerShape(AnotherWidgetTokens.PreviewCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AnotherWidgetTokens.HorizontalPadding)
        ) {
            if (!badgeText.isNullOrBlank()) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            content()
        }
    }
}

/**
 * Grouped settings container (`surfaceContainerLow`, 16dp outer corners) avoiding per-row cards.
 */
@Composable
fun SettingsGroupCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 8.dp)
                    .semantics { heading() }
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(AnotherWidgetTokens.GroupCornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

/**
 * Subtle divider between rows inside a [SettingsGroupCard].
 */
@Composable
fun SettingsGroupDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = AnotherWidgetTokens.HorizontalPadding),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

/**
 * Split-target row: tapping the text area navigates to details ([onRowClick]) while the trailing
 * [Switch] is an independent `>= 48dp` focusable toggle target ([onCheckedChange]).
 * When [onRowClick] is null, tapping the entire row toggles the switch.
 */
@Composable
fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    onRowClick: (() -> Unit)? = null
) {
    val rowModifier = if (onRowClick != null) {
        modifier.fillMaxWidth()
    } else {
        modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
    }

    Row(
        modifier = rowModifier
            .defaultMinSize(minHeight = AnotherWidgetTokens.MinRowHeight)
            .padding(horizontal = AnotherWidgetTokens.HorizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onRowClick != null) {
                        Modifier
                            .defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = enabled, role = Role.Button, onClick = onRowClick)
                            .padding(vertical = 4.dp)
                    } else {
                        Modifier.padding(vertical = 4.dp)
                    }
                ),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (onRowClick != null) {
            Spacer(modifier = Modifier.width(8.dp))
            VerticalDivider(
                modifier = Modifier.height(28.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else {
            Spacer(modifier = Modifier.width(12.dp))
        }

        Box(
            modifier = Modifier.sizeIn(
                minWidth = AnotherWidgetTokens.MinTouchTarget,
                minHeight = AnotherWidgetTokens.MinTouchTarget
            ),
            contentAlignment = Alignment.Center
        ) {
            Switch(
                checked = checked,
                onCheckedChange = if (onRowClick != null) onCheckedChange else null,
                enabled = enabled,
                modifier = if (onRowClick != null) {
                    Modifier.semantics { contentDescription = "$title switch" }
                } else {
                    Modifier
                }
            )
        }
    }
}

/**
 * Standard navigation or value-picker row (`>= 56dp` height, 200% font-scale friendly).
 */
@Composable
fun SettingNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingText: String? = null,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AnotherWidgetTokens.MinRowHeight)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = AnotherWidgetTokens.HorizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = "›",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Discrete stepper + direct numeric text input row for typography/clock sizes (per 05-ui-design-proposal).
 */
@Composable
fun SizeStepperRow(
    title: String,
    value: Float,
    minValue: Float,
    maxValue: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    step: Float = 1f,
    unitSuffix: String = "sp"
) {
    var inputText by remember(value) { mutableStateOf(value.toInt().toString()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AnotherWidgetTokens.HorizontalPadding, vertical = 12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    val next = (value - step).coerceIn(minValue, maxValue)
                    onValueChange(next)
                },
                enabled = value > minValue,
                modifier = Modifier
                    .sizeIn(
                        minWidth = AnotherWidgetTokens.MinTouchTarget,
                        minHeight = AnotherWidgetTokens.MinTouchTarget
                    )
                    .semantics { contentDescription = "Decrease $title" },
                contentPadding = ButtonDefaults.TextButtonContentPadding
            ) {
                Text("−", style = MaterialTheme.typography.titleLarge)
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }
                    inputText = filtered
                    filtered.toFloatOrNull()?.let { parsed ->
                        if (parsed in minValue..maxValue) {
                            onValueChange(parsed)
                        }
                    }
                },
                singleLine = true,
                suffix = { Text(unitSuffix) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "$title value in $unitSuffix" }
            )

            FilledTonalButton(
                onClick = {
                    val next = (value + step).coerceIn(minValue, maxValue)
                    onValueChange(next)
                },
                enabled = value < maxValue,
                modifier = Modifier
                    .sizeIn(
                        minWidth = AnotherWidgetTokens.MinTouchTarget,
                        minHeight = AnotherWidgetTokens.MinTouchTarget
                    )
                    .semantics { contentDescription = "Increase $title" },
                contentPadding = ButtonDefaults.TextButtonContentPadding
            ) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/**
 * Short single-choice segmented selector (e.g., °C/°F, Off/Normal/Strong shadow, Left/Center/Right).
 */
@Composable
fun <T> SegmentedChoiceRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AnotherWidgetTokens.HorizontalPadding, vertical = 12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (optionValue, label) ->
                SegmentedButton(
                    selected = optionValue == selected,
                    onClick = { onSelect(optionValue) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                ) {
                    Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

enum class StatusBannerSeverity {
    INFO,
    WARNING,
    ERROR
}

/**
 * Inline status/permission/error banner using Material 3 container roles (`errorContainer` for errors,
 * `secondaryContainer` for info/warnings) with optional primary & secondary action buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusBanner(
    title: String,
    message: String,
    severity: StatusBannerSeverity = StatusBannerSeverity.INFO,
    modifier: Modifier = Modifier,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    val containerColor = when (severity) {
        StatusBannerSeverity.ERROR -> MaterialTheme.colorScheme.errorContainer
        StatusBannerSeverity.WARNING -> MaterialTheme.colorScheme.tertiaryContainer
        StatusBannerSeverity.INFO -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when (severity) {
        StatusBannerSeverity.ERROR -> MaterialTheme.colorScheme.onErrorContainer
        StatusBannerSeverity.WARNING -> MaterialTheme.colorScheme.onTertiaryContainer
        StatusBannerSeverity.INFO -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    val bannerSemantics = when (severity) {
        StatusBannerSeverity.ERROR -> Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
        StatusBannerSeverity.WARNING -> Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        StatusBannerSeverity.INFO -> Modifier
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(bannerSemantics),
        shape = RoundedCornerShape(AnotherWidgetTokens.GroupCornerRadius),
        color = containerColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AnotherWidgetTokens.HorizontalPadding)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor
            )
            if (message.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor
                )
            }
            if (!primaryActionLabel.isNullOrBlank() || !secondaryActionLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!primaryActionLabel.isNullOrBlank() && onPrimaryAction != null) {
                        FilledTonalButton(
                            onClick = onPrimaryAction,
                            modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                        ) {
                            Text(primaryActionLabel)
                        }
                    }
                    if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
                        TextButton(
                            onClick = onSecondaryAction,
                            modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                        ) {
                            Text(secondaryActionLabel, color = contentColor)
                        }
                    }
                }
            }
        }
    }
}
