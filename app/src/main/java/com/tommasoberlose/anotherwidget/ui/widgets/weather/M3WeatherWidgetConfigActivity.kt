package com.tommasoberlose.anotherwidget.ui.widgets.weather

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.toPath
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.location.LocationDisplayPrecision
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyStore
import com.tommasoberlose.anotherwidget.network.repository.QWeatherAuth
import com.tommasoberlose.anotherwidget.ui.activities.MainActivity
import com.tommasoberlose.anotherwidget.ui.compose.components.SegmentedChoiceRow
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupCard
import com.tommasoberlose.anotherwidget.ui.compose.components.SettingsGroupDivider
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBanner
import com.tommasoberlose.anotherwidget.ui.compose.components.StatusBannerSeverity
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTheme
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTokens
import kotlin.math.min

/**
 * Minimalist standalone Material 3 Expressive configuration Activity for the three
 * independent weather widgets (`reconfigurable|configuration_optional`).
 *
 * Allows per-widget customization of Dynamic Color role, Expressive silhouette (Expressive),
 * and independent display location precision (Extended) without touching legacy widget settings.
 */
class M3WeatherWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var widgetKind: M3WeatherWidgetKind = M3WeatherWidgetKind.EXPRESSIVE

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val manager = AppWidgetManager.getInstance(this)
        val provider = if (appWidgetId > 0) manager.getAppWidgetInfo(appWidgetId)?.provider else null
        val resolvedKind = if (provider != null && provider.packageName == packageName) {
            BaseM3WeatherWidgetProvider.kindForProviderClassName(provider.className)
        } else {
            null
        }

        if (intent?.action != AppWidgetManager.ACTION_APPWIDGET_CONFIGURE ||
            appWidgetId <= 0 ||
            resolvedKind == null
        ) {
            finish()
            return
        }

        setResult(
            Activity.RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )

        widgetKind = resolvedKind

        val initialConfig = M3WeatherWidgetPrefs.load(this, appWidgetId, widgetKind)
        val globalDisplayPrecision = LocationPrivacyStore.getDisplayPrecision(this)
        val initialModel = M3WeatherSnapshotBuilder.build(this, initialConfig.displayPrecisionOverride)
        val qWeatherConfigured = QWeatherAuth.isConfigured()

        setContent {
            AnotherWidgetTheme {
                M3WeatherConfigScreen(
                    kind = widgetKind,
                    initialConfig = initialConfig,
                    globalDisplayPrecision = globalDisplayPrecision,
                    previewModel = initialModel,
                    qWeatherConfigured = qWeatherConfigured,
                    onBack = { finish() },
                    onOpenWeatherSettings = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                        )
                    },
                    onSave = { updated ->
                        M3WeatherWidgetPrefs.save(this, updated)
                        val rendered = BaseM3WeatherWidgetProvider.renderInstance(this, manager, appWidgetId, widgetKind)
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
private fun M3WeatherConfigScreen(
    kind: M3WeatherWidgetKind,
    initialConfig: M3WidgetInstanceConfig,
    globalDisplayPrecision: LocationDisplayPrecision,
    previewModel: M3WeatherRenderModel,
    qWeatherConfigured: Boolean,
    onBack: () -> Unit,
    onOpenWeatherSettings: () -> Unit,
    onSave: (M3WidgetInstanceConfig) -> Unit
) {
    var selectedShape by remember { mutableStateOf(initialConfig.shape) }
    var selectedColorRole by remember { mutableStateOf(initialConfig.colorRole) }
    var selectedDisplayPrecision by remember {
        mutableStateOf(initialConfig.displayPrecisionOverride ?: globalDisplayPrecision)
    }

    val titleRes = when (kind) {
        M3WeatherWidgetKind.EXPRESSIVE -> R.string.m3_widget_expressive_label
        M3WeatherWidgetKind.COMPACT -> R.string.m3_widget_compact_label
        M3WeatherWidgetKind.EXTENDED -> R.string.m3_widget_extended_label
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(titleRes)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.compose_nav_back)
                        )
                    }
                }
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        onSave(
                            initialConfig.copy(
                                shape = selectedShape,
                                colorRole = selectedColorRole,
                                displayPrecisionOverride = if (kind == M3WeatherWidgetKind.EXTENDED) {
                                    selectedDisplayPrecision
                                } else {
                                    null
                                }
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.m3_widget_config_apply))
                }
            }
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
                M3WidgetLivePreviewCard(
                    kind = kind,
                    shape = selectedShape,
                    colorRole = selectedColorRole,
                    model = previewModel
                )
            }

            if (!qWeatherConfigured) {
                item {
                    StatusBanner(
                        title = stringResource(R.string.m3_weather_setup_required),
                        message = stringResource(R.string.m3_widget_config_setup_hint),
                        severity = StatusBannerSeverity.WARNING,
                        primaryActionLabel = stringResource(R.string.m3_widget_config_open_weather),
                        onPrimaryAction = onOpenWeatherSettings
                    )
                }
            }

            item {
                SettingsGroupCard(title = stringResource(R.string.m3_widget_config_style_group)) {
                    SegmentedChoiceRow(
                        title = stringResource(R.string.m3_widget_config_color_role),
                        options = listOf(
                            M3ColorRole.PRIMARY to stringResource(R.string.m3_widget_color_primary),
                            M3ColorRole.SECONDARY to stringResource(R.string.m3_widget_color_secondary),
                            M3ColorRole.SURFACE to stringResource(R.string.m3_widget_color_surface)
                        ),
                        selected = selectedColorRole,
                        onSelect = { selectedColorRole = it }
                    )

                    if (kind == M3WeatherWidgetKind.EXPRESSIVE) {
                        SettingsGroupDivider()
                        SegmentedChoiceRow(
                            title = stringResource(R.string.m3_widget_config_shape),
                            options = listOf(
                                ExpressiveShape.SCALLOP to stringResource(R.string.m3_widget_shape_scallop),
                                ExpressiveShape.COOKIE to stringResource(R.string.m3_widget_shape_cookie),
                                ExpressiveShape.CLOVER to stringResource(R.string.m3_widget_shape_clover),
                                ExpressiveShape.PILL to stringResource(R.string.m3_widget_shape_pill)
                            ),
                            selected = selectedShape,
                            onSelect = { selectedShape = it }
                        )
                    }

                    if (kind == M3WeatherWidgetKind.EXTENDED) {
                        SettingsGroupDivider()
                        SegmentedChoiceRow(
                            title = stringResource(R.string.m3_privacy_display_precision_title),
                            options = listOf(
                                LocationDisplayPrecision.CITY to stringResource(R.string.m3_privacy_display_city),
                                LocationDisplayPrecision.APPROXIMATE to stringResource(R.string.m3_privacy_display_approximate),
                                LocationDisplayPrecision.PRECISE to stringResource(R.string.m3_privacy_display_precise)
                            ),
                            selected = selectedDisplayPrecision,
                            onSelect = { selectedDisplayPrecision = it }
                        )
                        Text(
                            text = stringResource(R.string.m3_privacy_display_decoupled_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onOpenWeatherSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AnotherWidgetTokens.MinTouchTarget)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.m3_widget_config_open_weather))
                }
            }
        }
    }
}

