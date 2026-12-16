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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
 * widget preview and optional session-size badge.
 */
@Composable
fun WidgetPreviewCard(
    badgeText: String? = null,
    modifier: Modifier = Modifier,
    previewContentDescription: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                if (!previewContentDescription.isNullOrBlank()) {
                    contentDescription = previewContentDescription
                }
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

@Composable
private fun LeadingIconBadge(
    icon: ImageVector,
    enabled: Boolean
) {
    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val iconTint = if (enabled) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.size(40.dp),
        shape = RoundedCornerShape(12.dp),
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Split-target or single-target switch row:
 * - When [onRowClick] is provided: tapping the leading icon + text area navigates to details,
 *   while the trailing [Switch] is an independent `>= 48dp` focusable toggle target.
 * - When [onRowClick] is null: the entire row is a single [toggleable] target with a passive [Switch].
 */
@Composable
fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    switchContentDescription: String? = null,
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
        Row(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onRowClick != null) {
                        Modifier
                            .defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = enabled, role = Role.Button, onClick = onRowClick)
                            .padding(vertical = 4.dp)
                    } else {
                        Modifier.padding(vertical = 4.dp)
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                LeadingIconBadge(icon = leadingIcon, enabled = enabled)
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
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
                    Modifier.semantics {
                        contentDescription = switchContentDescription ?: title
                    }
                } else {
                    Modifier
                }
            )
        }
    }
}

/**
 * Standard navigation or value-picker row (`>= 56dp` height, M3 leading icon container + chevron).
 */
@Composable
fun SettingNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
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
        if (leadingIcon != null) {
            LeadingIconBadge(icon = leadingIcon, enabled = enabled)
            Spacer(modifier = Modifier.width(12.dp))
        }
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
            Spacer(modifier = Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Discrete stepper + direct numeric text input row using real [FilledTonalIconButton]s
 * (`Icons.Rounded.Remove` / `Icons.Rounded.Add`, `>= 48dp` touch targets).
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
    unitSuffix: String = "sp",
    decreaseContentDescription: String? = null,
    increaseContentDescription: String? = null,
    inputContentDescription: String? = null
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
            FilledTonalIconButton(
                onClick = {
                    val next = (value - step).coerceIn(minValue, maxValue)
                    onValueChange(next)
                },
                enabled = value > minValue,
                modifier = Modifier.sizeIn(
                    minWidth = AnotherWidgetTokens.MinTouchTarget,
                    minHeight = AnotherWidgetTokens.MinTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = decreaseContentDescription
                )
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
                    .semantics {
                        contentDescription = inputContentDescription ?: title
                    }
            )

            FilledTonalIconButton(
                onClick = {
                    val next = (value + step).coerceIn(minValue, maxValue)
                    onValueChange(next)
                },
                enabled = value < maxValue,
                modifier = Modifier.sizeIn(
                    minWidth = AnotherWidgetTokens.MinTouchTarget,
                    minHeight = AnotherWidgetTokens.MinTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = increaseContentDescription
                )
            }
        }
    }
}

/**
 * Short single-choice selector using adaptive [FlowRow] wrapping so narrow screens and
 * 200% font scale never crush or clip option labels.
 */
@OptIn(ExperimentalLayoutApi::class)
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
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (optionValue, label) ->
                FilterChip(
                    selected = optionValue == selected,
                    onClick = { onSelect(optionValue) },
                    label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                )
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
 * Inline status/permission/error banner with automatic Material 3 severity icon and real
 * [FilledTonalButton] / [OutlinedButton] actions.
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
    val severityIcon = when (severity) {
        StatusBannerSeverity.ERROR -> Icons.Rounded.ErrorOutline
        StatusBannerSeverity.WARNING -> Icons.Rounded.WarningAmber
        StatusBannerSeverity.INFO -> Icons.Rounded.Info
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
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = severityIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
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
                }
            }
            if (!primaryActionLabel.isNullOrBlank() || !secondaryActionLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                        OutlinedButton(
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
