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

    @Query("SELECT * FROM events WHERE endDate > :now ORDER BY rowId ASC")
    fun getFutureEvents(now: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE endDate > :now AND startDate <= :limit ORDER BY rowId ASC")
    fun getEventsWithinLimit(now: Long, limit: Long): List<EventEntity>
}
