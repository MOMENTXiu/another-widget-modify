package com.tommasoberlose.anotherwidget.services

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.IBinder
import androidx.core.app.*
import androidx.core.content.ContextCompat
import com.chibatching.kotpref.Kotpref
import com.haroldadmin.cnradapter.NetworkResponse
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyEngine
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyLevel
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyStore
import com.tommasoberlose.anotherwidget.core.location.LocationWorkPolicy
import com.tommasoberlose.anotherwidget.core.location.WeatherQueryLocation
import com.tommasoberlose.anotherwidget.core.scheduling.LocationCheckWorker
import com.tommasoberlose.anotherwidget.core.scheduling.WeatherRefreshWorker
import com.tommasoberlose.anotherwidget.core.weather.WeatherRefreshController
import com.tommasoberlose.anotherwidget.core.weather.WeatherWidgetConsumerRegistry
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.helpers.IntentHelper
import com.tommasoberlose.anotherwidget.helpers.LocationCandidate
import com.tommasoberlose.anotherwidget.helpers.LocationChangePolicy
import com.tommasoberlose.anotherwidget.helpers.LocationCandidates
import com.tommasoberlose.anotherwidget.helpers.LocationHelper
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import com.tommasoberlose.anotherwidget.helpers.WeatherRegionStore
import com.tommasoberlose.anotherwidget.network.WeatherNetworkApi
import com.tommasoberlose.anotherwidget.network.repository.QWeatherRepository
import com.tommasoberlose.anotherwidget.ui.activities.MainActivity
import com.tommasoberlose.anotherwidget.ui.fragments.MainFragment
import com.tommasoberlose.anotherwidget.utils.checkGrantedPermission
import kotlinx.coroutines.*
import org.greenrobot.eventbus.EventBus
import kotlin.coroutines.resume

/**
 * Location check executor. Background callers now route through [LocationCheckWorker] via
 * [performLocationCheck] to avoid target-37 background FGS restrictions; the legacy [Service]
 * wrapper delegates to the same structured coroutine implementation without `GlobalScope`.
 */
class LocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onCreate() {
        super.onCreate()
        DebugLogger.d("LocationService", "onCreate")
        startForeground(LOCATION_ACCESS_NOTIFICATION_ID, getLocationAccessNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val flowId = intent?.getStringExtra(IntentHelper.FLOW_ID_EXTRA) ?: DebugLog.newFlowId()
        val trigger = intent?.getStringExtra(TRIGGER_EXTRA) ?: TRIGGER_SCHEDULED
        DebugLogger.d("LocationService", "onStartCommand trigger=$trigger flow=$flowId startId=$startId")
        startForeground(LOCATION_ACCESS_NOTIFICATION_ID, getLocationAccessNotification())
        job?.cancel()
        job = serviceScope.launch {
            try {
                performLocationCheck(applicationContext, trigger, flowId)
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                DebugLogger.e("LocalLocationChange", "flow failed reason=exception flow=$flowId", ex)
            } finally {
                withContext(Dispatchers.Main) { stopSelf() }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        DebugLogger.d("LocationService", "onDestroy")
        serviceScope.cancel()
        job = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun getLocationAccessNotification(): Notification {
        with(NotificationManagerCompat.from(this)) {
            createNotificationChannel(
                NotificationChannel(
                    getString(R.string.location_access_notification_channel_id),
                    getString(R.string.location_access_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.location_access_notification_channel_description)
                }
            )

            val builder = NotificationCompat.Builder(this@LocationService, getString(R.string.location_access_notification_channel_id))
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle(getString(R.string.location_access_notification_title))
                .setOngoing(true)
                .setColor(ContextCompat.getColor(this@LocationService, R.color.colorAccent))

            builder.setContentIntent(
                PendingIntent.getActivity(
                    this@LocationService,
                    0,
                    Intent(this@LocationService, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            return builder.build()
        }
    }

    companion object {
        const val LOCATION_ACCESS_NOTIFICATION_ID = 28465
        const val TRIGGER_EXTRA = "location_trigger"
        const val TRIGGER_SCHEDULED = "scheduled_location_check"
        const val TRIGGER_MANUAL_REFRESH = "manual_refresh"

        /**
         * Target-37-safe entry point: bypasses location entirely in manual mode and uses
         * WorkManager ([LocationCheckWorker]) instead of starting a background FGS.
         */
        @JvmStatic
        fun requestLocationCheck(context: Context, trigger: String, flowId: String) {
            Kotpref.init(context)
            if (!WeatherWidgetConsumerRegistry.isWeatherActive(context)) {
                DebugLogger.d("LocationService", "skip reason=weather_disabled trigger=$trigger flow=$flowId")
                return
            }
            if (LocationWorkPolicy.shouldBypassLocationService(Preferences.customLocationAdd)) {
                LocationCheckWorker.cancel(context)
                DebugLogger.d("LocationService", "bypass reason=manual_location trigger=$trigger flow=$flowId")
                if (trigger == TRIGGER_MANUAL_REFRESH) {
                    WeatherRefreshWorker.enqueueOneTime(context, trigger = "manual_refresh", flowId = flowId)
                }
                return
            }
            DebugLogger.d("LocationService", "enqueue LocationCheckWorker trigger=$trigger flow=$flowId")
            LocationCheckWorker.enqueueOneTime(context, trigger = trigger, flowId = flowId)
        }

        suspend fun performLocationCheck(context: Context, trigger: String, flowId: String) {
            val appContext = context.applicationContext
            Kotpref.init(appContext)
            val isManualRefresh = trigger == TRIGGER_MANUAL_REFRESH
            val capturedGeneration = WeatherRefreshController.currentGeneration(appContext)

            try {
                DebugLogger.d(
                    "LocalLocationChange",
                    "start trigger=$trigger flow=$flowId manual=${Preferences.customLocationAdd != ""} cachedAgeMs=${LocationHelper.ageMs()}"
                )

                if (!WeatherWidgetConsumerRegistry.isWeatherActive(appContext)) {
                    DebugLogger.d("LocalLocationChange", "skip reason=weather_disabled flow=$flowId")
                    return
                }

                if (LocationWorkPolicy.shouldBypassLocationService(Preferences.customLocationAdd)) {
                    DebugLogger.d("LocalLocationChange", "skip reason=manual_location_enabled flow=$flowId")
                    if (isManualRefresh) {
                        WeatherNetworkApi(appContext).updateWeather(flowId, reason = "manual_refresh")
                    }
                    return
                }

                val hasFine = appContext.checkGrantedPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                val hasCoarse = appContext.checkGrantedPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                val approximateOnly = !hasFine && hasCoarse
                DebugLogger.d(
                    "LocationManager",
                    "checkSelfPermission ACCESS_FINE_LOCATION=${if (hasFine) "GRANTED" else "DENIED"} " +
                        "ACCESS_COARSE_LOCATION=${if (hasCoarse) "GRANTED" else "DENIED"} approximateOnly=$approximateOnly flow=$flowId"
                )

                when (LocationWorkPolicy.evaluateBackgroundAccess(hasFine, hasCoarse, LocationHelper.hasCachedLocation())) {
                    LocationWorkPolicy.BackgroundLocationAccess.UNAVAILABLE -> {
                        DebugLogger.w("LocalLocationChange", "failed reason=permission_denied_no_cache flow=$flowId")
                        Preferences.weatherProviderLocationError =
                            appContext.getString(R.string.weather_provider_error_missing_location)
                        return
                    }

                    LocationWorkPolicy.BackgroundLocationAccess.USE_CACHED_COORDINATES_ONLY -> {
                        DebugLogger.d("LocalLocationChange", "degraded_background_access using cached coordinates flow=$flowId")
                        val lat = Preferences.customLocationLat.toDoubleOrNull()
                        val lon = Preferences.customLocationLon.toDoubleOrNull()
                        if (lat != null && lon != null) {
                            processPosition(appContext, lat, lon, "cached_fallback", flowId, isManualRefresh, capturedGeneration)
                        } else {
                            Preferences.weatherProviderLocationError =
                                appContext.getString(R.string.weather_provider_error_missing_location)
                        }
                        return
                    }

                    LocationWorkPolicy.BackgroundLocationAccess.CAN_QUERY_PROVIDER -> Unit
                }

                val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                if (locationManager == null) {
                    DebugLogger.w("LocalLocationChange", "failed reason=no_location_manager flow=$flowId")
                    return
                }

                val decision = if (isManualRefresh) {
                    LocationChangePolicy.Decision.RequestFresh
                } else {
                    val candidates = readLastKnownCandidates(locationManager, flowId, approximateOnly)
                    LocationChangePolicy.decide(
                        manualLocationEnabled = false,
                        manualRefresh = false,
                        candidates = candidates,
                        approximatePermissionOnly = approximateOnly
                    )
                }

                when (decision) {
                    is LocationChangePolicy.Decision.SkipManual -> Unit

                    is LocationChangePolicy.Decision.UseLastKnown -> {
                        DebugLogger.d(
                            "LocalLocationChange",
                            "selected provider=${decision.candidate.provider} source=last_known " +
                                "ageMs=${decision.candidate.ageMs} accuracy=${decision.candidate.accuracy} flow=$flowId"
                        )
                        processPosition(
                            appContext,
                            decision.candidate.latitude,
                            decision.candidate.longitude,
                            "last_known:${decision.candidate.provider}",
                            flowId,
                            isManualRefresh,
                            capturedGeneration
                        )
                    }

                    is LocationChangePolicy.Decision.RequestFresh -> {
                        DebugLogger.d(
                            "LocalLocationChange",
                            "no usable last-known, requesting current network location flow=$flowId"
                        )
                        requestFreshAndProcess(appContext, locationManager, flowId, isManualRefresh, capturedGeneration, approximateOnly)
                    }
                }
            } finally {
                EventBus.getDefault().post(MainFragment.UpdateUiMessageEvent())
            }
        }

        private fun readLastKnownCandidates(
            locationManager: LocationManager,
            flowId: String,
            approximateOnly: Boolean
        ): List<LocationCandidate> {
            val now = System.currentTimeMillis()
            return listOf(LocationManager.NETWORK_PROVIDER, "fused", LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
                .mapNotNull { provider ->
                    val fix = lastKnownLocation(locationManager, provider)
                    if (fix == null) {
                        DebugLogger.d("LocationManager", "lastKnown provider=$provider result=null flow=$flowId")
                        null
                    } else {
                        DebugLogger.d(
                            "LocationManager",
                            "lastKnown provider=$provider accuracy=${fix.accuracy} ageMs=${now - fix.time} flow=$flowId"
                        )
                        LocationCandidate(provider, fix.latitude, fix.longitude, fix.accuracy, now - fix.time)
                    }
                }
                .onEach { candidate ->
                    val accepted = LocationCandidates.usable(candidate, approximateOnly)
                    DebugLogger.d(
                        "LocalLocationChange",
                        "candidate provider=${candidate.provider} accepted=$accepted " +
                            "reason=${if (accepted) "fresh_and_accurate" else LocationCandidates.rejectionReason(candidate, approximateOnly)} flow=$flowId"
                    )
                }
        }

        private suspend fun requestFreshAndProcess(
            context: Context,
            locationManager: LocationManager,
            flowId: String,
            isManualRefresh: Boolean,
            capturedGeneration: Long,
            approximateOnly: Boolean
        ) {
            val fix = withTimeoutOrNull(Constants.LOCATION_FRESH_TIMEOUT_MS) {
                requestCurrentNetworkLocation(context, locationManager, flowId)
            }

            if (fix == null) {
                DebugLogger.w(
                    "LocationManager",
                    "currentLocation timeout timeoutMs=${Constants.LOCATION_FRESH_TIMEOUT_MS} flow=$flowId"
                )
            } else if (!LocationCandidates.freshFixUsable(fix.accuracy, approximateOnly)) {
                DebugLogger.w(
                    "LocationManager",
                    "currentLocation rejected accuracy=${fix.accuracy} approximateOnly=$approximateOnly flow=$flowId"
                )
            } else {
                DebugLogger.d(
                    "LocationManager",
                    "currentLocation callback provider=${fix.provider} accuracy=${fix.accuracy} flow=$flowId"
                )
                processPosition(context, fix.latitude, fix.longitude, "current_network", flowId, isManualRefresh, capturedGeneration)
                return
            }

            if (LocationChangePolicy.afterFreshFailure(LocationHelper.hasCachedLocation())) {
                DebugLogger.d(
                    "LocalLocationChange",
                    "fallback source=stale_cache ageMs=${LocationHelper.ageMs()} flow=$flowId"
                )
                val latitude = Preferences.customLocationLat.toDoubleOrNull()
                val longitude = Preferences.customLocationLon.toDoubleOrNull()
                if (latitude != null && longitude != null) {
                    processPosition(context, latitude, longitude, "stale_cache", flowId, isManualRefresh, capturedGeneration)
                    return
                }
            }

            if (WeatherRefreshController.currentGeneration(context) == capturedGeneration &&
                !LocationWorkPolicy.shouldBypassLocationService(Preferences.customLocationAdd)
            ) {
                DebugLogger.w("LocalLocationChange", "failed reason=location_unavailable flow=$flowId")
                Preferences.weatherProviderLocationError = context.getString(R.string.weather_provider_error_missing_location)
            }
        }

        private suspend fun processPosition(
            context: Context,
            rawLatitude: Double,
            rawLongitude: Double,
            source: String,
            flowId: String,
            isManualRefresh: Boolean,
            capturedGeneration: Long
        ) {
            // Privacy Trust Boundary: quantize raw device coordinates locally BEFORE any persistence,
            // region lookup, or network call. Raw GPS coordinates never leave this method.
            val privacyLevel = LocationPrivacyStore.getPrivacyLevel(context)
            val previousCell = LocationPrivacyStore.getLockedCell(context)
            var queryLocation = LocationPrivacyEngine.quantize(
                rawLatitude = rawLatitude,
                rawLongitude = rawLongitude,
                level = privacyLevel,
                previousCell = previousCell
            )
            if (WeatherRefreshController.currentGeneration(context) != capturedGeneration ||
                LocationWorkPolicy.shouldBypassLocationService(Preferences.customLocationAdd)
            ) {
                return
            }
            LocationPrivacyStore.saveLockedCell(context, LocationPrivacyEngine.toLockedCell(queryLocation))
            DebugLogger.d(
                "LocationPrivacy",
                "quantized level=${privacyLevel.storageKey} source=$source flow=$flowId"
            )

            val stored = WeatherRegionStore.load()
            val existingForecast = WeatherCache.load()
            val originCellId = queryLocation.cellId
            val officialCityCenter = if (privacyLevel == LocationPrivacyLevel.CITY_ONLY && stored != null) {
                LocationPrivacyStore.getOfficialCityCenter(context, stored.id, expectedCellId = originCellId)
            } else {
                null
            }
            val canReuseStoredRegion = stored != null &&
                WeatherRegionStore.isWithinReuseRadius(stored, queryLocation.latitude, queryLocation.longitude) &&
                (privacyLevel != LocationPrivacyLevel.CITY_ONLY || officialCityCenter != null)

            if (canReuseStoredRegion && stored != null) {
                val effectiveLocation = if (privacyLevel == LocationPrivacyLevel.CITY_ONLY && officialCityCenter != null) {
                    LocationPrivacyEngine.cityCenterLocation(stored.id, officialCityCenter.first, officialCityCenter.second)
                } else {
                    queryLocation
                }
                DebugLogger.d(
                    "LocalLocationChange",
                    "region old=${stored.id} new=${stored.id} changed=false resolve=reused level=${privacyLevel.storageKey} flow=$flowId"
                )
                if (!LocationHelper.saveAutoLocationIfUnchanged(
                        context,
                        effectiveLocation.latitude,
                        effectiveLocation.longitude,
                        System.currentTimeMillis(),
                        capturedGeneration,
                        source = source,
                        flowId = flowId
                    )
                ) {
                    return
                }
                val hasValidHourly = existingForecast != null &&
                    WeatherCache.isFresh(existingForecast) &&
                    existingForecast.normalizedRegionCacheKey == effectiveLocation.cacheKey
                val needsDaily = com.tommasoberlose.anotherwidget.core.weather.WeatherWidgetConsumerRegistry.needsDailyForecast(context) &&
                    !com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache.isFresh(
                        com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache.load(context),
                        effectiveLocation.cacheKey
                    )
                if (needsDaily || LocationWorkPolicy.shouldRefreshWeatherOnReuseShortcut(isManualRefresh, hasValidHourly)) {
                    val reason = if (isManualRefresh) "manual_refresh" else "initial_load"
                    DebugLogger.d("LocalWeather", "refresh requested reason=$reason needsDaily=$needsDaily flow=$flowId")
                    WeatherNetworkApi(context).updateWeather(flowId, reason = reason)
                } else {
                    DebugLogger.d("LocalLocationChange", "weather refresh skipped reason=same_region flow=$flowId")
                }
                return
            }

            // Network Trust Boundary: GeoAPI lookup receives ONLY the quantized queryLocation.
            val resolved = resolveRegion(context, queryLocation, flowId)
            val newRegionId = resolved?.id.orEmpty()
            val newRegionName = resolved?.approximateName.orEmpty()
            val newCityLabel = resolved?.cityLabel.orEmpty()
            if (WeatherRefreshController.currentGeneration(context) != capturedGeneration ||
                LocationWorkPolicy.shouldBypassLocationService(Preferences.customLocationAdd)
            ) {
                return
            }
            if (newCityLabel.isNotBlank() || newRegionName.isNotBlank()) {
                LocationPrivacyStore.saveRegionDisplayLabels(context, newCityLabel, newRegionName)
            }

            // City Only mode adopts QWeather's official city center coordinates when GeoAPI succeeds;
            // if GeoAPI fails, invalidate any stale City A anchor/labels and stay on the >=10 km quantized cell (R2-I01).
            if (resolved != null && resolved.cityLat != null && resolved.cityLon != null) {
                LocationPrivacyStore.saveOfficialCityCenter(
                    context = context,
                    regionId = resolved.id,
                    originCellId = originCellId,
                    cityLat = resolved.cityLat,
                    cityLon = resolved.cityLon
                )
                if (privacyLevel == LocationPrivacyLevel.CITY_ONLY) {
                    queryLocation = LocationPrivacyEngine.cityCenterLocation(
                        cityId = resolved.id,
                        cityLatitude = resolved.cityLat,
                        cityLongitude = resolved.cityLon
                    )
                }
            } else if (resolved == null) {
                LocationPrivacyStore.clearOfficialCityCenter(context)
                LocationPrivacyStore.clearDisplayLabels(context)
            }

            val outcome = LocationChangePolicy.compareRegions(stored?.id ?: "", newRegionId)

            if (!LocationHelper.saveAutoLocationIfUnchanged(
                    context,
                    queryLocation.latitude,
                    queryLocation.longitude,
                    System.currentTimeMillis(),
                    capturedGeneration,
                    source = source,
                    flowId = flowId
                )
            ) {
                return
            }

            val hasValidHourlyAfterLookup = existingForecast != null &&
                WeatherCache.isFresh(existingForecast) &&
                existingForecast.normalizedRegionCacheKey == queryLocation.cacheKey
            val needsDailyAfterLookup = com.tommasoberlose.anotherwidget.core.weather.WeatherWidgetConsumerRegistry.needsDailyForecast(context) &&
                !com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache.isFresh(
                    com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache.load(context),
                    queryLocation.cacheKey
                )

            when (outcome) {
                LocationChangePolicy.RegionOutcome.Same -> {
                    DebugLogger.d(
                        "LocalLocationChange",
                        "region old=${stored?.id} new=$newRegionId changed=false resolve=looked_up flow=$flowId"
                    )
                    if (needsDailyAfterLookup || LocationWorkPolicy.shouldRefreshWeatherForRegionOutcome(outcome, isManualRefresh, hasValidHourlyAfterLookup)) {
                        val reason = if (isManualRefresh) "manual_refresh" else "initial_load"
                        DebugLogger.d("LocalWeather", "refresh requested reason=$reason needsDaily=$needsDailyAfterLookup flow=$flowId")
                        WeatherNetworkApi(context).updateWeather(flowId, reason = reason)
                    } else {
                        DebugLogger.d("LocalLocationChange", "weather refresh skipped reason=same_region flow=$flowId")
                    }
                }

                LocationChangePolicy.RegionOutcome.Changed -> {
                    DebugLogger.d(
                        "LocalLocationChange",
                        "region old=${stored?.id} new=$newRegionId changed=true flow=$flowId"
                    )
                    WeatherRegionStore.save(newRegionId, newRegionName, queryLocation.latitude, queryLocation.longitude)
                    val reason = if (isManualRefresh) "manual_refresh" else "location_changed"
                    DebugLogger.d("LocalWeather", "refresh requested reason=$reason flow=$flowId")
                    WeatherNetworkApi(context).updateWeather(flowId, reason = reason)
                }

                LocationChangePolicy.RegionOutcome.Initial -> {
                    DebugLogger.d(
                        "LocalLocationChange",
                        "region adopted new=$newRegionId reason=first_run flow=$flowId"
                    )
                    WeatherRegionStore.save(newRegionId, newRegionName, queryLocation.latitude, queryLocation.longitude)
                    // K07 fix: first location fix immediately fetches weather instead of waiting for next interval.
                    if (needsDailyAfterLookup || LocationWorkPolicy.shouldRefreshWeatherForRegionOutcome(outcome, isManualRefresh, hasValidHourlyAfterLookup)) {
                        val reason = if (isManualRefresh) "manual_refresh" else "initial_load"
                        DebugLogger.d("LocalWeather", "refresh requested reason=$reason flow=$flowId")
                        WeatherNetworkApi(context).updateWeather(flowId, reason = reason)
                    }
                }

                LocationChangePolicy.RegionOutcome.Unresolved -> {
                    DebugLogger.w("LocalLocationChange", "region resolve failed flow=$flowId")
                    val moved = existingForecast == null ||
                        existingForecast.normalizedRegionCacheKey != queryLocation.cacheKey ||
                        WeatherCache.distanceTo(existingForecast, queryLocation.latitude, queryLocation.longitude) > Constants.WEATHER_LOCATION_CHANGE_THRESHOLD
                    if (needsDailyAfterLookup || LocationWorkPolicy.shouldRefreshWeatherForRegionOutcome(outcome, isManualRefresh, hasValidHourlyAfterLookup, moved)) {
                        val reason = if (isManualRefresh) "manual_refresh" else "location_changed"
                        DebugLogger.d("LocalLocationChange", "region unresolved, fallback triggers refresh reason=$reason flow=$flowId")
                        WeatherNetworkApi(context).updateWeather(flowId, reason = reason)
                    } else {
                        DebugLogger.d("LocalLocationChange", "weather refresh skipped reason=same_region_fallback flow=$flowId")
                    }
                }
            }
        }

        private data class ResolvedRegion(
            val id: String,
            val approximateName: String,
            val cityLabel: String,
            val cityLat: Double?,
            val cityLon: Double?
        )

        private suspend fun resolveRegion(
            context: Context,
            queryLocation: WeatherQueryLocation,
            flowId: String
        ): ResolvedRegion? {
            DebugLogger.d("QWeatherApi", "geo lookup request level=${queryLocation.privacyLevel.storageKey} flow=$flowId")
            return when (val response = QWeatherRepository(context).geoLookup(queryLocation)) {
                is NetworkResponse.Success -> {
                    val id = WeatherRegionStore.idFromLookupBody(response.body)
                    val approxName = WeatherRegionStore.nameFromLookupBody(response.body)
                    val cityLabel = WeatherRegionStore.cityLabelFromLookupBody(response.body)
                    val coords = WeatherRegionStore.coordinatesFromLookupBody(response.body)
                    if (id.isNullOrBlank()) {
                        DebugLogger.w("QWeatherApi", "geo lookup response status=${response.code} result=empty flow=$flowId")
                        null
                    } else {
                        DebugLogger.d("QWeatherApi", "geo lookup response id=$id flow=$flowId")
                        ResolvedRegion(
                            id = id,
                            approximateName = approxName,
                            cityLabel = cityLabel,
                            cityLat = coords?.first,
                            cityLon = coords?.second
                        )
                    }
                }
                is NetworkResponse.ServerError -> {
                    DebugLogger.w("QWeatherApi", "geo lookup rejected status=${response.code} flow=$flowId")
                    null
                }
                is NetworkResponse.NetworkError -> {
                    DebugLogger.w("QWeatherApi", "geo lookup failed type=${response.error.javaClass.simpleName} flow=$flowId", response.error)
                    null
                }
                else -> {
                    DebugLogger.w("QWeatherApi", "geo lookup failed type=unknown flow=$flowId")
                    null
                }
            }
        }

        private suspend fun requestCurrentNetworkLocation(
            context: Context,
            locationManager: LocationManager,
            flowId: String
        ): Location? = suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation {
                signal.cancel()
                DebugLogger.d("LocationManager", "currentLocation cancelled flow=$flowId")
            }

            try {
                DebugLogger.d(
                    "LocationManager",
                    "getCurrentLocation provider=network timeoutMs=${Constants.LOCATION_FRESH_TIMEOUT_MS} flow=$flowId"
                )
                locationManager.getCurrentLocation(
                    LocationManager.NETWORK_PROVIDER,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            } catch (ex: SecurityException) {
                DebugLogger.w("LocationManager", "getCurrentLocation denied provider=network", ex)
                if (continuation.isActive) continuation.resume(null)
            } catch (ex: Exception) {
                DebugLogger.w("LocationManager", "getCurrentLocation failed provider=network", ex)
                if (continuation.isActive) continuation.resume(null)
            }
        }

        private fun lastKnownLocation(locationManager: LocationManager, provider: String): Location? = try {
            locationManager.getLastKnownLocation(provider)
        } catch (ex: Exception) {
            DebugLogger.w("LocationManager", "getLastKnownLocation provider=$provider failed", ex)
            null
        }
    }
}
