package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/** Копия уведомления тренера или клиента. [isHidden] — пользователь удалил его из своего списка. */
@Entity(tableName = "inbox_events", primaryKeys = ["user_id", "event_id"])
data class InboxEventEntity(
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "event_id") val eventId: String,
    val type: String,
    @ColumnInfo(name = "link_id") val linkId: String,
    @ColumnInfo(name = "coach_id") val coachId: String,
    @ColumnInfo(name = "student_id") val studentId: String,
    @ColumnInfo(name = "actor_id") val actorId: String,
    @ColumnInfo(name = "plan_title") val planTitle: String,
    val note: String,
    @ColumnInfo(name = "created_at_epoch") val createdAtEpoch: Long,
    @ColumnInfo(name = "counterpart_name") val counterpartName: String?,
    @ColumnInfo(name = "is_hidden") val isHidden: Boolean = false,
)
