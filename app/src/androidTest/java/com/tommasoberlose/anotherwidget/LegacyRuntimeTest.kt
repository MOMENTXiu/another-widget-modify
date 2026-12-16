package com.tommasoberlose.anotherwidget

import android.Manifest
import android.app.job.JobScheduler
import android.appwidget.*
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.platform.app.InstrumentationRegistry
import com.tommasoberlose.anotherwidget.db.EventRepository
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.*
import com.tommasoberlose.anotherwidget.helpers.CalendarHelper.applyFilters
import com.tommasoberlose.anotherwidget.models.Event
import com.tommasoberlose.anotherwidget.services.EventListenerJob
import com.tommasoberlose.anotherwidget.ui.widgets.*
import com.tommasoberlose.anotherwidget.utils.checkGrantedPermission
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Disposable emulator only. qa/runtime.py supplies the fixture and controls process boundaries. */
class LegacyRuntimeTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val ctx = runner.targetContext
    private val args = InstrumentationRegistry.getArguments()
    private val instant = 1735689600000L

    @Before fun requireSandbox() {
        org.junit.Assume.assumeTrue(args.getString("disposable") == "aw05" &&
            android.os.Build.HARDWARE in listOf("ranchu", "goldfish"))
    }

    @Test fun settingsStorageAndDefaults() {
        val store = Preferences.preferences
        val rows = File(ctx.cacheDir, "settings.tsv").readLines().drop(1)
        assertEquals(117, rows.size)
        val clazz = Preferences.javaClass
        for (row in rows) {
            val fields = row.split('\t')
            val (id, name, key, type, default) = fields
            val isFlag = name.startsWith("is") && name[2].isUpperCase()
            val suffix = if (isFlag) name.drop(2) else name.capitalize(java.util.Locale.US)
            val get = clazz.getMethod(if (isFlag) name else "get$suffix")
            val set = clazz.getMethod("set$suffix", get.returnType)
            assertTrue(store.edit().remove(key).commit())
            val expected = if (default == "locale") {
                if (ctx.resources.configuration.locales[0].country in listOf("US","GB","LR","MM")) "F" else "C"
            } else default
            assertEquals(id, expected, get.invoke(Preferences)?.toString())
            val value: Any = when (type) {
                "boolean" -> !expected.toBoolean()
                "float" -> 24.5f
                "long" -> instant
                "int" -> if (expected == "1") 0 else 1
                else -> "fixture-$id"
            }
            set.invoke(Preferences, value)
            assertEquals(id, value, store.all[key])
            assertEquals(id, value, get.invoke(Preferences))
            assertTrue(store.edit().remove(key).commit())
        }
    }

    @Test fun coordinatesAndCredentialBoundary() {
        Preferences.customLocationAdd = ""
        Preferences.customLocationLat = "-12.5"
        Preferences.customLocationLon = "34.5"
        Preferences.weatherProviderApiQWeather = "fixture-private"
        val auto = BackupManager.collectConfiguration()
        assertEquals(81, auto.size)
        assertFalse(auto.containsKey("customLocationLat"))
        assertFalse(auto.containsKey("customLocationLon"))
        assertFalse(BackupManager.buildDocument(auto, instant).contains("fixture-private"))
        Preferences.customLocationAdd = "Fixture"
        val manual = BackupManager.collectConfiguration()
        assertEquals(83, manual.size)
        assertEquals("-12.5", manual["customLocationLat"])
        assertEquals("34.5", manual["customLocationLon"])
        val plan = BackupManager.validate(BackupManager.Document(1, "", "", auto))
        assertEquals("Fixture", Preferences.customLocationAdd)
        assertTrue(BackupManager.restore(ctx, plan))
        assertEquals("", Preferences.customLocationLat)
        assertEquals("", Preferences.customLocationLon)
        assertEquals("fixture-private", Preferences.weatherProviderApiQWeather)
        Preferences.weatherProviderApiQWeather = ""
    }

    @Test fun cachedHoursSurviveSerializationAndMalformedInput() {
        val data = CachedWeatherForecast(instant, -12.5, 34.5,
            listOf(CachedWeatherHour(instant, "100", -4.5)))
        WeatherCache.save(data)
        assertEquals(data, WeatherCache.load())
        Preferences.weatherForecastCache = "{broken"
        assertNull(WeatherCache.load())
        Preferences.weatherForecastCache = ""
    }

    @Test fun eventFiltersAndExclusionStorage() {
        CalendarHelper.filterCalendar(listOf(7, 11))
        assertEquals(" 7,11", Preferences.calendarFilter)
        assertEquals(listOf(7L, 11L), CalendarHelper.getFilteredCalendarIdList())
        Preferences.calendarAllDay = false
        Preferences.showOnlyBusyEvents = true
        Preferences.showDeclinedEvents = false
        Preferences.showInvitedEvents = false
        Preferences.showAcceptedEvents = true
        val items = listOf(Event(id = 1), Event(id = 2, allDay = true),
            Event(id = 3, selfAttendeeStatus = CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED),
            Event(id = 4, availability = CalendarContract.EventsEntity.AVAILABILITY_FREE),
            Event(id = 5, selfAttendeeStatus = CalendarContract.Attendees.ATTENDEE_STATUS_INVITED),
            Event(id = 6, selfAttendeeStatus = CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED))
        assertEquals(listOf(1L, 6L), items.applyFilters().map { it.id })
        Preferences.showAcceptedEvents = false
        assertEquals(listOf(1L), items.applyFilters().map { it.id })
    }

    @Test fun calendarJobIsReplacedAndRemoved() {
        val jobs = ctx.getSystemService(JobScheduler::class.java)
        try {
            repeat(2) { EventListenerJob.schedule(ctx) }
            val job = jobs.allPendingJobs.single { it.id == 1005 }
            assertEquals(ComponentName(ctx, EventListenerJob::class.java), job.service)
            assertEquals(CalendarContract.CONTENT_URI, job.triggerContentUris!!.single().uri)
        } finally {
            EventListenerJob.remove(ctx)
        }
        assertNull(jobs.getPendingJob(1005))
    }

    @Test fun permissionIsIndependentOfPreference() {
        val granted = args.getString("calendar") == "granted"
        Preferences.showEvents = true
        assertEquals(granted, ctx.checkGrantedPermission(Manifest.permission.READ_CALENDAR))
        if (!granted) assertTrue(CalendarHelper.getCalendarList(ctx).isEmpty())
        assertTrue(Preferences.showEvents)
        Preferences.showEvents = false
    }

    @Test fun explicitRefreshKeepsIdsAndFlowSeparate() {
        val intents = listOf(41, 52).map { IntentHelper.getWidgetUpdateIntent(ctx, intArrayOf(it), "flow-$it") }
        listOf(41, 52).forEachIndexed { i, id ->
            assertEquals(ComponentName(ctx, MainWidget::class.java), intents[i].component)
            assertEquals(AppWidgetManager.ACTION_APPWIDGET_UPDATE, intents[i].action)
            assertArrayEquals(intArrayOf(id), intents[i].getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS))
            assertEquals("flow-$id", intents[i].getStringExtra(IntentHelper.FLOW_ID_EXTRA))
        }
    }

    @Test fun realBindingsResizeAndRemoval() {
        val host = AppWidgetHost(ctx, 505)
        val manager = AppWidgetManager.getInstance(ctx)
        val main = ComponentName(ctx, MainWidget::class.java)
        val wide = ComponentName(ctx, WideWidget::class.java)
        val first = host.allocateAppWidgetId()
        val second = host.allocateAppWidgetId()
        fun size(dp: Int) = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, dp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, dp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 100)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 60)
        }
        try {
            assertTrue(manager.bindAppWidgetIdIfAllowed(first, main, size(250)))
            assertTrue(manager.bindAppWidgetIdIfAllowed(second, wide, size(340)))
            assertArrayEquals(intArrayOf(first), manager.getAppWidgetIds(main))
            assertArrayEquals(intArrayOf(second), manager.getAppWidgetIds(wide))
            manager.updateAppWidgetOptions(first, size(280))
            val sizes = WidgetHelper.WidgetSizeProvider(ctx, manager)
            val density = ctx.resources.displayMetrics.density
            assertEquals((280 * density).toInt(), sizes.getWidgetsSize(first).first)
            assertEquals((340 * density).toInt(), sizes.getWidgetsSize(second).first)
            MainWidget.updateWidget(ctx, "fixture", "both")
            runner.waitForIdleSync()
            fun renderedWidth(id: Int): Int {
                var result = 0
                runner.runOnMainSync {
                    val view = host.createView(ctx, id, manager.getAppWidgetInfo(id))
                    val image = view.findViewById<ImageView>(R.id.bitmap_container)
                    result = (image?.drawable as? BitmapDrawable)?.bitmap?.width ?: 0
                }
                return result
            }
            val deadline = android.os.SystemClock.elapsedRealtime() + 5000
            while (android.os.SystemClock.elapsedRealtime() < deadline &&
                (renderedWidth(first) == 0 || renderedWidth(second) == 0)) Thread.sleep(100)
            assertEquals((280 * density).toInt() - (8 * density).toInt(), renderedWidth(first))
            assertEquals((340 * density).toInt() - (8 * density).toInt(), renderedWidth(second))
            host.deleteAppWidgetId(first)
            assertTrue(manager.getAppWidgetIds(main).isEmpty())
            assertArrayEquals(intArrayOf(second), manager.getAppWidgetIds(wide))
        } finally {
            host.deleteHost()
        }
    }

    @Test fun widgetBitmaps() {
        Preferences.showClock = false
        Preferences.showEvents = false
        Preferences.showWeather = true
        Preferences.weatherIcon = WeatherHelper.getQWeatherIcon("100", true)
        Preferences.weatherTemp = 21.5f
        Preferences.weatherRealTempUnit = "C"
        Preferences.dateFormat = "'Wed, Jan 01'"
        Preferences.isDateCapitalize = false
        Preferences.isDateUppercase = false
        Preferences.customNotes = "Fixture"
        Preferences.enabledGlanceProviderOrder = "CUSTOM_INFO"
        val time = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = instant }
        assertEquals("Wed, Jan 01", DateHelper.getDateText(ctx, time))
        for (align in 0..2) for (width in listOf(656, 892)) {
            Preferences.widgetAlign = align
            val id = 1000 + width + align
            var bitmap: Bitmap? = null
            runner.runOnMainSync {
                val views = if (align == 2) StandardWidget(ctx).generateWidget(id, width)
                    else AlignedWidget(ctx, align == 1).generateWidget(id, width)
                val root = checkNotNull(views).apply(ctx, FrameLayout(ctx))
                val picture = root.findViewById<ImageView>(R.id.bitmap_container)
                bitmap = (picture.drawable as BitmapDrawable).bitmap
                check(root.findViewById<android.view.View>(R.id.widget_shape_background).hasOnClickListeners())
            }
            val image = checkNotNull(bitmap)
            assertEquals(width, image.width)
            assertTrue(image.height > 1)
            File(ctx.cacheDir, "widget-$align-$width.png").outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        Preferences.showWeather = false
        Preferences.customNotes = ""
    }

    /** Called in separate processes on either side of adb install -r. */
    @Test fun upgradeFixture() {
        val phase = checkNotNull(args.getString("upgrade"))
        val db = EventRepository(ctx)
        try {
            if (phase == "seed") {
                Preferences.customNotes = "upgrade-fixture"
                Preferences.widgetAlign = 1
                Preferences.clockTextSize = 90f
                db.saveEvents(listOf(1L, 2L).map {
                    Event(it, 42, "Fixture", instant + it, 4102444800000L, 7, it == 2L, "Lab", 1, 0)
                })
            } else {
                assertEquals("upgrade-fixture", Preferences.customNotes)
                assertEquals(1, Preferences.widgetAlign)
                assertEquals(32f, Preferences.clockTextSize, 0f)
                val rows = db.getFutureEvents().sortedBy { it.id }
                assertEquals(listOf(1L, 2L), rows.map { it.id })
                rows.forEach {
                    assertEquals(42L, it.eventID)
                    assertEquals("Fixture", it.title)
                    assertEquals(instant + it.id, it.startDate)
                    assertEquals(4102444800000L, it.endDate)
                    assertEquals(7, it.calendarID)
                    assertEquals(it.id == 2L, it.allDay)
                    assertEquals("Lab", it.address)
                    assertEquals(1, it.selfAttendeeStatus)
                    assertEquals(0, it.availability)
                }
            }
        } finally {
            db.close()
        }
    }
}
