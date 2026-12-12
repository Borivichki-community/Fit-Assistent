package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Карточка упражнения на устройстве: свои карточки работают без связи, найденные открываются снова. */
@Entity(tableName = "exercise_cards")
data class ExerciseCardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val kind: String,
    @ColumnInfo(name = "muscle_group") val muscleGroup: String,
    val description: String,
    val instructions: String,
    val met: Double,
    @ColumnInfo(name = "default_sets") val defaultSets: Int,
    @ColumnInfo(name = "default_reps") val defaultReps: Int,
    @ColumnInfo(name = "default_minutes") val defaultMinutes: Int,
    @ColumnInfo(name = "author_type") val authorType: String,
    @ColumnInfo(name = "author_id") val authorId: String?,
    @ColumnInfo(name = "origin_id") val originId: String?,
    val visibility: String,
    @ColumnInfo(name = "likes_count") val likesCount: Int,
    @ColumnInfo(name = "copies_count") val copiesCount: Int,
    @ColumnInfo(name = "image_id") val imageId: String?,
    val version: Long,
    /** Изменение ещё не дошло до сервера. */
    @ColumnInfo(name = "pending_sync") val pendingSync: Boolean,
    /** Удалена на устройстве, удаление ждёт отправки. */
    @ColumnInfo(name = "pending_delete", defaultValue = "0") val pendingDelete: Boolean = false,
    /** Отмечена «нравится»: лежит в избранных упражнениях. */
    @ColumnInfo(name = "is_favorite", defaultValue = "0") val isFavorite: Boolean = false,
    /** Отметку «нравится» ещё надо отправить на сервер. */
    @ColumnInfo(name = "favorite_pending", defaultValue = "0") val favoritePending: Boolean = false,
)
