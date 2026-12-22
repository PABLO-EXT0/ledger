package com.daygroups.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

const val VIB_DEFAULT = 0
const val VIB_ON = 1
const val VIB_OFF = 2

const val REC_GROUP = 0 // rings on the group's days
const val REC_CUSTOM = 1 // rings on customDaysMask (still inside the group's date window)
const val REC_ONCE = 2 // rings once on oneTimeEpochDay

@Entity(tableName = "alarm_groups")
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val enabled: Boolean = true,
    val alwaysActive: Boolean = true,
    /** Inclusive epoch-day bounds, used only when alwaysActive == false. */
    val startEpochDay: Long? = null,
    val endEpochDay: Long? = null,
    /** bit0 = Monday ... bit6 = Sunday */
    val daysMask: Int = 0,
    val soundUri: String? = null,
    val vibration: Int = VIB_DEFAULT,
    val sortOrder: Int = 0,
    /** Epoch millis of the last time the group was switched on; the newest wins an exclusive day. */
    val activatedAt: Long = 0,
    /** Epoch millis when moved to trash, null = live. */
    val deletedAt: Long? = null,
    val shiftMinutes: Int = 0,
    val shiftEpochDay: Long? = null
)

@Entity(
    tableName = "alarms",
    foreignKeys = [ForeignKey(
        entity = GroupEntity::class,
        parentColumns = ["id"],
        childColumns = ["groupId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("groupId")]
)
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val hour: Int,
    val minute: Int,
    /** Belongs to the group day but rings after midnight, i.e. on the following calendar day. */
    val nextDay: Boolean = false,
    val label: String = "",
    val enabled: Boolean = true,
    val soundUri: String? = null,
    /** null = inherit from group, otherwise VIB_ON / VIB_OFF */
    val vibration: Int? = null,
    val snoozeMinutes: Int = 10,
    val recurrence: Int = REC_GROUP,
    /** bit0 = Monday ... bit6 = Sunday, used when recurrence == REC_CUSTOM. */
    val customDaysMask: Int = 0,
    val oneTimeEpochDay: Long? = null,
    /** Epoch seconds of the single occurrence to skip; only ever equals one trigger, so it expires by itself. */
    val skipTrigger: Long? = null,
    /** Epoch millis when moved to trash (a group delete stamps its alarms with the same value), null = live. */
    val deletedAt: Long? = null
) {
    val sortKey: Int get() = (if (nextDay) 1440 else 0) + hour * 60 + minute
}

/** A temporary alarm with no group. It rings once on [day] and is deleted when the day it rang is over. */
@Entity(tableName = "day_alarms")
data class DayAlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    /** Epoch day it is due to ring. */
    val day: Long,
    /** Epoch millis it was last set; settles a clock time that happens twice. */
    val setAt: Long,
    /** Epoch day it first rang, null until then. */
    val firedDay: Long? = null,
    /** Epoch millis of a pending snooze. */
    val snoozeAt: Long? = null,
    /** Stopped, or reported as missed: deleted once its day is over. */
    val done: Boolean = false,
    val missed: Boolean = false,
    /** Epoch millis when moved to trash, null = live. */
    val deletedAt: Long? = null
)