@Composable
private fun M3WidgetLivePreviewCard(
    kind: M3WeatherWidgetKind,
    shape: ExpressiveShape,
    colorRole: M3ColorRole,
    model: M3WeatherRenderModel
) {
    val containerColor: Color
    val contentColor: Color
    val secondaryColor: Color
    when (colorRole) {
        M3ColorRole.PRIMARY -> {
            containerColor = MaterialTheme.colorScheme.primaryContainer
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            secondaryColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
        }
        M3ColorRole.SECONDARY -> {
            containerColor = MaterialTheme.colorScheme.secondaryContainer
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            secondaryColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
        }
        M3ColorRole.SURFACE -> {
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            contentColor = MaterialTheme.colorScheme.onSurface
            secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    val sampleTemp = if (model.isAvailable) model.currentTempText else "22°"
    val sampleCond = if (model.isAvailable) model.conditionLabel else stringResource(R.string.m3_weather_cond_partly_cloudy)
    val sampleCity = model.locationLabel ?: stringResource(R.string.m3_weather_preview_city)
    val sampleHL = if (model.highTempText != null && model.lowTempText != null) {
        stringResource(R.string.m3_weather_high_low_format, model.highTempText, model.lowTempText)
    } else {
        "26° / 18°"
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            when (kind) {
                M3WeatherWidgetKind.EXPRESSIVE -> {
                    Box(
                        modifier = Modifier.size(148.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (shape == ExpressiveShape.PILL) {
                                val r = min(size.width, size.height) * 0.44f
                                drawRoundRect(color = containerColor, cornerRadius = CornerRadius(r, r))
                            } else {
                                val polygon = M3ExpressiveShapeRenderer.buildPolygon(shape)
                                val androidPath = android.graphics.Path()
                                polygon.toPath(androidPath)
                                val matrix = android.graphics.Matrix()
                                if (shape == ExpressiveShape.CLOVER) {
                                    matrix.postRotate(45f)
                                }
                                androidPath.transform(matrix)
                                val bounds = android.graphics.RectF()
                                androidPath.computeBounds(bounds, true)
                                val scale = min(size.width * 0.92f / bounds.width(), size.height * 0.92f / bounds.height())
                                val fit = android.graphics.Matrix().apply {
                                    postTranslate(-bounds.centerX(), -bounds.centerY())
                                    postScale(scale, scale)
                                    postTranslate(size.width / 2f, size.height / 2f)
                                }
                                androidPath.transform(fit)
                                drawPath(path = androidPath.asComposePath(), color = containerColor)
                            }
                        }
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WbSunny,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = sampleTemp,
                                color = contentColor,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                M3WeatherWidgetKind.COMPACT -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .clip(RoundedCornerShape(28.dp))
                            .background(containerColor)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = sampleTemp,
                            color = contentColor,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sampleCond,
                                color = contentColor,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                            Text(
                                text = sampleHL,
                                color = secondaryColor,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1
                            )
                        }
                    }
                }

                M3WeatherWidgetKind.EXTENDED -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(containerColor)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WbSunny,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = sampleTemp,
                                color = contentColor,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sampleCity,
                                    color = contentColor,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1
                                )
                                Text(
                                    text = sampleCond,
                                    color = secondaryColor,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = sampleHL,
                                color = secondaryColor,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            listOf("14:00" to "23°", "15:00" to "25°", "16:00" to "24°", "17:00" to "21°")
                                .forEach { (time, t) ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(t, color = contentColor, style = MaterialTheme.typography.labelMedium)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Icon(
                                            Icons.Rounded.WbSunny,
                                            contentDescription = null,
                                            tint = contentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(time, color = secondaryColor, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                        }
                    }
                }
            }
        }
    }
}
