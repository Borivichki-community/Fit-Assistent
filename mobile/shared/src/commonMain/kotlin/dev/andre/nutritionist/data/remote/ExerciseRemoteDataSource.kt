package dev.andre.nutritionist.data.remote

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.ExerciseSourceFilter
import dev.andre.nutritionist.domain.model.ImageId

/** Отметки карточки после изменения: «нравится» и копии. */
data class CardMarks(val likes: Int, val copies: Int)

/** Карточки упражнений на сервере (recipe-ai-service). Ошибки приходят как [dev.andre.nutritionist.domain.error.DomainError]. */
interface ExerciseRemoteDataSource {
    suspend fun search(
        query: String,
        source: ExerciseSourceFilter,
        kind: ExerciseKind?,
        pageSize: Int = 50,
    ): Result<List<ExerciseCard>>

    suspend fun get(id: ExerciseCardId): Result<ExerciseCard>

    suspend fun save(card: ExerciseCard): Result<ExerciseCard>

    suspend fun delete(id: ExerciseCardId): Result<Unit>

    suspend fun publish(id: ExerciseCardId, visibility: ContentVisibility): Result<ExerciseCard>

    suspend fun setLike(id: ExerciseCardId, active: Boolean): Result<CardMarks>

    /** null убирает фото. */
    suspend fun setPhoto(id: ExerciseCardId, jpeg: ByteArray?): Result<ExerciseCard>

    suspend fun photo(imageId: ImageId): Result<ByteArray>
}
