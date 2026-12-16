package com.tommasoberlose.anotherwidget.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tommasoberlose.anotherwidget.models.Event

@Entity(
    tableName = "events",
    indices = [
        Index(value = ["eventID"]),
        Index(value = ["endDate"]),
        Index(value = ["startDate", "endDate"])
    ]
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true)
    val rowId: Long = 0,
    val id: Long,
    val eventID: Long,
    val title: String,
    val startDate: Long,
    val endDate: Long,
    val calendarID: Int,
    val allDay: Boolean,
    val address: String,
    val selfAttendeeStatus: Int,
    val availability: Int
) {
    fun toModel(): Event = Event(
        id = id,
        eventID = eventID,
        title = title,
        startDate = startDate,
        endDate = endDate,
        calendarID = calendarID,
        allDay = allDay,
        address = address,
        selfAttendeeStatus = selfAttendeeStatus,
        availability = availability
    )

    companion object {
        fun fromModel(event: Event): EventEntity = EventEntity(
            id = event.id,
            eventID = event.eventID,
            title = event.title,
            startDate = event.startDate,
            endDate = event.endDate,
            calendarID = event.calendarID,
            allDay = event.allDay,
            address = event.address,
            selfAttendeeStatus = event.selfAttendeeStatus,
            availability = event.availability
        )
    }
}
