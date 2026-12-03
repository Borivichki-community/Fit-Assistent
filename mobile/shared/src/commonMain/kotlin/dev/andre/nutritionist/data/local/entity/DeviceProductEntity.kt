package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity

/**
 * Продукт на устройстве: свой (в том числе ещё не дошедший до сервера) или снимок чужого, который лежит
 * в дневнике, плане или избранном и должен открываться без сети.
 */
@Entity(tableName = "device_products", primaryKeys = ["id"])
data class DeviceProductEntity(
    @Embedded val card: FavoriteProductEntity,
    @ColumnInfo(name = "region_id") val regionId: String? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: String,
    /** false — сервер ещё не знает карточку, при отправке её нужно создать. */
    @ColumnInfo(name = "is_on_server") val isOnServer: Boolean,
)
