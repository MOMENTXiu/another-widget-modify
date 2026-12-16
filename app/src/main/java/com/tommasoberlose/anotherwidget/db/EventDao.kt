package com.tommasoberlose.anotherwidget.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface EventDao {
    @Query("DELETE FROM events")
    fun deleteAll()

    @Insert
    fun insertAll(events: List<EventEntity>)

    @Query("SELECT * FROM event_sync_state WHERE singletonId = ${EventSyncStateEntity.SINGLETON_ID} LIMIT 1")
    fun getSyncState(): EventSyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertSyncState(state: EventSyncStateEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertSyncStateIfAbsent(state: EventSyncStateEntity): Long

    @Query(
        """
        UPDATE event_sync_state
        SET selectedInstanceId = :instanceId,
            selectedStartDate = :startDate,
            selectedEventId = :eventId
        WHERE singletonId = ${EventSyncStateEntity.SINGLETON_ID}
        """
    )
    fun updateSelectionColumns(instanceId: Long, startDate: Long, eventId: Long): Int

    @Transaction
    fun updateSelection(instanceId: Long, startDate: Long, eventId: Long) {
        val updated = updateSelectionColumns(instanceId, startDate, eventId)
        if (updated == 0) {
            val inserted = insertSyncStateIfAbsent(
                EventSyncStateEntity(
                    hasSynced = false,
                    selectedInstanceId = instanceId,
                    selectedStartDate = startDate,
                    selectedEventId = eventId
                )
            )
            if (inserted == -1L) {
                updateSelectionColumns(instanceId, startDate, eventId)
            }
        }
    }

    @Transaction
    fun replaceAll(events: List<EventEntity>) {
        deleteAll()
        if (events.isNotEmpty()) {
            insertAll(events)
        }
        val current = getSyncState()
        upsertSyncState(
            (current ?: EventSyncStateEntity()).copy(hasSynced = true)
        )
    }

    @Transaction
    fun replaceAllWithSelection(
        events: List<EventEntity>,
        selectedInstanceId: Long,
        selectedStartDate: Long,
        selectedEventId: Long
    ) {
        deleteAll()
        if (events.isNotEmpty()) {
            insertAll(events)
        }
        upsertSyncState(
            EventSyncStateEntity(
                hasSynced = true,
                selectedInstanceId = selectedInstanceId,
                selectedStartDate = selectedStartDate,
                selectedEventId = selectedEventId
            )
        )
    }

    @Transaction
    fun clearAllSynced() {
        deleteAll()
        upsertSyncState(
            EventSyncStateEntity(
                hasSynced = true,
                selectedInstanceId = EventSyncStateEntity.NO_SELECTION,
                selectedStartDate = EventSyncStateEntity.NO_SELECTION,
                selectedEventId = EventSyncStateEntity.NO_SELECTION
            )
        )
    }

    @Query("SELECT * FROM events WHERE eventID = :eventId ORDER BY rowId ASC LIMIT 1")
    fun findFirstByEventId(eventId: Long): EventEntity?

    @Query("SELECT * FROM events WHERE id = :instanceId AND startDate = :startDate ORDER BY rowId ASC LIMIT 1")
    fun findByOccurrence(instanceId: Long, startDate: Long): EventEntity?

    @Query("SELECT * FROM events WHERE endDate > :now ORDER BY rowId ASC")
    fun getFutureEvents(now: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE endDate > :now AND startDate <= :limit ORDER BY rowId ASC")
    fun getEventsWithinLimit(now: Long, limit: Long): List<EventEntity>
}
