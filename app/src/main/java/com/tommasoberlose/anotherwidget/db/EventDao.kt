package com.tommasoberlose.anotherwidget.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface EventDao {
    @Query("DELETE FROM events")
    fun deleteAll()

    @Insert
    fun insertAll(events: List<EventEntity>)

    @Transaction
    fun replaceAll(events: List<EventEntity>) {
        deleteAll()
        if (events.isNotEmpty()) {
            insertAll(events)
        }
    }

    @Query("SELECT * FROM events WHERE eventID = :eventId ORDER BY rowId ASC LIMIT 1")
    fun findFirstByEventId(eventId: Long): EventEntity?

    @Query("SELECT * FROM events WHERE endDate > :now ORDER BY rowId ASC")
    fun getFutureEvents(now: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE endDate > :now AND startDate <= :limit ORDER BY rowId ASC")
    fun getEventsWithinLimit(now: Long, limit: Long): List<EventEntity>
}
