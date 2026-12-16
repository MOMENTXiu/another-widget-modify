package com.tommasoberlose.anotherwidget.core.rules

import com.tommasoberlose.anotherwidget.global.Constants

/**
 * Pure candidate-ordering, eligibility, greeting-window, and exact package-filter rules
 * for the widget Second Row / Glance section (S13 / K07).
 */
object GlanceCandidateEngine {
    enum class GreetingBucket {
        MORNING,
        EVENING,
        NIGHT,
        NONE
    }

    data class GlanceInput(
        val showEvents: Boolean = false,
        val showEventsAsGlanceProvider: Boolean = false,
        val hasCalendarPermission: Boolean = false,
        val hasActiveEvent: Boolean = false,
        val showNotifications: Boolean = false,
        val hasActiveNotification: Boolean = false,
        val showNextAlarm: Boolean = false,
        val nextAlarmText: String = "",
        val isSomeonePlaying: Boolean = false,
        val showBatteryCharging: Boolean = false,
        val isCharging: Boolean = false,
        val isBatteryLevelLow: Boolean = false,
        val customNotes: String = "",
        val isFitInstalled: Boolean = false,
        val showDailySteps: Boolean = false,
        val googleFitSteps: Long = 0L,
        val showGreetings: Boolean = false,
        val hourOfDay: Int = 12,
        val savedOrderCsv: String = ""
    )

    /**
     * Resolves the ordered list of Glance providers:
     * - Omits [Constants.GlanceProviderId.GOOGLE_FIT_STEPS] when Fit is not installed.
     * - Preserves the user's saved order (ignoring duplicates/unknown IDs).
     * - Appends any missing providers in default enum order.
     */
    fun resolveProviderOrder(
        savedOrderCsv: String,
        isFitInstalled: Boolean
    ): List<Constants.GlanceProviderId> {
        val available = Constants.GlanceProviderId.values().filter {
            isFitInstalled || it != Constants.GlanceProviderId.GOOGLE_FIT_STEPS
        }
        val availableById = available.associateBy { it.id }

        val ordered = LinkedHashSet<Constants.GlanceProviderId>()
        savedOrderCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { id ->
                availableById[id]?.let { ordered.add(it) }
            }
        available.forEach { ordered.add(it) }
        return ordered.toList()
    }

    /**
     * Greeting time buckets (K07 fix: night window is `hour >= 22 || hour < 5`, not the
     * impossible `hour >= 22 && hour < 5`).
     */
    fun greetingBucket(hourOfDay: Int): GreetingBucket {
        val hour = ((hourOfDay % 24) + 24) % 24
        return when {
            hour in 5..8 -> GreetingBucket.MORNING
            hour in 19..21 -> GreetingBucket.EVENING
            hour >= 22 || hour < 5 -> GreetingBucket.NIGHT
            else -> GreetingBucket.NONE
        }
    }

    fun isGreetingWindowActive(hourOfDay: Int): Boolean =
        greetingBucket(hourOfDay) != GreetingBucket.NONE

    /**
     * Dedicated event row takes precedence iff calendar events are enabled, not routed to Glance,
     * and an active event is actually available (K07 / I07).
     */
    fun isDedicatedEventActive(input: GlanceInput): Boolean =
        input.showEvents &&
            !input.showEventsAsGlanceProvider &&
            input.hasCalendarPermission &&
            input.hasActiveEvent

    fun isProviderActive(provider: Constants.GlanceProviderId, input: GlanceInput): Boolean {
        return when (provider) {
            Constants.GlanceProviderId.PLAYING_SONG -> input.isSomeonePlaying
            Constants.GlanceProviderId.NEXT_CLOCK_ALARM ->
                input.showNextAlarm && input.nextAlarmText.isNotEmpty()
            Constants.GlanceProviderId.BATTERY_LEVEL_LOW ->
                input.showBatteryCharging && (input.isCharging || input.isBatteryLevelLow)
            Constants.GlanceProviderId.CUSTOM_INFO -> input.customNotes.isNotEmpty()
            Constants.GlanceProviderId.GOOGLE_FIT_STEPS ->
                input.isFitInstalled && input.showDailySteps && input.googleFitSteps > 0L
            Constants.GlanceProviderId.NOTIFICATIONS ->
                input.showNotifications && input.hasActiveNotification
            Constants.GlanceProviderId.GREETINGS ->
                input.showGreetings && isGreetingWindowActive(input.hourOfDay)
            Constants.GlanceProviderId.EVENTS ->
                input.showEventsAsGlanceProvider &&
                    input.showEvents &&
                    input.hasCalendarPermission &&
                    input.hasActiveEvent
        }
    }

    fun selectActiveProvider(input: GlanceInput): Constants.GlanceProviderId? {
        if (isDedicatedEventActive(input)) return null
        return resolveProviderOrder(input.savedOrderCsv, input.isFitInstalled)
            .firstOrNull { isProviderActive(it, input) }
    }

    fun shouldShowGlance(input: GlanceInput): Boolean = selectActiveProvider(input) != null

    /**
     * Exact comma-delimited package-name matching (fixes K07 substring match bug where
     * `"com.spotify.music.beta".contains("com.spotify.music")` returned true).
     */
    fun parsePackageSet(filterCsv: String): Set<String> =
        filterCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toCollection(LinkedHashSet())

    fun isPackageAccepted(filterCsv: String, packageName: String): Boolean {
        val packages = parsePackageSet(filterCsv)
        return packages.isEmpty() || packageName.trim() in packages
    }

    fun togglePackageInFilter(filterCsv: String, packageName: String): String {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) return filterCsv
        val packages = parsePackageSet(filterCsv).toMutableSet()
        if (!packages.add(pkg)) {
            packages.remove(pkg)
        }
        return packages.joinToString(separator = ",")
    }
}
