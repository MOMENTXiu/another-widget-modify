package com.tommasoberlose.anotherwidget.core.battery

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Privacy-first, GMS-independent Bluetooth peripheral battery provider validated on Android 17:
 *
 * - Strictly requires optional runtime `BLUETOOTH_CONNECT` (zero `BLUETOOTH_SCAN`, zero location).
 * - Priority 1 (Strategy A, 0 ms, zero extra connection):
 *   1) Passive event cache (`ACTION_BATTERY_LEVEL_CHANGED` / `ACTION_VENDOR_SPECIFIC_HEADSET_EVENT`).
 *   2) Safe `runCatching` `BluetoothDevice.getBatteryLevel()` OS cache lookup (empirically verified
 *      on Android 17 `targetSdk 37`; silently degrades if a future ROM restricts it).
 * - Priority 2 (Bounded Strategy B fallback):
 *   ONLY when Priority 1 returns unknown AND `device.isConnected(TRANSPORT_LE) == true` (never
 *   touching Classic-only audio headsets), performs a single 4s bounded BLE GATT `0x180F`/`0x2A19`
 *   read and immediately `disconnect()` + `close()`.
 * - Privacy: raw MAC addresses are hashed with an ephemeral process salt and never logged.
 */
object BluetoothBatteryProvider {

    private const val TAG = "BluetoothBattery"
    private const val BLE_READ_TIMEOUT_SECONDS = 4L
    private const val PASSIVE_CACHE_STALE_MS = 60L * 60 * 1000L
    private const val BLE_READ_COOLDOWN_MS = 5L * 60 * 1000L

    private val UUID_BATTERY_SERVICE = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    private val UUID_BATTERY_LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

    private data class CachedBtLevel(
        val percent: Int,
        val source: BatteryDataSource,
        val updatedAtMs: Long
    )

    private val passiveCache = ConcurrentHashMap<String, CachedBtLevel>()
    private val lastBleProbeAt = ConcurrentHashMap<String, Long>()

    fun hasConnectPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED

    /** Records a passively received battery level (from broadcast or HFP vendor event). */
    fun recordPassiveBatteryLevel(
        rawAddress: String?,
        percent: Int,
        source: BatteryDataSource,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (rawAddress.isNullOrBlank() || percent !in 0..100) return
        val key = BatteryDomainRules.ephemeralKeyForAddress(rawAddress)
        passiveCache[key] = CachedBtLevel(percent, source, nowMs)
        DebugLogger.d(TAG, "passive update key=$key pct=$percent source=$source")
    }

    /** Clears cached state for a disconnected device. */
    fun onDeviceDisconnected(rawAddress: String?) {
        if (rawAddress.isNullOrBlank()) return
        val key = BatteryDomainRules.ephemeralKeyForAddress(rawAddress)
        passiveCache.remove(key)
        lastBleProbeAt.remove(key)
    }

    data class ReadResult(
        val permissionGranted: Boolean,
        val bluetoothEnabled: Boolean,
        val devices: List<BatteryDeviceSnapshot>
    )

