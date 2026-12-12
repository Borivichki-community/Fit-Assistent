package dev.andre.nutritionist.data.repository

import kotlinx.coroutines.flow.onStart
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.data.local.dao.ExerciseDao
import dev.andre.nutritionist.data.local.entity.ExerciseRecordEntity
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSource
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

class ExerciseRepositoryImpl(
    private val dao: ExerciseDao,
    private val dispatchers: CoroutineDispatchers,
    private val userIdProvider: UserIdProvider,
    /** Сервер дневника: тренировки видит тренер с доступом. null — только телефон. */
    private val remote: dev.andre.nutritionist.data.remote.WorkoutRemoteDataSource? = null,
    private val syncScheduler: dev.andre.nutritionist.domain.sync.SyncScheduler? = null,
) : ExerciseRepository {

    override fun observeDay(day: LocalDate): Flow<List<ExerciseRecord>> {
        val owner = userIdProvider.getUserId()?.raw ?: return emptyFlow()
        return dao.observeDay(owner, day.toString())
            .onStart { refresh(owner, day, day) }
            .map { rows -> rows.mapNotNull { it.toDomain() } }
            .flowOn(dispatchers.io)
    }

    override suspend fun save(record: ExerciseRecord): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val owner = requireNotNull(userIdProvider.getUserId()) { "Войдите в аккаунт" }.raw
            dao.upsert(
                ExerciseRecordEntity(
                    id = record.id.raw,
                    userId = owner,
                    day = record.day.toString(),
                    name = record.name,
                    minutes = record.minutes,
                    caloriesBurned = record.caloriesBurned,
                    source = record.source.name,
                    cardId = record.cardId?.raw,
                    sets = SetsCodec.encode(record.sets),
                    pendingSync = remote != null,
                ),
            )
            send(owner, record.id.raw)
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun getRecord(id: ExerciseRecordId): ExerciseRecord? = withContext(dispatchers.io) {
        val owner = userIdProvider.getUserId()?.raw ?: return@withContext null
        dao.getById(id.raw)?.takeIf { it.userId == owner && !it.pendingDelete }?.toDomain()
    }

    override suspend fun syncPending(): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val owner = userIdProvider.getUserId()?.raw ?: return@runCatching
            dao.getPending(owner).forEach { send(owner, it.id) }
        }.onFailure { if (it is CancellationException) throw it }
    }

    /** Отправляет одну запись или её удаление; без связи она остаётся ждать фоновой синхронизации. */
    private suspend fun send(owner: String, id: String) {
        val server = remote ?: return
        val row = dao.getById(id)?.takeIf { it.userId == owner } ?: return
        val result = if (row.pendingDelete) {
            server.delete(ExerciseRecordId(id))
        } else {
            val record = row.toDomain() ?: return
            server.save(record)
        }
        result.onSuccess {
            if (row.pendingDelete) dao.deleteById(id) else dao.getById(id)?.takeIf { it == row }?.let { dao.upsert(it.copy(pendingSync = false)) }
        }.onFailure { error ->
            if (error is CancellationException) throw error
            syncScheduler?.scheduleDiarySync()
        }
    }

    /**
     * Подтягивает тренировки периода с сервера: так на телефоне видно, что поменял тренер. Записи, ждущие
     * отправки, сервер не перезаписывает; молчащий сервер не задерживает показ дольше пары секунд.
     */
    private suspend fun refresh(owner: String, from: LocalDate, to: LocalDate) {
        val server = remote ?: return
        val fetched = kotlinx.coroutines.withTimeoutOrNull(REFRESH_WAIT_MILLIS) { server.list(from, to) }?.getOrNull() ?: return
        val local = dao.getRange(owner, from.toString(), to.toString()).associateBy { it.id }
        val onServer = fetched.map { it.id.raw }.toSet()
        fetched.forEach { record ->
            val mine = local[record.id.raw]
            if (mine == null || (!mine.pendingSync && !mine.pendingDelete)) {
                dao.upsert(record.toEntity(owner))
            }
        }
        // Удалённое на сервере (например, тренером) пропадает и с телефона, если здесь нечего досылать.
        local.values.filter { it.id !in onServer && !it.pendingSync && !it.pendingDelete }.forEach { dao.deleteById(it.id) }
    }

    private fun ExerciseRecord.toEntity(owner: String) = ExerciseRecordEntity(
        id = id.raw,
        userId = owner,
        day = day.toString(),
        name = name,
        minutes = minutes,
        caloriesBurned = caloriesBurned,
        source = source.name,
        cardId = cardId?.raw,
        sets = SetsCodec.encode(sets),
    )

    override suspend fun delete(id: ExerciseRecordId): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val owner = requireNotNull(userIdProvider.getUserId()) { "Войдите в аккаунт" }.raw
            val row = dao.getById(id.raw)?.takeIf { it.userId == owner } ?: return@runCatching
            if (remote == null) {
                dao.delete(owner, id.raw)
            } else {
                dao.upsert(row.copy(pendingDelete = true))
                send(owner, id.raw)
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun lastSets(cardId: ExerciseCardId, before: LocalDate): List<ExerciseSet> =
        withContext(dispatchers.io) {
            val owner = userIdProvider.getUserId()?.raw ?: return@withContext emptyList()
            dao.lastBefore(owner, cardId.raw, before.toString())?.let { SetsCodec.decode(it.sets) }.orEmpty()
        }

    override suspend fun history(cardId: ExerciseCardId, limit: Int): List<ExerciseRecord> =
        withContext(dispatchers.io) {
            val owner = userIdProvider.getUserId()?.raw ?: return@withContext emptyList()
            dao.history(owner, cardId.raw, limit).mapNotNull { it.toDomain() }
        }

    override fun observeRange(from: LocalDate, to: LocalDate): Flow<List<ExerciseRecord>> {
        val owner = userIdProvider.getUserId()?.raw ?: return emptyFlow()
        return dao.observeRange(owner, from.toString(), to.toString())
            .map { rows -> rows.mapNotNull { it.toDomain() } }
            .flowOn(dispatchers.io)
    }

    private fun ExerciseRecordEntity.toDomain(): ExerciseRecord? {
        val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
        return ExerciseRecord(
            id = ExerciseRecordId(id),
            day = date,
            name = name,
            minutes = minutes,
            caloriesBurned = caloriesBurned,
            source = ExerciseSource.entries.firstOrNull { it.name == source } ?: ExerciseSource.MANUAL,
            cardId = cardId?.takeIf { it.isNotBlank() }?.let(::ExerciseCardId),
            sets = SetsCodec.decode(sets),
        )
    }
}

/** Подходы в одной строке: «повторы:вес;повторы:вес». Повреждённые части пропускаются. */
private const val REFRESH_WAIT_MILLIS = 2_000L

internal object SetsCodec {
    fun encode(sets: List<ExerciseSet>): String = sets.joinToString(";") { "${it.reps}:${it.weightKg}" }

    fun decode(text: String): List<ExerciseSet> = text.split(";").mapNotNull { part ->
        val reps = part.substringBefore(":").toIntOrNull() ?: return@mapNotNull null
        val weight = part.substringAfter(":", "0").toDoubleOrNull() ?: 0.0
        ExerciseSet(reps, weight)
    }
}
