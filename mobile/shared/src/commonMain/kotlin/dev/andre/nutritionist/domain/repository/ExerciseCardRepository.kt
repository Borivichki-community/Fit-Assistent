package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.ExerciseSourceFilter
import kotlinx.coroutines.flow.Flow

/**
 * Карточки упражнений: сначала устройство, потом сервер. Свои карточки и избранное работают без связи,
 * изменения уходят на сервер, когда она появится.
 */
interface ExerciseCardRepository {
    /** Карточки на устройстве: свои, избранные и уже открытые. */
    fun observeCards(): Flow<List<ExerciseCard>>

    /** Поиск на сервере; без связи — среди карточек на устройстве. */
    suspend fun search(query: String, source: ExerciseSourceFilter, kind: ExerciseKind?): Result<List<ExerciseCard>>

    suspend fun get(id: ExerciseCardId): Result<ExerciseCard>

    /** Создаёт или меняет свою карточку. */
    suspend fun save(card: ExerciseCard): Result<ExerciseCard>

    suspend fun delete(id: ExerciseCardId): Result<Unit>

    suspend fun publish(id: ExerciseCardId, visibility: ContentVisibility): Result<ExerciseCard>

    /** «Нравится» и избранное — одна отметка, как у блюд. */
    suspend fun setFavorite(card: ExerciseCard, favorite: Boolean): Result<ExerciseCard>

    /** Своя копия чужой карточки: её можно менять, оригинал получает отметку копии. */
    suspend fun copyToMine(card: ExerciseCard): Result<ExerciseCard>

    suspend fun setPhoto(id: ExerciseCardId, jpeg: ByteArray?): Result<ExerciseCard>

    suspend fun photo(card: ExerciseCard): Result<ByteArray>

    /** Досылает отложенные изменения. */
    suspend fun syncPending(): Result<Unit>
}
