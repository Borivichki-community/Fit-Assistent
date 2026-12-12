package dev.andre.nutritionist.data.remote.grpc

import dev.andre.nutritionist.data.remote.WorkoutRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.ExerciseSource
import dev.andre.nutritionist.domain.model.UserId
import io.grpc.Channel
import io.grpc.MethodDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import java.io.ByteArrayInputStream
import java.io.InputStream

/** Тренировки дня в сервисе дневника: сообщения кодируются вручную, по сети идут готовые байты. */
class AndroidWorkoutRemoteDataSource(
    private val channel: Channel,
    private val dispatchers: CoroutineDispatchers,
) : WorkoutRemoteDataSource {

    override suspend fun save(record: ExerciseRecord, client: UserId?): Result<Unit> = call {
        val request = ExerciseWire.write { output ->
            output.writeByteArray(1, encode(record))
            client?.let { output.writeString(TARGET_FIELD, it.raw) }
        }
        channel.unaryCall(saveMethod, request)
        Unit
    }

    override suspend fun delete(id: ExerciseRecordId, client: UserId?): Result<Unit> = call {
        val request = ExerciseWire.write { output ->
            output.writeString(1, id.raw)
            client?.let { output.writeString(TARGET_FIELD, it.raw) }
        }
        channel.unaryCall(deleteMethod, request)
        Unit
    }

    override suspend fun list(from: LocalDate, to: LocalDate, client: UserId?): Result<List<ExerciseRecord>> = call {
        val request = ExerciseWire.write { output ->
            output.writeString(1, from.toString())
            output.writeString(2, to.toString())
            client?.let { output.writeString(TARGET_FIELD, it.raw) }
        }
        ExerciseWire.repeated(channel.unaryCall(listMethod, request), 1).mapNotNull(::decode)
    }

    private fun encode(record: ExerciseRecord): ByteArray = ExerciseWire.write { output ->
        output.writeString(1, record.id.raw)
        output.writeString(2, record.day.toString())
        output.writeString(3, record.name)
        if (record.minutes != 0) output.writeInt32(4, record.minutes)
        if (record.caloriesBurned != 0) output.writeInt32(5, record.caloriesBurned)
        record.cardId?.let { output.writeString(6, it.raw) }
        record.sets.forEach { set ->
            output.writeByteArray(7, ExerciseWire.write { s ->
                if (set.reps != 0) s.writeInt32(1, set.reps)
                if (set.weightKg != 0.0) s.writeDouble(2, set.weightKg)
            })
        }
        output.writeString(8, record.source.name)
    }

    private fun decode(bytes: ByteArray): ExerciseRecord? {
        var id = "" // mutable by design: поля накапливаются при разборе
        var day = ""
        var name = ""
        var minutes = 0
        var calories = 0
        var cardId = ""
        val sets = mutableListOf<ExerciseSet>()
        ExerciseWire.read(bytes) { input, field, tag ->
            when (field) {
                1 -> id = input.readString()
                2 -> day = input.readString()
                3 -> name = input.readString()
                4 -> minutes = input.readInt32()
                5 -> calories = input.readInt32()
                6 -> cardId = input.readString()
                7 -> {
                    var reps = 0 // mutable by design: поля подхода
                    var weight = 0.0
                    ExerciseWire.read(input.readByteArray()) { s, f, t ->
                        when (f) {
                            1 -> reps = s.readInt32()
                            2 -> weight = s.readDouble()
                            else -> s.skipField(t)
                        }
                    }
                    sets += ExerciseSet(reps, weight)
                }
                else -> input.skipField(tag)
            }
        }
        val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
        if (id.isBlank()) return null
        return ExerciseRecord(
            id = ExerciseRecordId(id),
            day = date,
            name = name,
            minutes = minutes,
            caloriesBurned = calories,
            source = ExerciseSource.MANUAL,
            cardId = cardId.takeIf { it.isNotBlank() }?.let(::ExerciseCardId),
            sets = sets.toList(),
        )
    }

    private suspend inline fun <T> call(crossinline block: suspend () -> T): Result<T> =
        withContext(dispatchers.io) {
            try {
                Result.success(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                // Сервер прежней версии ещё не хранит тренировки: для телефона это как нет связи.
                val unsupported = io.grpc.Status.fromThrowable(failure).code == io.grpc.Status.Code.UNIMPLEMENTED
                Result.failure(
                    if (unsupported) DomainError.NetworkUnavailable("Workouts are not on the server yet", failure)
                    else GrpcErrorMapper.map(failure),
                )
            }
        }

    private companion object {
        const val DIARY = "com.budgetntr.diary.v1.DiaryService"
        const val TARGET_FIELD = 10

        val saveMethod = method("SaveWorkout")
        val deleteMethod = method("DeleteWorkout")
        val listMethod = method("ListWorkouts")

        fun method(name: String): MethodDescriptor<ByteArray, ByteArray> =
            MethodDescriptor.newBuilder<ByteArray, ByteArray>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(DIARY, name))
                .setRequestMarshaller(Bytes)
                .setResponseMarshaller(Bytes)
                .build()
    }

    private object Bytes : MethodDescriptor.Marshaller<ByteArray> {
        override fun stream(value: ByteArray): InputStream = ByteArrayInputStream(value)

        override fun parse(stream: InputStream): ByteArray = stream.readBytes()
    }
}
