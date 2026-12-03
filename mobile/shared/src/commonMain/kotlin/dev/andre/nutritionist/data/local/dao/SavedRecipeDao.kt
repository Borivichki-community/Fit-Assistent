package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.andre.nutritionist.data.local.entity.SavedRecipeEntity
import dev.andre.nutritionist.domain.auth.UserIdProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** «Избранное» вошедшего пользователя. */
interface SavedRecipeDao {
    suspend fun upsert(entity: SavedRecipeEntity)

    suspend fun deleteById(id: String)

    fun observeAll(): Flow<List<SavedRecipeEntity>>

    fun isFavorite(id: String): Flow<Boolean>

    suspend fun existsById(id: String): Boolean

    suspend fun getById(id: String): SavedRecipeEntity?
}

@Dao
interface SavedRecipeRoomDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedRecipeEntity)

    @Query("DELETE FROM saved_recipes WHERE owner_id = :owner AND id = :id")
    suspend fun deleteById(owner: String, id: String)

    @Query("SELECT * FROM saved_recipes WHERE owner_id = :owner ORDER BY saved_at DESC")
    fun observeAll(owner: String): Flow<List<SavedRecipeEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_recipes WHERE owner_id = :owner AND id = :id)")
    fun isFavorite(owner: String, id: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_recipes WHERE owner_id = :owner AND id = :id)")
    suspend fun existsById(owner: String, id: String): Boolean

    @Query("SELECT * FROM saved_recipes WHERE owner_id = :owner AND id = :id LIMIT 1")
    suspend fun getById(owner: String, id: String): SavedRecipeEntity?

    /** Сохранённое прежней версией без владельца достаётся тому, кто вошёл первым. */
    @Query("UPDATE OR REPLACE saved_recipes SET owner_id = :owner WHERE owner_id = ''")
    suspend fun claimUnowned(owner: String)
}

/** Каждый запрос ограничен вошедшим пользователем; подписки открываются заново после смены аккаунта. */
class OwnedSavedRecipeDao(
    private val room: SavedRecipeRoomDao,
    private val users: UserIdProvider,
) : SavedRecipeDao {
    private suspend fun owner(): String {
        val id = users.getUserId()?.raw.orEmpty()
        if (id.isNotEmpty()) room.claimUnowned(id)
        return id
    }

    override suspend fun upsert(entity: SavedRecipeEntity) {
        val owner = owner()
        room.upsert(entity.copy(ownerId = owner))
    }

    override suspend fun deleteById(id: String) = room.deleteById(owner(), id)

    override fun observeAll(): Flow<List<SavedRecipeEntity>> = flow { emitAll(room.observeAll(owner())) }

    override fun isFavorite(id: String): Flow<Boolean> = flow { emitAll(room.isFavorite(owner(), id)) }

    override suspend fun existsById(id: String): Boolean = room.existsById(owner(), id)

    override suspend fun getById(id: String): SavedRecipeEntity? = room.getById(owner(), id)
}
