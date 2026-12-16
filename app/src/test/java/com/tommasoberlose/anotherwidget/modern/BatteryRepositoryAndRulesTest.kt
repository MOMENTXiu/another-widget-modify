package com.tommasoberlose.anotherwidget.modern

import android.bluetooth.BluetoothClass
import com.tommasoberlose.anotherwidget.core.battery.BatteryAvailability
import com.tommasoberlose.anotherwidget.core.battery.BatteryDataSource
import com.tommasoberlose.anotherwidget.core.battery.BatteryDeviceSnapshot
import com.tommasoberlose.anotherwidget.core.battery.BatteryDeviceType
import com.tommasoberlose.anotherwidget.core.battery.BatteryDomainRules
import com.tommasoberlose.anotherwidget.core.battery.UnifiedBatterySnapshot
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryRepositoryAndRulesTest {

    @Test
    fun ephemeralKeyForAddress_hashesAndNeverLeaksRawMac() {
        val raw = "AA:BB:CC:DD:EE:FF"
        val salt1 = ByteArray(16) { it.toByte() }
        val salt2 = ByteArray(16) { (it + 1).toByte() }

        val key1 = BatteryDomainRules.ephemeralKeyForAddress(raw, salt1)
        val key1Lower = BatteryDomainRules.ephemeralKeyForAddress(raw.lowercase(), salt1)
        val key2 = BatteryDomainRules.ephemeralKeyForAddress(raw, salt2)

        assertEquals(key1, key1Lower)
        assertNotEquals(key1, key2)
        assertTrue(key1.startsWith("bt_"))
        assertFalse(key1.contains("AA", ignoreCase = true))
        assertFalse(key1.contains(":"))
    }

    @Test
    fun classifyDeviceType_handlesNameHintsAndBluetoothClasses() {
        assertEquals(
            BatteryDeviceType.EARBUDS,
            BatteryDomainRules.classifyDeviceType(
                BluetoothClass.Device.Major.AUDIO_VIDEO,
                BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
                "Pixel Buds Pro 2"
            )
        )
        assertEquals(
            BatteryDeviceType.KEYBOARD,
            BatteryDomainRules.classifyDeviceType(
                BluetoothClass.Device.Major.PERIPHERAL,
                0x0540,
                "Keychron K3"
            )
        )
        assertEquals(
            BatteryDeviceType.MOUSE,
            BatteryDomainRules.classifyDeviceType(
                BluetoothClass.Device.Major.PERIPHERAL,
                0x0580,
                "MX Master"
            )
        )
        assertEquals(
            BatteryDeviceType.SPEAKER,
            BatteryDomainRules.classifyDeviceType(
                BluetoothClass.Device.Major.AUDIO_VIDEO,
                BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
                "Living Room"
            )
        )
        assertEquals(
            BatteryDeviceType.WATCH,
            BatteryDomainRules.classifyDeviceType(
                BluetoothClass.Device.Major.WEARABLE,
                BluetoothClass.Device.WEARABLE_WRIST_WATCH,
                "Garmin"
            )
        )
    }

    @Test
    fun parseHfpVendorBatteryPercent_parsesAppleAndPlantronicsEvents() {
        // +IPHONEACCEV=2,1,7,2,0 -> key 1, val 7 -> (7 + 1) * 10 = 80%
        assertEquals(
            80,
            BatteryDomainRules.parseHfpVendorBatteryPercent(
                "+IPHONEACCEV",
                arrayOf(2, 1, 7, 2, 0)
            )
        )
        // +IPHONEACCEV=1,1,0 -> 10%
        assertEquals(
            10,
            BatteryDomainRules.parseHfpVendorBatteryPercent(
                "+IPHONEACCEV",
                arrayOf("1", "1", "0")
            )
        )
        // +XEVENT=BATTERY,3,5 -> (3 * 100) / (5 - 1) = 75%
        assertEquals(
            75,
            BatteryDomainRules.parseHfpVendorBatteryPercent(
                "+XEVENT",
                arrayOf("BATTERY", 3, 5, 0, 0)
            )
        )
        // Unknown command returns null
        assertNull(
            BatteryDomainRules.parseHfpVendorBatteryPercent("+OTHER", arrayOf(1, 2, 3))
        )
    }

    @Test
    fun displayDevices_hidesUnknownBatteryByDefaultAndRespectsPermission() {
        val phone = sampleDevice("local_phone", true, 78, isCharging = false)
        val mouse = sampleDevice("bt_1111", false, 90, isCharging = null)
        val headsetUnknown = sampleDevice("bt_2222", false, null, isCharging = null)
        val disconnected = sampleDevice("bt_3333", false, 50, isCharging = null, isConnected = false)

        val snap = UnifiedBatterySnapshot(
            phone = phone,
            peripherals = listOf(mouse, headsetUnknown, disconnected),
            bluetoothPermissionGranted = true,
            bluetoothEnabled = true,
            generatedAtEpochMs = 1_000L
        )

        // Default: phone + known connected peripherals only
        val defaultVisible = snap.displayDevices(includeBluetooth = true, includeUnknownBattery = false)
        assertEquals(listOf("local_phone", "bt_1111"), defaultVisible.map { it.ephemeralDeviceKey })

        // Opt-in unknown: includes connected headset without battery
        val withUnknown = snap.displayDevices(includeBluetooth = true, includeUnknownBattery = true)
        assertEquals(listOf("local_phone", "bt_1111", "bt_2222"), withUnknown.map { it.ephemeralDeviceKey })

        // Bluetooth toggle off: phone only
        val btOff = snap.displayDevices(includeBluetooth = false, includeUnknownBattery = true)
        assertEquals(listOf("local_phone"), btOff.map { it.ephemeralDeviceKey })

        // Permission denied: phone only
        val deniedSnap = snap.copy(bluetoothPermissionGranted = false)
        assertEquals(
            listOf("local_phone"),
            deniedSnap.displayDevices(includeBluetooth = true, includeUnknownBattery = true)
                .map { it.ephemeralDeviceKey }
        )
    }

    @Test
    fun lowBatteryThreshold_isFalseWhenCharging() {
        assertTrue(sampleDevice("local_phone", true, 15, isCharging = false).isLowBattery)
        assertFalse(sampleDevice("local_phone", true, 15, isCharging = true).isLowBattery)
        assertFalse(sampleDevice("local_phone", true, 16, isCharging = false).isLowBattery)
        assertFalse(sampleDevice("bt_1", false, null, isCharging = null).isLowBattery)
    }

    @Test
    fun visualSignature_ignoresTimestampsAndDetectsLevelChange() {
        val s1 = UnifiedBatterySnapshot(
            phone = sampleDevice("local_phone", true, 80, isCharging = false, updatedAt = 100L),
            peripherals = emptyList(),
            bluetoothPermissionGranted = true,
            bluetoothEnabled = true,
            generatedAtEpochMs = 100L
        )
        val s2 = s1.copy(
            phone = s1.phone.copy(lastUpdatedEpochMs = 999L),
            generatedAtEpochMs = 999L
        )
        val s3 = s1.copy(
            phone = s1.phone.copy(batteryLevel = 79)
        )

        assertEquals(s1.visualSignature(), s2.visualSignature())
        assertNotEquals(s1.visualSignature(), s3.visualSignature())
    }

    @Test
    fun debugLogger_redactsBluetoothMacAddresses() {
        val scrubbed = DebugLog.redact("bt event device=AA:BB:CC:11:22:33 level=80", emptyList())
        assertFalse(scrubbed.contains("AA:BB:CC:11:22:33"))
        assertTrue(scrubbed.contains("[mac-redacted]"))
    }

    private fun sampleDevice(
        key: String,
        isLocalPhone: Boolean,
        level: Int?,
        isCharging: Boolean?,
        isConnected: Boolean = true,
        updatedAt: Long = 1_000L
    ) = BatteryDeviceSnapshot(
        ephemeralDeviceKey = key,
        isLocalPhone = isLocalPhone,
        deviceType = if (isLocalPhone) BatteryDeviceType.PHONE else BatteryDeviceType.MOUSE,
        displayName = if (isLocalPhone) "Phone" else "Accessory",
        batteryLevel = level,
        isCharging = isCharging,
        isConnected = isConnected,
        source = if (isLocalPhone) BatteryDataSource.LOCAL_SYSTEM else BatteryDataSource.BT_SYSTEM_CACHE,
        availability = if (level != null) BatteryAvailability.AVAILABLE else BatteryAvailability.UNKNOWN,
        lastUpdatedEpochMs = updatedAt
    )
}
