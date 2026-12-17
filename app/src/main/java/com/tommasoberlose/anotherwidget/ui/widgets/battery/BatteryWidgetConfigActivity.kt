package com.tommasoberlose.anotherwidget.ui.widgets.battery

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.battery.BatteryDeviceSnapshot
import com.tommasoberlose.anotherwidget.core.battery.BatteryReconcileWorker
import com.tommasoberlose.anotherwidget.core.battery.BatteryRepository
import com.tommasoberlose.anotherwidget.core.battery.BatteryWidgetCoordinator
import com.tommasoberlose.anotherwidget.core.battery.UnifiedBatterySnapshot
import com.tommasoberlose.anotherwidget.ui.compose.components.SegmentedChoiceRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupCard
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupDivider
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBanner
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBannerSeverity
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTheme
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTokens

/**
 * Minimalist standalone Material 3 Expressive configuration Activity for `BatteryWidget`.
 * Allows optional `BLUETOOTH_CONNECT` permission grant, Bluetooth device visibility toggles,
 * and Dynamic Color accent hierarchy selection without touching legacy `Preferences.kt`.
 */
class BatteryWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val manager = AppWidgetManager.getInstance(this)
        val provider = if (appWidgetId > 0) manager.getAppWidgetInfo(appWidgetId)?.provider else null
        val isValidProvider = intent?.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE &&
            appWidgetId > 0 &&
            provider != null &&
            provider.packageName == packageName &&
            provider.className == BatteryWidget::class.java.name

        if (!isValidProvider) {
            finish()
            return
        }

        setResult(
            Activity.RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )

        val initialConfig = BatteryWidgetPrefs.load(this, appWidgetId)
        val initialSnapshot = BatteryRepository.latestSnapshotOrNull() ?: BatteryRepository.readFast(this)

        setContent {
            AnotherWidgetTheme {
                BatteryWidgetConfigScreen(
                    initialConfig = initialConfig,
                    initialSnapshot = initialSnapshot,
                    onCancel = { finish() },
                    onSave = { config ->
                        BatteryWidgetPrefs.save(this, appWidgetId, config)
                        BatteryWidgetCoordinator.ensureActive(this)
                        val rendered = BatteryWidget.updateSingleWidget(this, appWidgetId)
                        BatteryReconcileWorker.enqueueImmediate(
                            context = this,
                            allowBle = config.showBluetoothDevices,
                            reason = "config_saved"
                        )
                        if (rendered) {
                            setResult(
                                Activity.RESULT_OK,
                                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            )
                            finish()
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatteryWidgetConfigScreen(
    initialConfig: BatteryWidgetConfig,
    initialSnapshot: UnifiedBatterySnapshot,
    onCancel: () -> Unit,
    onSave: (BatteryWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var showBluetooth by remember { mutableStateOf(initialConfig.showBluetoothDevices) }
    var showUnknown by remember { mutableStateOf(initialConfig.showUnknownBatteryDevices) }
    var accentStyle by remember { mutableStateOf(initialConfig.accentStyle) }
    var layoutStyle by remember { mutableStateOf(initialConfig.layoutStyle) }
    var snapshot by remember { mutableStateOf(initialSnapshot) }
    var hasBluetoothPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    LaunchedEffect(hasBluetoothPermission) {
        val (fresh, _) = BatteryRepository.refresh(context, allowBoundedBleFallback = false)
        snapshot = fresh
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasBluetoothPermission = granted
        snapshot = BatteryRepository.readFast(context)
    }

    val previewDevices = snapshot.displayDevices(
        includeBluetooth = showBluetooth,
        includeUnknownBattery = showUnknown
    ).take(4)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.m3_battery_config_title)) },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.m3_battery_config_cancel)
                        )
                    }
                }
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = {
                        onSave(
                            BatteryWidgetConfig(
                                showBluetoothDevices = showBluetooth,
                                showUnknownBatteryDevices = showUnknown,
                                accentStyle = accentStyle,
                                layoutStyle = layoutStyle
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.m3_widget_config_apply))
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(AnotherWidgetTokens.SectionSpacing)
        ) {
            // Live Pixel-style progress-bar preview
            item {
                BatteryWidgetLivePreviewCard(
                    devices = previewDevices,
                    accentStyle = accentStyle,
                    layoutStyle = layoutStyle
                )
            }

            // Optional Bluetooth permission banner
            if (showBluetooth && !hasBluetoothPermission) {
                item {
                    StatusBanner(
                        title = stringResource(R.string.m3_battery_bt_permission_title),
                        message = stringResource(R.string.m3_battery_bt_permission_body),
                        severity = StatusBannerSeverity.INFO,
                        primaryActionLabel = stringResource(R.string.m3_battery_bt_permission_grant),
                        onPrimaryAction = {
                            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    )
                }
            }

            // Display & Bluetooth toggles
            item {
                SettingsGroupCard(title = stringResource(R.string.m3_battery_config_section_devices)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.m3_battery_config_show_bt_title),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = stringResource(R.string.m3_battery_config_show_bt_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = showBluetooth,
                            onCheckedChange = { showBluetooth = it }
                        )
                    }

                    if (showBluetooth) {
                        SettingsGroupDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.m3_battery_config_show_unknown_title),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = stringResource(R.string.m3_battery_config_show_unknown_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = showUnknown,
                                onCheckedChange = { showUnknown = it }
                            )
                        }
                    }
                }
            }

            // Layout Style (Auto / Type A Grid / Type B List)
            item {
                SettingsGroupCard(title = stringResource(R.string.m3_battery_config_section_layout)) {
                    SegmentedChoiceRow(
                        title = stringResource(R.string.m3_battery_config_layout_title),
                        options = listOf(
                            BatteryLayoutStyle.AUTO to stringResource(R.string.m3_battery_layout_auto),
                            BatteryLayoutStyle.TYPE_A_GRID to stringResource(R.string.m3_battery_layout_type_a),
                            BatteryLayoutStyle.TYPE_B_LIST to stringResource(R.string.m3_battery_layout_type_b)
                        ),
                        selected = layoutStyle,
                        onSelect = { layoutStyle = it }
                    )
                }
            }

            // Dynamic Color Accent Hierarchy
            item {
                SettingsGroupCard(title = stringResource(R.string.m3_battery_config_section_color)) {
                    SegmentedChoiceRow(
                        title = stringResource(R.string.m3_battery_config_section_color),
                        options = listOf(
                            BatteryAccentStyle.PIXEL_DEFAULT to stringResource(R.string.m3_battery_accent_pixel),
                            BatteryAccentStyle.TERTIARY_ACCESSORIES to stringResource(R.string.m3_battery_accent_tertiary),
                            BatteryAccentStyle.UNIFORM_PRIMARY to stringResource(R.string.m3_battery_accent_uniform)
                        ),
                        selected = accentStyle,
                        onSelect = { accentStyle = it }
                    )
                }
            }

            // Privacy & local-only disclosure
            item {
                Text(
                    text = stringResource(R.string.m3_battery_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun BatteryWidgetLivePreviewCard(
    devices: List<BatteryDeviceSnapshot>,
    accentStyle: BatteryAccentStyle,
    layoutStyle: BatteryLayoutStyle
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        if (layoutStyle == BatteryLayoutStyle.TYPE_A_GRID && devices.size >= 2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BatteryPreviewTile(
                    device = devices[0],
                    accentStyle = accentStyle,
                    heightDp = 76,
                    verticalLayout = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    devices.drop(1).take(2).forEach { dev ->
                        BatteryPreviewTile(
                            device = dev,
                            accentStyle = accentStyle,
                            heightDp = 64,
                            verticalLayout = true,
                            showName = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                devices.forEach { device ->
                    BatteryPreviewTile(
                        device = device,
                        accentStyle = accentStyle,
                        heightDp = 48,
                        verticalLayout = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun BatteryPreviewTile(
    device: BatteryDeviceSnapshot,
    accentStyle: BatteryAccentStyle,
    heightDp: Int,
    verticalLayout: Boolean,
    showName: Boolean = true,
    modifier: Modifier = Modifier
) {
    val fraction = (device.batteryLevel ?: 0).coerceIn(0, 100) / 100f
    val fillColor = when {
        device.isLowBattery -> MaterialTheme.colorScheme.errorContainer
        device.isLocalPhone || accentStyle == BatteryAccentStyle.UNIFORM_PRIMARY ->
            MaterialTheme.colorScheme.primaryContainer
        accentStyle == BatteryAccentStyle.TERTIARY_ACCESSORIES ->
            MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val onFillColor = when {
        device.batteryLevel == null -> MaterialTheme.colorScheme.onSurface
        device.isLowBattery -> MaterialTheme.colorScheme.onErrorContainer
        device.isLocalPhone || accentStyle == BatteryAccentStyle.UNIFORM_PRIMARY ->
            MaterialTheme.colorScheme.onPrimaryContainer
        accentStyle == BatteryAccentStyle.TERTIARY_ACCESSORIES ->
            MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Box(
        modifier = modifier
            .height(heightDp.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(fillColor)
        )
        if (verticalLayout) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(BatteryWidget.iconForDeviceType(device.deviceType)),
                        contentDescription = null,
                        tint = onFillColor,
                        modifier = Modifier.size(17.dp)
                    )
                    if (device.isCharging == true || device.isPowerSaveMode) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(
                                if (device.isCharging == true) R.drawable.ic_m3_bat_bolt
                                else R.drawable.ic_m3_bat_saver
                            ),
                            contentDescription = null,
                            tint = onFillColor,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Text(
                    text = device.batteryLevel?.let { "$it%" }
                        ?: stringResource(R.string.m3_battery_unknown_short),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = onFillColor
                )
                if (showName) {
                    Text(
                        text = device.displayName.ifBlank { stringResource(R.string.m3_battery_this_device) },
                        style = MaterialTheme.typography.labelSmall,
                        color = onFillColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(BatteryWidget.iconForDeviceType(device.deviceType)),
                    contentDescription = null,
                    tint = onFillColor,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = device.displayName.ifBlank { stringResource(R.string.m3_battery_this_device) },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = onFillColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (device.isCharging == true || device.isPowerSaveMode) {
                    Icon(
                        painter = painterResource(
                            if (device.isCharging == true) R.drawable.ic_m3_bat_bolt
                            else R.drawable.ic_m3_bat_saver
                        ),
                        contentDescription = null,
                        tint = onFillColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = device.batteryLevel?.let { "$it%" }
                        ?: stringResource(R.string.m3_battery_unknown_short),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = onFillColor
                )
            }
        }
    }
}
