package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Фон шапки своей карточки тренера на телефоне.
 * [pendingPicture] — своя картинка, выбранная без связи: хранится здесь, пока не уйдёт на сервер.
 */
@Entity(tableName = "coach_covers")
class CoachCoverEntity(
    @PrimaryKey val userId: String,
    val cover: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val pendingPicture: ByteArray? = null,
    @ColumnInfo(defaultValue = "0") val pendingSync: Boolean = false,
)
