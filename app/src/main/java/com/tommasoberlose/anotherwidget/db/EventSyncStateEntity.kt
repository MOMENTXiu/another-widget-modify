package com.tommasoberlose.anotherwidget.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tracks calendar sync completion and the active occurrence cursor atomically alongside [EventEntity].
 *
 * - [hasSynced] distinguishes an uninitialized Room DB after Realm->Room upgrade (false) from a
 *   confirmed-empty calendar sync (true), preventing premature clearing of legacy cursor prefs.
 * - [selectedInstanceId] + [selectedStartDate] disambiguate repeating event occurrences that share
 *   the same [selectedEventId].
 */
@Entity(tableName = "event_sync_state")
data class EventSyncStateEntity(
    @PrimaryKey
    val singletonId: Int = SINGLETON_ID,
    val hasSynced: Boolean = false,
    val selectedInstanceId: Long = NO_SELECTION,
    val selectedStartDate: Long = NO_SELECTION,
    val selectedEventId: Long = NO_SELECTION
) {
    companion object {
        const val SINGLETON_ID = 1
        const val NO_SELECTION = -1L
    }
}
