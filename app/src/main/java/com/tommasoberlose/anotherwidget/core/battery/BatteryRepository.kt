package com.tommasoberlose.anotherwidget.core.battery

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Single Source of Truth (SSOT) for unified local + Bluetooth battery state.
 * All BatteryWidget instances share a single serialized snapshot to avoid duplicate OS/BLE queries.
 */
object BatteryRepository {

    private val mutex = Mutex()
    private val _snapshot = MutableStateFlow<UnifiedBatterySnapshot?>(null)
    val snapshot: StateFlow<UnifiedBatterySnapshot?> = _snapshot.asStateFlow()

    @Volatile
    private var lastVisualSignature: String = ""

    fun latestSnapshotOrNull(): UnifiedBatterySnapshot? = _snapshot.value

    /**
     * Synchronous fast read (local phone + optional cached BT state without BLE GATT I/O) suitable
     * for immediate initial rendering or UI preview. Never mutates [lastVisualSignature] or races
     * with [refresh] (I14/I15).
     */
    fun readFast(
        context: Context,
        includeBluetooth: Boolean = BatteryWidgetCoordinator.hasBluetoothDemand(context)
    ): UnifiedBatterySnapshot {
        val now = System.currentTimeMillis()
        val phone = LocalBatteryProvider.read(context, now)
        val prior = _snapshot.value
        val bt = if (includeBluetooth) {
            BluetoothBatteryProvider.readConnectedDevices(
                context = context,
                allowBoundedBleFallback = false,
                nowMs = now
            )
        } else if (prior != null && BatteryWidgetCoordinator.hasBluetoothDemand(context)) {
            // R2-I13: Preserve already-cached BT peripherals on phone-only fast/charging reads.
            BluetoothBatteryProvider.ReadResult(
                permissionGranted = prior.bluetoothPermissionGranted,
                bluetoothEnabled = prior.bluetoothEnabled,
                devices = prior.peripherals
            )
        } else {
            BluetoothBatteryProvider.ReadResult(
                permissionGranted = BluetoothBatteryProvider.hasConnectPermission(context),
                bluetoothEnabled = false,
                devices = emptyList()
            )
        }
        val snap = UnifiedBatterySnapshot(
            phone = phone,
            peripherals = bt.devices,
            bluetoothPermissionGranted = bt.permissionGranted,
            bluetoothEnabled = bt.bluetoothEnabled,
            generatedAtEpochMs = now
        )
        if (!mutex.isLocked) {
            _snapshot.value = snap
        }
        return snap
    }

    /**
     * Main-safe full refresh (local phone + Strategy A + bounded Strategy B BLE fallback on IO).
     * Returns `(snapshot, visuallyChanged)` so callers skip redundant RemoteViews IPC pushes.
     * Callers should invoke [markRendered] only after `updateAppWidget` succeeds (I15).
     */
    suspend fun refresh(
        context: Context,
        allowBoundedBleFallback: Boolean = true,
        forceMarkChanged: Boolean = false,
        includeBluetooth: Boolean = BatteryWidgetCoordinator.hasBluetoothDemand(context)
    ): Pair<UnifiedBatterySnapshot, Boolean> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val phone = LocalBatteryProvider.read(context, now)
            val bt = if (includeBluetooth) {
                BluetoothBatteryProvider.readConnectedDevices(
                    context = context,
                    allowBoundedBleFallback = allowBoundedBleFallback,
                    nowMs = now
                )
            } else {
                BluetoothBatteryProvider.ReadResult(
                    permissionGranted = BluetoothBatteryProvider.hasConnectPermission(context),
                    bluetoothEnabled = false,
                    devices = emptyList()
                )
            }
            val snap = UnifiedBatterySnapshot(
                phone = phone,
                peripherals = bt.devices,
                bluetoothPermissionGranted = bt.permissionGranted,
                bluetoothEnabled = bt.bluetoothEnabled,
                generatedAtEpochMs = now
            )
            _snapshot.value = snap
            val sig = snap.visualSignature(includeBluetooth = includeBluetooth, includeUnknownBattery = true)
            val changed = forceMarkChanged || sig != lastVisualSignature
            snap to changed
        }
    }

    /** Records the rendered visual signature ONLY after RemoteViews IPC succeeds (I15). */
    fun markRendered(snapshot: UnifiedBatterySnapshot, includeBluetooth: Boolean = true) {
        lastVisualSignature = snapshot.visualSignature(
            includeBluetooth = includeBluetooth,
            includeUnknownBattery = true
        )
    }
}