    @SuppressLint("MissingPermission")
    fun readConnectedDevices(
        context: Context,
        allowBoundedBleFallback: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): ReadResult {
        val appContext = context.applicationContext
        if (!hasConnectPermission(appContext)) {
            clearCachedPeripherals()
            return ReadResult(permissionGranted = false, bluetoothEnabled = false, devices = emptyList())
        }

        val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        val enabled = try {
            adapter != null && adapter.isEnabled
        } catch (_: SecurityException) {
            clearCachedPeripherals()
            return ReadResult(permissionGranted = false, bluetoothEnabled = false, devices = emptyList())
        }
        if (!enabled || adapter == null || btManager == null) {
            return ReadResult(permissionGranted = true, bluetoothEnabled = false, devices = emptyList())
        }

        val connectedDevices = try {
            enumerateConnectedDevices(
                context = appContext,
                btManager = btManager,
                adapter = adapter,
                allowBlockingProxyLookup = allowBoundedBleFallback
            )
        } catch (_: SecurityException) {
            clearCachedPeripherals()
            return ReadResult(permissionGranted = false, bluetoothEnabled = false, devices = emptyList())
        }
        if (connectedDevices.isEmpty()) {
            return ReadResult(permissionGranted = true, bluetoothEnabled = true, devices = emptyList())
        }

        val results = try {
            connectedDevices.map { device ->
                val key = BatteryDomainRules.ephemeralKeyForAddress(device.address)
                val displayName = device.alias?.trim()?.takeIf { it.isNotEmpty() }
                    ?: device.name?.trim()?.takeIf { it.isNotEmpty() }
                    ?: appContext.getString(R.string.m3_battery_unknown_device)
                val btClass = device.bluetoothClass
                val deviceType = BatteryDomainRules.classifyDeviceType(
                    majorDeviceClass = btClass?.majorDeviceClass ?: -1,
                    deviceClass = btClass?.deviceClass ?: -1,
                    displayNameHint = displayName
                )

                // Priority 1A: OS cached getBatteryLevel() (verified 0ms on Android 17 targetSdk 37).
                var level: Int? = readSystemCachedBatteryLevel(device)
                var source = if (level != null) BatteryDataSource.BT_SYSTEM_CACHE else BatteryDataSource.CONNECTED_NO_BATTERY

                // Priority 1B: Passive broadcast / HFP vendor event cache.
                if (level == null) {
                    val cached = passiveCache[key]
                    if (cached != null) {
                        if (nowMs - cached.updatedAtMs <= PASSIVE_CACHE_STALE_MS) {
                            level = cached.percent
                            source = cached.source
                        } else {
                            // I14: evict stale BLE/passive cache so bounded re-probe can refresh it.
                            passiveCache.remove(key)
                            lastBleProbeAt.remove(key)
                        }
                    }
                }

                // Priority 2: Bounded on-demand BLE GATT 0x180F/0x2A19 ONLY when LE transport is active.
                if (level == null && allowBoundedBleFallback && isLeConnected(device)) {
                    val lastProbe = lastBleProbeAt[key] ?: 0L
                    if (nowMs - lastProbe >= BLE_READ_COOLDOWN_MS) {
                        lastBleProbeAt[key] = nowMs
                        val blePct = readBleBatteryBounded(appContext, device)
                        if (blePct != null) {
                            level = blePct
                            source = BatteryDataSource.BT_BLE_GATT_BAS
                            passiveCache[key] = CachedBtLevel(blePct, source, nowMs)
                        }
                    }
                }

                BatteryDeviceSnapshot(
                    ephemeralDeviceKey = key,
                    isLocalPhone = false,
                    deviceType = deviceType,
                    displayName = displayName,
                    batteryLevel = level,
                    isCharging = null,
                    isConnected = true,
                    source = source,
                    availability = if (level != null) BatteryAvailability.AVAILABLE else BatteryAvailability.UNKNOWN,
                    lastUpdatedEpochMs = nowMs
                )
            }
        } catch (_: SecurityException) {
            clearCachedPeripherals()
            return ReadResult(permissionGranted = false, bluetoothEnabled = false, devices = emptyList())
        }

        DebugLogger.d(
            TAG,
            "enumerated connected=${results.size} withBattery=${results.count { it.batteryLevel != null }}"
        )
        return ReadResult(permissionGranted = true, bluetoothEnabled = true, devices = results)
    }

    fun clearCachedPeripherals() {
        passiveCache.clear()
        lastBleProbeAt.clear()
    }

    private fun supportsTransportIsConnected(): Boolean =
        Build.VERSION.SDK_INT >= 37 || Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1

