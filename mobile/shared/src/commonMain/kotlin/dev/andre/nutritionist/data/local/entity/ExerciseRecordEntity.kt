package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Упражнение дня на устройстве; [userId] - владелец, чужие записи не читаются. */
@Entity(tableName = "exercise_records", indices = [Index(value = ["user_id", "day"])])
data class ExerciseRecordEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    /** Дата в формате ISO. */
    val day: String,
    val name: String,
    val minutes: Int,
    @ColumnInfo(name = "calories_burned") val caloriesBurned: Int,
    val source: String,
)
