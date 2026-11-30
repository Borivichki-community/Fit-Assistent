package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/** Замеры дня на устройстве: свои (в том числе ещё не отправленные) или полученные замеры клиента. */
@Entity(tableName = "progress_entries", primaryKeys = ["user_id", "day"])
data class ProgressEntryEntity(
    @ColumnInfo(name = "user_id") val userId: String,
    /** Дата в формате ISO, поэтому сортировка строк совпадает с сортировкой по датам. */
    val day: String,
    @ColumnInfo(name = "weight_kg") val weightKg: Double?,
    @ColumnInfo(name = "waist_cm") val waistCm: Double?,
    @ColumnInfo(name = "hips_cm") val hipsCm: Double?,
    @ColumnInfo(name = "chest_cm") val chestCm: Double?,
    val comment: String,
    @ColumnInfo(name = "sync_status") val syncStatus: String,
)
