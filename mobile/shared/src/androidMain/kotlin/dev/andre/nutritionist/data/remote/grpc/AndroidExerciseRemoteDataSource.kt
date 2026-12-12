package dev.andre.nutritionist.data.remote.grpc

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import com.google.protobuf.WireFormat
import dev.andre.nutritionist.data.remote.CardMarks
import dev.andre.nutritionist.data.remote.ExerciseRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.ExerciseSourceFilter
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import io.grpc.Channel
import io.grpc.MethodDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Карточки упражнений: сообщения кодируются [ExerciseWire], по сети идут готовые байты. */
class AndroidExerciseRemoteDataSource(
    private val channel: Channel,
    private val dispatchers: CoroutineDispatchers,
) : ExerciseRemoteDataSource {

    override suspend fun search(
        query: String,
        source: ExerciseSourceFilter,
        kind: ExerciseKind?,
        pageSize: Int,
    ): Result<List<ExerciseCard>> = call {
        val request = ExerciseWire.write { output ->
            if (query.isNotBlank()) output.writeString(1, query)
            val filter = when (source) {
                ExerciseSourceFilter.ALL -> 0
                ExerciseSourceFilter.SYSTEM -> 1
                ExerciseSourceFilter.MINE -> 2
                ExerciseSourceFilter.COMMUNITY -> 3
            }
            if (filter != 0) output.writeEnum(2, filter)
            kind?.let { output.writeEnum(3, ExerciseWire.kindNumber(it)) }
            output.writeInt32(4, pageSize)
        }
        ExerciseWire.repeated(channel.unaryCall(searchMethod, request), 1).map(ExerciseWire::card)
    }

    override suspend fun get(id: ExerciseCardId): Result<ExerciseCard> = call {
        ExerciseWire.exerciseResponse(channel.unaryCall(getMethod, ExerciseWire.idRequest(id.raw)))
    }

    override suspend fun save(card: ExerciseCard): Result<ExerciseCard> = call {
        val request = ExerciseWire.write { output -> output.writeByteArray(1, ExerciseWire.encode(card)) }
        ExerciseWire.exerciseResponse(channel.unaryCall(saveMethod, request))
    }

    override suspend fun delete(id: ExerciseCardId): Result<Unit> = call {
        channel.unaryCall(deleteMethod, ExerciseWire.idRequest(id.raw))
        Unit
    }

    override suspend fun publish(id: ExerciseCardId, visibility: ContentVisibility): Result<ExerciseCard> = call {
        val request = ExerciseWire.write { output ->
            output.writeString(1, id.raw)
            output.writeEnum(2, ExerciseWire.visibilityNumber(visibility))
        }
        ExerciseWire.exerciseResponse(channel.unaryCall(publishMethod, request))
    }

    override suspend fun setLike(id: ExerciseCardId, active: Boolean): Result<CardMarks> = call {
        val request = ExerciseWire.write { output ->
            output.writeString(1, id.raw)
            output.writeEnum(2, LIKE_MARK)
            if (active) output.writeBool(3, true)
        }
        ExerciseWire.marks(channel.unaryCall(markMethod, request))
    }

    override suspend fun setPhoto(id: ExerciseCardId, jpeg: ByteArray?): Result<ExerciseCard> = call {
        val request = ExerciseWire.write { output ->
            output.writeString(1, id.raw)
            if (jpeg != null && jpeg.isNotEmpty()) output.writeByteArray(2, jpeg)
        }
        ExerciseWire.exerciseResponse(channel.unaryCall(setImageMethod, request))
    }

    override suspend fun photo(imageId: ImageId): Result<ByteArray> = call {
        var content = ByteArray(0) // mutable by design: накапливается при разборе
        ExerciseWire.read(channel.unaryCall(getImageMethod, ExerciseWire.idRequest(imageId.raw))) { input, field, tag ->
            if (field == 1) content = input.readByteArray() else input.skipField(tag)
        }
        content
    }

    private suspend inline fun <T> call(crossinline block: suspend () -> T): Result<T> =
        withContext(dispatchers.io) {
            try {
                Result.success(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                // Сервер прежней версии ещё не знает упражнений: для приложения это как временно нет связи,
                // свои карточки ждут отправки, а каталог показывает упражнения на телефоне.
                val unsupported = io.grpc.Status.fromThrowable(failure).code == io.grpc.Status.Code.UNIMPLEMENTED
                Result.failure(
                    if (unsupported) DomainError.NetworkUnavailable("Exercise cards are not on the server yet", failure)
                    else GrpcErrorMapper.map(failure),
                )
            }
        }

    private companion object {
        const val RECIPES = "com.budgetntr.recipe.v1.RecipeAiService"
        const val LIKE_MARK = 1

        val searchMethod = method("SearchExercises")
        val getMethod = method("GetExercise")
        val saveMethod = method("SaveExercise")
        val deleteMethod = method("DeleteExercise")
        val publishMethod = method("PublishExercise")
        val markMethod = method("SetExerciseMark")
        val setImageMethod = method("SetExerciseImage")
        val getImageMethod = method("GetExerciseImage")

        fun method(name: String): MethodDescriptor<ByteArray, ByteArray> =
            MethodDescriptor.newBuilder<ByteArray, ByteArray>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(RECIPES, name))
                .setRequestMarshaller(Bytes)
                .setResponseMarshaller(Bytes)
                .build()
    }

    private object Bytes : MethodDescriptor.Marshaller<ByteArray> {
        override fun stream(value: ByteArray): InputStream = ByteArrayInputStream(value)

        override fun parse(stream: InputStream): ByteArray = stream.readBytes()
    }
}

