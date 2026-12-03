package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.andre.nutritionist.data.local.entity.FavoriteProductEntity
import dev.andre.nutritionist.domain.auth.UserIdProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** «Избранное» вошедшего пользователя. */
interface FavoriteProductDao {
    suspend fun upsert(entity: FavoriteProductEntity)

    suspend fun deleteById(id: String)

    fun observeAll(): Flow<List<FavoriteProductEntity>>

    fun isFavorite(id: String): Flow<Boolean>

    suspend fun existsById(id: String): Boolean

    suspend fun getById(id: String): FavoriteProductEntity?
}

@Dao
interface FavoriteProductRoomDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteProductEntity)

    @Query("DELETE FROM favorite_products WHERE owner_id = :owner AND id = :id")
    suspend fun deleteById(owner: String, id: String)

    @Query("SELECT * FROM favorite_products WHERE owner_id = :owner ORDER BY saved_at DESC")
    fun observeAll(owner: String): Flow<List<FavoriteProductEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_products WHERE owner_id = :owner AND id = :id)")
    fun isFavorite(owner: String, id: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_products WHERE owner_id = :owner AND id = :id)")
    suspend fun existsById(owner: String, id: String): Boolean

    @Query("SELECT * FROM favorite_products WHERE owner_id = :owner AND id = :id LIMIT 1")
    suspend fun getById(owner: String, id: String): FavoriteProductEntity?

    /** Сохранённое прежней версией без владельца достаётся тому, кто вошёл первым. */
    @Query("UPDATE OR REPLACE favorite_products SET owner_id = :owner WHERE owner_id = ''")
    suspend fun claimUnowned(owner: String)
}

/** Каждый запрос ограничен вошедшим пользователем; подписки открываются заново после смены аккаунта. */
class OwnedFavoriteProductDao(
    private val room: FavoriteProductRoomDao,
    private val users: UserIdProvider,
) : FavoriteProductDao {
    private suspend fun owner(): String {
        val id = users.getUserId()?.raw.orEmpty()
        if (id.isNotEmpty()) room.claimUnowned(id)
        return id
    }

    override suspend fun upsert(entity: FavoriteProductEntity) {
        val owner = owner()
        room.upsert(entity.copy(ownerId = owner))
    }

    override suspend fun deleteById(id: String) = room.deleteById(owner(), id)

    override fun observeAll(): Flow<List<FavoriteProductEntity>> = flow { emitAll(room.observeAll(owner())) }

    override fun isFavorite(id: String): Flow<Boolean> = flow { emitAll(room.isFavorite(owner(), id)) }

    override suspend fun existsById(id: String): Boolean = room.existsById(owner(), id)

    override suspend fun getById(id: String): FavoriteProductEntity? = room.getById(owner(), id)
}
