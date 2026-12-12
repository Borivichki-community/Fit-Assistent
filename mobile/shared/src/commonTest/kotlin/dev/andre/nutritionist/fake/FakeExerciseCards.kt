package dev.andre.nutritionist.fake

import dev.andre.nutritionist.data.local.dao.ExerciseCardDao
import dev.andre.nutritionist.data.local.entity.ExerciseCardEntity
import dev.andre.nutritionist.data.remote.CardMarks
import dev.andre.nutritionist.data.remote.ExerciseRemoteDataSource
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.ExerciseSourceFilter
import dev.andre.nutritionist.domain.model.ImageId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeExerciseCardDao : ExerciseCardDao {
    val rows = MutableStateFlow<Map<String, ExerciseCardEntity>>(emptyMap())

    override fun observeAll(): Flow<List<ExerciseCardEntity>> = rows.map { all -> all.values.filterNot { it.pendingDelete } }
    override suspend fun getAllOnce(): List<ExerciseCardEntity> = rows.value.values.filterNot { it.pendingDelete }
    override suspend fun getById(id: String): ExerciseCardEntity? = rows.value[id]
    override suspend fun getPending(): List<ExerciseCardEntity> =
        rows.value.values.filter { it.pendingSync || it.pendingDelete || it.favoritePending }
    override suspend fun upsert(entity: ExerciseCardEntity) {
        rows.value = rows.value + (entity.id to entity)
    }
    override suspend fun upsertAll(entities: List<ExerciseCardEntity>) = entities.forEach { upsert(it) }
    override suspend fun delete(id: String) {
        rows.value = rows.value - id
    }
}

/** Сервер карточек упражнений в памяти; [online] = false — связи нет. */
class FakeExerciseRemote : ExerciseRemoteDataSource {
    var online = true
    val cards = mutableMapOf<String, ExerciseCard>()
    val likes = mutableSetOf<String>()

    private fun <T> net(block: () -> T): Result<T> =
        if (online) runCatching(block) else Result.failure(DomainError.NetworkUnavailable("offline"))

    override suspend fun search(query: String, source: ExerciseSourceFilter, kind: ExerciseKind?, pageSize: Int) =
        net { cards.values.filter { query.isBlank() || it.title.contains(query, ignoreCase = true) } }

    override suspend fun get(id: ExerciseCardId) = net { cards[id.raw] ?: throw DomainError.NotFound("Exercise", id.raw) }

    override suspend fun save(card: ExerciseCard) = net {
        val saved = card.copy(version = (cards[card.id.raw]?.version ?: 0L) + 1, isPendingSync = false)
        cards[card.id.raw] = saved
        saved
    }

    override suspend fun delete(id: ExerciseCardId) = net { cards.remove(id.raw); Unit }

    override suspend fun publish(id: ExerciseCardId, visibility: ContentVisibility) = net {
        val card = requireNotNull(cards[id.raw]).copy(visibility = visibility)
        cards[id.raw] = card
        card
    }

    override suspend fun setLike(id: ExerciseCardId, active: Boolean) = net {
        if (active) likes += id.raw else likes -= id.raw
        CardMarks(likes.count { it == id.raw }, 0)
    }

    override suspend fun setPhoto(id: ExerciseCardId, jpeg: ByteArray?) = net { requireNotNull(cards[id.raw]) }

    override suspend fun photo(imageId: ImageId) = net { ByteArray(0) }
}
