package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.ExerciseCardDao
import dev.andre.nutritionist.data.local.entity.ExerciseCardEntity
import dev.andre.nutritionist.data.remote.ExerciseRemoteDataSource
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.ExerciseSourceFilter
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.isPendingUpload
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ExerciseCardRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import dev.andre.nutritionist.data.local.ExerciseSeed
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class ExerciseCardRepositoryImpl(
    private val dao: ExerciseCardDao,
    private val remote: ExerciseRemoteDataSource,
    private val dispatchers: CoroutineDispatchers,
    private val userIdProvider: UserIdProvider,
    private val syncScheduler: SyncScheduler? = null,
) : ExerciseCardRepository {

    override fun observeCards(): Flow<List<ExerciseCard>> =
        dao.observeAll()
            .onStart { ensureSeeded() }
            .map { rows -> rows.map { it.toDomain() }.filter { it.isVisibleToSession() } }
            .flowOn(dispatchers.io)

    override suspend fun search(
        query: String,
        source: ExerciseSourceFilter,
        kind: ExerciseKind?,
    ): Result<List<ExerciseCard>> = withContext(dispatchers.io) {
        remote.search(query, source, kind)
            .map { found -> found.map { keep(it) } }
            .recoverCatching { error ->
                if (error is CancellationException) throw error
                if (error !is DomainError.NetworkUnavailable) throw error
                // Без связи ищем среди карточек на устройстве.
                ensureSeeded()
                val me = userIdProvider.getUserId()
                dao.getAllOnce().map { it.toDomain() }
                    .filter { it.isVisibleToSession() }
                    .filter { kind == null || it.kind == kind }
                    .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) || it.muscleGroup.contains(query.trim(), ignoreCase = true) }
                    .filter { card ->
                        when (source) {
                            ExerciseSourceFilter.ALL -> true
                            ExerciseSourceFilter.SYSTEM -> card.authorType == RecipeAuthorType.SYSTEM
                            ExerciseSourceFilter.MINE -> me != null && card.authorId == me
                            ExerciseSourceFilter.COMMUNITY -> card.authorType != RecipeAuthorType.SYSTEM && card.authorId != me
                        }
                    }
            }
    }

    override suspend fun get(id: ExerciseCardId): Result<ExerciseCard> = withContext(dispatchers.io) {
        val local = dao.getById(id.raw)?.toDomain()
        if (local?.isPendingSync == true) return@withContext Result.success(local)
        // Карточка на устройстве не ждёт молчащий сервер дольше пары секунд.
        val fetched = if (local != null) {
            withTimeoutOrNull(LOCAL_FIRST_MILLIS) { remote.get(id) } ?: Result.failure(DomainError.NetworkUnavailable("timeout"))
        } else {
            remote.get(id)
        }
        fetched.map { keep(it) }.recoverCatching { error ->
            if (error is CancellationException) throw error
            if (error is DomainError.NotFound) dao.delete(id.raw)
            local ?: throw error
        }
    }

    override suspend fun save(card: ExerciseCard): Result<ExerciseCard> = withContext(dispatchers.io) {
        runCatching {
            val me = requireNotNull(userIdProvider.getUserId()) { "Войдите в аккаунт" }
            val previous = dao.getById(card.id.raw)
            val draft = card.copy(
                authorId = card.authorId ?: me,
                // Изменённая опубликованная карточка снимается с публикации, как на сервере.
                visibility = if (previous != null && card.visibility == ContentVisibility.PUBLIC) ContentVisibility.PRIVATE else card.visibility,
                isFavorite = previous?.isFavorite ?: card.isFavorite,
            )
            dao.upsert(draft.toEntity(pending = true))
            // Карточка уже на телефоне: молчащий сервер не держит экран дольше пары секунд, остальное досылается.
            val sent = withTimeoutOrNull(LOCAL_FIRST_MILLIS) { remote.save(draft) }
                ?: Result.failure(DomainError.NetworkUnavailable("timeout"))
            sent.fold(
                onSuccess = { keep(it) },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    if (error !is DomainError.NetworkUnavailable) throw error
                    syncScheduler?.scheduleDiarySync()
                    draft.copy(isPendingSync = true)
                },
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun delete(id: ExerciseCardId): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val local = dao.getById(id.raw)
            // Карточка, не дошедшая до сервера, удаляется сразу.
            if (local != null && local.pendingSync && local.version == 0L) {
                dao.delete(id.raw)
                return@runCatching
            }
            remote.delete(id).fold(
                onSuccess = { dao.delete(id.raw) },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    when (error) {
                        is DomainError.NotFound -> dao.delete(id.raw)
                        is DomainError.NetworkUnavailable -> {
                            local?.let { dao.upsert(it.copy(pendingDelete = true)) }
                            syncScheduler?.scheduleDiarySync()
                        }
                        else -> throw error
                    }
                },
            )
            Unit
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun publish(id: ExerciseCardId, visibility: ContentVisibility): Result<ExerciseCard> =
        withContext(dispatchers.io) {
            // Публикацию проверяет сервер, поэтому сначала его ответ.
            syncPending()
            remote.publish(id, visibility).map { keep(it) }
        }

    override suspend fun setFavorite(card: ExerciseCard, favorite: Boolean): Result<ExerciseCard> =
        withContext(dispatchers.io) {
            runCatching {
                val stored = dao.getById(card.id.raw) ?: card.toEntity(pending = false)
                val own = card.authorId != null && card.authorId == userIdProvider.getUserId()
                // Своя карточка в избранном не считается отметкой: сервер её не засчитывает автору.
                val marked = stored.copy(isFavorite = favorite, favoritePending = !own)
                dao.upsert(marked)
                if (!own) {
                    remote.setLike(card.id, favorite).onSuccess { marks ->
                        dao.upsert(marked.copy(likesCount = marks.likes, copiesCount = marks.copies, favoritePending = false))
                    }.onFailure { error ->
                        if (error is CancellationException) throw error
                        syncScheduler?.scheduleDiarySync()
                    }
                }
                requireNotNull(dao.getById(card.id.raw)).toDomain()
            }.onFailure { if (it is CancellationException) throw it }
        }

    override suspend fun copyToMine(card: ExerciseCard): Result<ExerciseCard> {
        val me = userIdProvider.getUserId() ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        val copy = card.copy(
            id = ExerciseCardId.generate(),
            originId = card.id.takeIf { card.authorId != me },
            authorId = me,
            authorType = RecipeAuthorType.USER,
            visibility = ContentVisibility.PRIVATE,
            likesCount = 0,
            copiesCount = 0,
            imageId = null,
            version = 0L,
            isFavorite = false,
        )
        return save(copy)
    }

    override suspend fun setPhoto(id: ExerciseCardId, jpeg: ByteArray?): Result<ExerciseCard> =
        withContext(dispatchers.io) {
            syncPending()
            remote.setPhoto(id, jpeg).map { keep(it) }
        }

    override suspend fun photo(card: ExerciseCard): Result<ByteArray> {
        val imageId: ImageId = card.imageId ?: return Result.failure(DomainError.NotFound("ExercisePhoto", card.id.raw))
        return remote.photo(imageId)
    }

    override suspend fun syncPending(): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            for (pending in dao.getPending()) {
                val card = pending.toDomain()
                when {
                    pending.pendingDelete -> remote.delete(card.id).fold(
                        onSuccess = { dao.delete(card.id.raw) },
                        onFailure = { if (it is DomainError.NotFound) dao.delete(card.id.raw) else throw it },
                    )
                    pending.pendingSync -> keep(remote.save(card).getOrThrow())
                    pending.favoritePending -> remote.setLike(card.id, pending.isFavorite).getOrThrow().let { marks ->
                        dao.upsert(pending.copy(likesCount = marks.likes, copiesCount = marks.copies, favoritePending = false))
                    }
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    /** Системные упражнения кладутся на телефон один раз: каталог работает с первого запуска и без связи. */
    private suspend fun ensureSeeded() {
        val missing = ExerciseSeed.cards.filter { dao.getById(it.id.raw) == null }
        if (missing.isNotEmpty()) dao.upsertAll(missing.map { it.toEntity(pending = false) })
    }

    /**
     * Ответ сервера ложится на устройство; отметка «нравится», ожидающие изменения и ещё не отправленное фото
     * сохраняются: сервер о таком фото пока не знает, а список показывает фото только из карточки на телефоне.
     */
    private suspend fun keep(card: ExerciseCard): ExerciseCard {
        val previous = dao.getById(card.id.raw)
        val pendingPhoto = previous?.imageId?.let(::ImageId)?.takeIf { it.isPendingUpload }
        val merged = card.copy(isFavorite = previous?.isFavorite ?: false, imageId = pendingPhoto ?: card.imageId)
        dao.upsert(merged.toEntity(pending = false).copy(favoritePending = previous?.favoritePending ?: false))
        return merged
    }

    /** Кэш общий для аккаунтов на телефоне: чужие личные карточки другому аккаунту не показываются. */
    private fun ExerciseCard.isVisibleToSession(): Boolean {
        val me: UserId? = userIdProvider.getUserId()
        return visibility == ContentVisibility.PUBLIC || authorType == RecipeAuthorType.SYSTEM ||
            authorId == null || authorId == me || isFavorite
    }

    private fun ExerciseCardEntity.toDomain(): ExerciseCard = ExerciseCard(
        id = ExerciseCardId(id),
        title = title,
        kind = ExerciseKind.entries.firstOrNull { it.name == kind } ?: ExerciseKind.STRENGTH,
        muscleGroup = muscleGroup,
        description = description,
        instructions = instructions,
        met = met,
        defaultSets = defaultSets,
        defaultReps = defaultReps,
        defaultMinutes = defaultMinutes,
        authorType = RecipeAuthorType.entries.firstOrNull { it.name == authorType } ?: RecipeAuthorType.USER,
        authorId = authorId?.let(::UserId),
        originId = originId?.let(::ExerciseCardId),
        visibility = ContentVisibility.entries.firstOrNull { it.name == visibility } ?: ContentVisibility.PRIVATE,
        likesCount = likesCount,
        copiesCount = copiesCount,
        imageId = imageId?.let(::ImageId),
        version = version,
        isPendingSync = pendingSync,
        isFavorite = isFavorite,
    )

    private fun ExerciseCard.toEntity(pending: Boolean) = ExerciseCardEntity(
        id = id.raw,
        title = title,
        kind = kind.name,
        muscleGroup = muscleGroup,
        description = description,
        instructions = instructions,
        met = met,
        defaultSets = defaultSets,
        defaultReps = defaultReps,
        defaultMinutes = defaultMinutes,
        authorType = authorType.name,
        authorId = authorId?.raw,
        originId = originId?.raw,
        visibility = visibility.name,
        likesCount = likesCount,
        copiesCount = copiesCount,
        imageId = imageId?.raw,
        version = version,
        pendingSync = pending,
        isFavorite = isFavorite,
    )

    private companion object {
        const val LOCAL_FIRST_MILLIS = 2_000L
    }
}