/** Кодирование карточки упражнения (ExerciseProto) в формате Protobuf. */
internal object ExerciseWire {

    fun encode(card: ExerciseCard): ByteArray = write { output ->
        output.writeString(1, card.id.raw)
        card.originId?.let { output.writeString(4, it.raw) }
        output.writeString(5, card.title)
        if (card.description.isNotBlank()) output.writeString(6, card.description)
        if (card.instructions.isNotBlank()) output.writeString(7, card.instructions)
        output.writeEnum(8, kindNumber(card.kind))
        if (card.muscleGroup.isNotBlank()) output.writeString(9, card.muscleGroup)
        if (card.met != 0.0) output.writeDouble(10, card.met)
        if (card.defaultSets != 0) output.writeInt32(11, card.defaultSets)
        if (card.defaultReps != 0) output.writeInt32(12, card.defaultReps)
        if (card.defaultMinutes != 0) output.writeInt32(13, card.defaultMinutes)
    }

    fun card(bytes: ByteArray): ExerciseCard {
        var card = ExerciseCard(id = ExerciseCardId(""), title = "") // mutable by design: накапливается при разборе
        read(bytes) { input, field, tag ->
            card = when (field) {
                1 -> card.copy(id = ExerciseCardId(input.readString()))
                2 -> card.copy(authorType = authorType(input.readString()))
                3 -> card.copy(authorId = input.readString().takeIf { it.isNotBlank() }?.let(::UserId))
                4 -> card.copy(originId = input.readString().takeIf { it.isNotBlank() }?.let(::ExerciseCardId))
                5 -> card.copy(title = input.readString())
                6 -> card.copy(description = input.readString())
                7 -> card.copy(instructions = input.readString())
                8 -> card.copy(kind = kind(input.readEnum()))
                9 -> card.copy(muscleGroup = input.readString())
                10 -> card.copy(met = input.readDouble())
                11 -> card.copy(defaultSets = input.readInt32())
                12 -> card.copy(defaultReps = input.readInt32())
                13 -> card.copy(defaultMinutes = input.readInt32())
                14 -> card.copy(visibility = visibility(input.readEnum()))
                15 -> card.copy(likesCount = input.readInt32())
                16 -> card.copy(copiesCount = input.readInt32())
                17 -> card.copy(imageId = input.readString().takeIf { it.isNotBlank() }?.let(::ImageId))
                18 -> card.copy(version = input.readInt64())
                else -> card.also { input.skipField(tag) }
            }
        }
        return card
    }

    fun exerciseResponse(bytes: ByteArray): ExerciseCard =
        repeated(bytes, 1).firstOrNull()?.let(::card) ?: error("Server returned no exercise")

    fun marks(bytes: ByteArray): CardMarks {
        var marks = CardMarks(0, 0) // mutable by design: накапливается при разборе
        read(bytes) { input, field, tag ->
            marks = when (field) {
                1 -> marks.copy(likes = input.readInt32())
                2 -> marks.copy(copies = input.readInt32())
                else -> marks.also { input.skipField(tag) }
            }
        }
        return marks
    }

    fun idRequest(id: String): ByteArray = write { output -> output.writeString(1, id) }

    fun kindNumber(kind: ExerciseKind): Int = when (kind) {
        ExerciseKind.STRENGTH -> 1
        ExerciseKind.CARDIO -> 2
        ExerciseKind.MOBILITY -> 3
    }

    fun visibilityNumber(visibility: ContentVisibility): Int = when (visibility) {
        ContentVisibility.UNSPECIFIED -> 0
        ContentVisibility.PRIVATE -> 1
        ContentVisibility.LINK_ONLY -> 2
        ContentVisibility.PUBLIC -> 3
    }

    private fun kind(number: Int): ExerciseKind = when (number) {
        2 -> ExerciseKind.CARDIO
        3 -> ExerciseKind.MOBILITY
        else -> ExerciseKind.STRENGTH
    }

    private fun visibility(number: Int): ContentVisibility = when (number) {
        1 -> ContentVisibility.PRIVATE
        2 -> ContentVisibility.LINK_ONLY
        3 -> ContentVisibility.PUBLIC
        else -> ContentVisibility.UNSPECIFIED
    }

    private fun authorType(name: String): RecipeAuthorType =
        RecipeAuthorType.entries.firstOrNull { it.name == name } ?: RecipeAuthorType.USER

    fun repeated(bytes: ByteArray, number: Int): List<ByteArray> = buildList {
        read(bytes) { input, field, tag ->
            if (field == number) add(input.readByteArray()) else input.skipField(tag)
        }
    }

    inline fun read(bytes: ByteArray, onField: (CodedInputStream, Int, Int) -> Unit) {
        val input = CodedInputStream.newInstance(bytes)
        while (true) {
            val tag = input.readTag()
            if (tag == 0) break
            onField(input, WireFormat.getTagFieldNumber(tag), tag)
        }
    }

    inline fun write(block: (CodedOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        block(output)
        output.flush()
        return bytes.toByteArray()
    }
}