    @SuppressLint("MissingPermission")
    private fun enumerateConnectedDevices(
        context: Context,
        btManager: BluetoothManager,
        adapter: android.bluetooth.BluetoothAdapter,
        allowBlockingProxyLookup: Boolean
    ): List<BluetoothDevice> {
        val byAddress = LinkedHashMap<String, BluetoothDevice>()

        // 1. Public API 36.1 / 37 BluetoothDevice.isConnected(transport) across bonded devices (I12).
        if (supportsTransportIsConnected()) {
            runCatching {
                adapter.bondedDevices.orEmpty().forEach { d ->
                    val bredr = runCatching { d.isConnected(BluetoothDevice.TRANSPORT_BREDR) }.getOrDefault(false)
                    val le = runCatching { d.isConnected(BluetoothDevice.TRANSPORT_LE) }.getOrDefault(false)
                    if (bredr || le) {
                        synchronized(byAddress) { byAddress[d.address] = d }
                    }
                }
            }
        }

        // 2. Synchronous GATT connected devices.
        runCatching {
            btManager.getConnectedDevices(BluetoothProfile.GATT).forEach { d ->
                synchronized(byAddress) { byAddress.putIfAbsent(d.address, d) }
            }
        }

        // 3. Profile proxies fallback (HEADSET, A2DP, LE_AUDIO, HEARING_AID).
        // CRITICAL: getProfileProxy delivers callbacks on the main Looper, so NEVER await on the
        // main thread (would deadlock & trigger ANR). Only run on background IO threads.
        val isMainThread = Looper.myLooper() == Looper.getMainLooper()
        if (!allowBlockingProxyLookup || isMainThread) {
            return synchronized(byAddress) { byAddress.values.toList() }
        }

        val profiles = listOf(
            BluetoothProfile.HEADSET,
            BluetoothProfile.A2DP,
            BluetoothProfile.LE_AUDIO,
            BluetoothProfile.HEARING_AID
        )
        for (profileId in profiles) {
            val latch = CountDownLatch(1)
            val requested = runCatching {
                adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        runCatching {
                            proxy.connectedDevices.forEach { d ->
                                synchronized(byAddress) { byAddress.putIfAbsent(d.address, d) }
                            }
                        }
                        runCatching { adapter.closeProfileProxy(profile, proxy) }
                        latch.countDown()
                    }
                    override fun onServiceDisconnected(profile: Int) {
                        latch.countDown()
                    }
                }, profileId)
            }.getOrDefault(false)
            if (requested) {
                latch.await(1000, TimeUnit.MILLISECONDS)
            }
        }

        return synchronized(byAddress) { byAddress.values.toList() }
    }

    @SuppressLint("MissingPermission")
    private fun isLeConnected(device: BluetoothDevice): Boolean =
        if (supportsTransportIsConnected()) {
            runCatching { device.isConnected(BluetoothDevice.TRANSPORT_LE) }.getOrDefault(false)
        } else {
            false
        }

    private fun readSystemCachedBatteryLevel(device: BluetoothDevice): Int? = try {
        val method = BluetoothDevice::class.java.getMethod("getBatteryLevel")
        (method.invoke(device) as? Int)?.takeIf { it in 0..100 }
    } catch (_: Throwable) {
        null
    }

    @SuppressLint("MissingPermission")
    private fun readBleBatteryBounded(context: Context, device: BluetoothDevice): Int? {
        val latch = CountDownLatch(1)
        val result = AtomicReference<Int?>(null)
        var gattRef: BluetoothGatt? = null

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED) {
                    latch.countDown()
                    return
                }
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    val discovered = try {
                        gatt.discoverServices()
                    } catch (_: SecurityException) {
                        false
                    }
                    if (!discovered) {
                        latch.countDown()
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    latch.countDown()
                    return
                }
                val ch = gatt.getService(UUID_BATTERY_SERVICE)?.getCharacteristic(UUID_BATTERY_LEVEL)
                val readStarted = try {
                    ch != null && gatt.readCharacteristic(ch)
                } catch (_: SecurityException) {
                    false
                }
                if (!readStarted) {
                    latch.countDown()
                }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS && value.isNotEmpty()) {
                    val pct = value[0].toInt() and 0xFF
                    if (pct in 0..100) result.set(pct)
                }
                latch.countDown()
            }
        }

        try {
            @Suppress("DEPRECATION")
            gattRef = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            if (gattRef != null) {
                latch.await(BLE_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            }
        } catch (_: Throwable) {
            // Bounded best-effort read; never crash widget update.
        } finally {
            runCatching { gattRef?.disconnect() }
            runCatching { gattRef?.close() }
        }
        return result.get()
    }
}
