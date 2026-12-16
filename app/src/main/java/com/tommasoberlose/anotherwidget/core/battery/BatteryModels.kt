package com.tommasoberlose.anotherwidget.core.battery

import android.bluetooth.BluetoothClass
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

enum class BatteryDeviceType {
    PHONE,
    HEADPHONES,
    EARBUDS,
    WATCH,
    SPEAKER,
    KEYBOARD,
    MOUSE,
    GAMEPAD,
    OTHER
}

enum class BatteryDataSource {
    LOCAL_SYSTEM,
    BT_SYSTEM_CACHE,
    BT_SYSTEM_BROADCAST,
    BT_HFP_VENDOR_EVENT,
    BT_BLE_GATT_BAS,
    CONNECTED_NO_BATTERY
}

enum class BatteryAvailability {
    AVAILABLE,
    UNKNOWN,
    PERMISSION_DENIED
}

data class BatteryDeviceSnapshot(
    val ephemeralDeviceKey: String,
    val isLocalPhone: Boolean,
    val deviceType: BatteryDeviceType,
    val displayName: String,
    val batteryLevel: Int?,
    val isCharging: Boolean?,
    val isPowerSaveMode: Boolean = false,
    val chargeTimeRemainingMs: Long? = null,
    val isConnected: Boolean = true,
    val source: BatteryDataSource,
    val availability: BatteryAvailability,
    val lastUpdatedEpochMs: Long
) {
    val isLowBattery: Boolean
        get() = batteryLevel != null && batteryLevel in 0..LOW_BATTERY_THRESHOLD && isCharging != true

    /** Structural fingerprint for coalesced redraw diffing (excludes timestamps). */
    fun visualSignature(): String =
        "$ephemeralDeviceKey|$deviceType|$displayName|${batteryLevel ?: -1}|$isCharging|$isPowerSaveMode|$availability"

    companion object {
        const val LOW_BATTERY_THRESHOLD = 15
    }
}

data class UnifiedBatterySnapshot(
    val phone: BatteryDeviceSnapshot,
    val peripherals: List<BatteryDeviceSnapshot>,
    val bluetoothPermissionGranted: Boolean,
    val bluetoothEnabled: Boolean,
    val generatedAtEpochMs: Long
) {
    /**
     * Returns ordered devices for display: host phone is always first, followed by connected
     * peripherals (filtered to readable battery levels unless [includeUnknownBattery] is true).
     */
    fun displayDevices(
        includeBluetooth: Boolean = true,
        includeUnknownBattery: Boolean = false
    ): List<BatteryDeviceSnapshot> {
        if (!includeBluetooth || !bluetoothPermissionGranted || !bluetoothEnabled) {
            return listOf(phone)
        }
        val filtered = peripherals.filter { dev ->
            dev.isConnected && (includeUnknownBattery || (dev.batteryLevel != null && dev.batteryLevel in 0..100))
        }
        return listOf(phone) + filtered
    }

    fun visualSignature(includeBluetooth: Boolean = true, includeUnknownBattery: Boolean = false): String =
        displayDevices(includeBluetooth, includeUnknownBattery)
            .joinToString(separator = ";") { it.visualSignature() }
}

/**
 * Pure JVM-testable helpers for privacy-safe device keys, Bluetooth device-class icon mapping,
 * and HFP vendor-specific battery AT event parsing.
 */
object BatteryDomainRules {

    private val processSalt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    /**
     * Hashes a raw Bluetooth address with an ephemeral process salt so raw MAC addresses never
     * enter logs, caches, or widget state.
     */
    fun ephemeralKeyForAddress(rawAddress: String, salt: ByteArray = processSalt): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(rawAddress.uppercase(Locale.US).toByteArray(Charsets.UTF_8))
        return "bt_" + digest.digest().take(6).joinToString("") { "%02x".format(Locale.US, it) }
    }

    /**
     * Maps Android [BluetoothClass] major & minor device classes (plus optional name hints)
     * to a clean [BatteryDeviceType] icon category.
     */
    fun classifyDeviceType(
        majorDeviceClass: Int,
        deviceClass: Int,
        displayNameHint: String = ""
    ): BatteryDeviceType {
        val lowerName = displayNameHint.lowercase(Locale.US)
        when {
            lowerName.contains("buds") || lowerName.contains("airpods") ||
                lowerName.contains("earbud") || lowerName.contains("pods") -> return BatteryDeviceType.EARBUDS
            lowerName.contains("watch") || lowerName.contains("band") || lowerName.contains("ring") ->
                return BatteryDeviceType.WATCH
            lowerName.contains("keyboard") || lowerName.contains("keychron") || lowerName.contains("hhkb") ->
                return BatteryDeviceType.KEYBOARD
            lowerName.contains("mouse") || lowerName.contains("trackpad") ->
                return BatteryDeviceType.MOUSE
            lowerName.contains("controller") || lowerName.contains("gamepad") || lowerName.contains("dualsense") ->
                return BatteryDeviceType.GAMEPAD
            lowerName.contains("speaker") || lowerName.contains("soundbar") ->
                return BatteryDeviceType.SPEAKER
        }

        return when (majorDeviceClass) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> when (deviceClass) {
                BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
                BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
                BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> BatteryDeviceType.SPEAKER
                else -> BatteryDeviceType.HEADPHONES
            }
            BluetoothClass.Device.Major.WEARABLE -> when (deviceClass) {
                BluetoothClass.Device.WEARABLE_WRIST_WATCH -> BatteryDeviceType.WATCH
                else -> BatteryDeviceType.WATCH
            }
            BluetoothClass.Device.Major.PERIPHERAL -> {
                val minor = deviceClass and 0x00FC
                when {
                    (minor and 0x40) != 0 -> BatteryDeviceType.KEYBOARD
                    (minor and 0x80) != 0 -> BatteryDeviceType.MOUSE
                    minor == 0x08 || minor == 0x04 -> BatteryDeviceType.GAMEPAD
                    else -> BatteryDeviceType.OTHER
                }
            }
            BluetoothClass.Device.Major.PHONE -> BatteryDeviceType.PHONE
            else -> BatteryDeviceType.OTHER
        }
    }

    /**
     * Parses public `BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT` arguments for
     * `+IPHONEACCEV` (Apple HFP battery indicator, 0..9 -> 10%..100%) and `+XEVENT` (Plantronics).
     * Returns `0..100` or `null` when unrecognized.
     */
    fun parseHfpVendorBatteryPercent(command: String?, args: Array<out Any?>?): Int? {
        if (command.isNullOrBlank() || args.isNullOrEmpty()) return null
        val cmd = command.trim().uppercase(Locale.US)
        return when {
            cmd.contains("IPHONEACCEV") -> {
                // Format: [numPairs, key1, val1, key2, val2, ...]; key 1 = battery level (0..9)
                val ints = args.mapNotNull { toIntOrNull(it) }
                if (ints.size < 3) return null
                val pairCount = ints[0].coerceAtMost((ints.size - 1) / 2)
                for (i in 0 until pairCount) {
                    val key = ints[1 + i * 2]
                    val value = ints[2 + i * 2]
                    if (key == 1 && value in 0..9) {
                        return ((value + 1) * 10).coerceIn(0, 100)
                    }
                }
                null
            }
            cmd.contains("XEVENT") -> {
                // Format: ["BATTERY", level, numLevels, ...]
                val first = args[0]?.toString()?.trim()?.uppercase(Locale.US) ?: return null
                if (first != "BATTERY" || args.size < 3) return null
                val level = toIntOrNull(args[1]) ?: return null
                val maxLevels = toIntOrNull(args[2]) ?: return null
                if (maxLevels <= 1 || level < 0) return null
                ((level * 100) / (maxLevels - 1)).coerceIn(0, 100)
            }
            else -> null
        }
    }

    private fun toIntOrNull(raw: Any?): Int? = when (raw) {
        is Number -> raw.toInt()
        is String -> raw.trim().toIntOrNull()
        else -> null
    }
}
