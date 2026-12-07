package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.recipe.v1.CoachingEventDtoProto
import com.budgetntr.proto.recipe.v1.ListCoachingEventsResponse
import com.budgetntr.proto.recipe.v1.AssignMealPlanRequest
import com.budgetntr.proto.recipe.v1.CancelMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.ClientTargetsDtoProto
import com.budgetntr.proto.recipe.v1.CoachLinkResponse
import com.budgetntr.proto.recipe.v1.EndCoachLinkRequest
import com.budgetntr.proto.recipe.v1.EntitlementDtoProto
import com.budgetntr.proto.recipe.v1.ListMealPlanAssignmentsResponse
import com.budgetntr.proto.recipe.v1.ListMyEntitlementsResponse
import com.budgetntr.proto.recipe.v1.PlanAssignmentDtoProto
import com.budgetntr.proto.recipe.v1.PlanAssignmentResponse
import com.budgetntr.proto.recipe.v1.PlanAssignmentStatusProto
import com.budgetntr.proto.recipe.v1.RequestCoachRequest
import com.budgetntr.proto.recipe.v1.RespondMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.SetClientTargetsRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkProgressRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkRequest
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import com.google.protobuf.WireFormat
import io.grpc.Channel
import io.grpc.MethodDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Тренерские методы. Сообщения кодируются [CoachingWire], по сети идут готовые байты. */
class AndroidCoachingGrpcServiceClient(
    private val channel: Channel,
) : CoachingGrpcServiceClient {

    override suspend fun requestCoach(request: RequestCoachRequest): CoachLinkResponse =
        CoachingWire.linkResponse(channel.unaryCall(requestCoachMethod, CoachingWire.encode(request)))

    override suspend fun updateCoachLink(request: UpdateCoachLinkRequest): CoachLinkResponse =
        CoachingWire.linkResponse(channel.unaryCall(updateCoachLinkMethod, CoachingWire.encode(request)))

    override suspend fun endCoachLink(request: EndCoachLinkRequest): CoachLinkResponse =
        CoachingWire.linkResponse(channel.unaryCall(endCoachLinkMethod, CoachingWire.encode(request)))

    override suspend fun assignMealPlan(request: AssignMealPlanRequest): PlanAssignmentResponse =
        CoachingWire.assignmentResponse(channel.unaryCall(assignMethod, CoachingWire.encode(request)))

    override suspend fun respondMealPlanAssignment(request: RespondMealPlanAssignmentRequest): PlanAssignmentResponse =
        CoachingWire.assignmentResponse(channel.unaryCall(respondMethod, CoachingWire.encode(request)))

    override suspend fun cancelMealPlanAssignment(request: CancelMealPlanAssignmentRequest): PlanAssignmentResponse =
        CoachingWire.assignmentResponse(channel.unaryCall(cancelMethod, CoachingWire.encode(request)))

    override suspend fun listMealPlanAssignments(): ListMealPlanAssignmentsResponse =
        CoachingWire.assignmentsResponse(channel.unaryCall(listMethod, ByteArray(0)))

    override suspend fun listMyEntitlements(): ListMyEntitlementsResponse =
        CoachingWire.entitlementsResponse(channel.unaryCall(entitlementsMethod, ByteArray(0)))

    override suspend fun listCoachingEvents(): ListCoachingEventsResponse =
        CoachingWire.eventsResponse(channel.unaryCall(eventsMethod, ByteArray(0)))

    override suspend fun updateCoachLinkProgress(request: UpdateCoachLinkProgressRequest): CoachLinkResponse =
        CoachingWire.linkResponse(channel.unaryCall(updateCoachLinkProgressMethod, CoachingWire.encode(request)))

    override suspend fun setClientTargets(request: SetClientTargetsRequest): ClientTargetsDtoProto =
        CoachingWire.clientTargets(channel.unaryCall(setClientTargetsMethod, CoachingWire.encode(request)))

    override suspend fun getClientTargets(clientId: String): ClientTargetsDtoProto =
        CoachingWire.clientTargets(channel.unaryCall(clientTargetsMethod, CoachingWire.clientTargetsRequest(clientId)))

    private companion object {
        const val RECIPES = "com.budgetntr.recipe.v1.RecipeAiService"
        const val PROFILES = "com.budgetntr.profile.v1.ProfileService"

        val requestCoachMethod = method(RECIPES, "RequestCoach")
        val updateCoachLinkMethod = method(RECIPES, "UpdateCoachLink")
        val updateCoachLinkProgressMethod = method(RECIPES, "UpdateCoachLinkProgress")
        val setClientTargetsMethod = method(PROFILES, "SetClientTargets")
        val endCoachLinkMethod = method(RECIPES, "EndCoachLink")
        val assignMethod = method(RECIPES, "AssignMealPlan")
        val respondMethod = method(RECIPES, "RespondMealPlanAssignment")
        val cancelMethod = method(RECIPES, "CancelMealPlanAssignment")
        val listMethod = method(RECIPES, "ListMealPlanAssignments")
        val entitlementsMethod = method(RECIPES, "ListMyEntitlements")
        val eventsMethod = method(RECIPES, "ListCoachingEvents")
        val clientTargetsMethod = method(PROFILES, "GetClientTargets")

        fun method(service: String, name: String): MethodDescriptor<ByteArray, ByteArray> =
            MethodDescriptor.newBuilder<ByteArray, ByteArray>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(service, name))
                .setRequestMarshaller(BytesMarshaller)
                .setResponseMarshaller(BytesMarshaller)
                .build()
    }

    private object BytesMarshaller : MethodDescriptor.Marshaller<ByteArray> {
        override fun stream(value: ByteArray): InputStream = ByteArrayInputStream(value)

        override fun parse(stream: InputStream): ByteArray = stream.readBytes()
    }
}

/** Кодирование тренерских сообщений в формате Protobuf. */
internal object CoachingWire {

    fun encode(request: RequestCoachRequest): ByteArray = write { output ->
        output.writeText(1, request.coachId)
        if (request.canViewDiary) output.writeBool(2, true)
    }

    fun encode(request: UpdateCoachLinkRequest): ByteArray = write { output ->
        output.writeText(1, request.linkId)
        if (request.canViewDiary) output.writeBool(2, true)
    }

    fun encode(request: UpdateCoachLinkProgressRequest): ByteArray = write { output ->
        output.writeText(1, request.linkId)
        if (request.canViewProgress) output.writeBool(2, true)
    }

    fun encode(request: SetClientTargetsRequest): ByteArray = write { output ->
        output.writeText(1, request.clientId)
        if (request.targetCalories != 0) output.writeInt32(2, request.targetCalories)
        if (request.targetProteinsGrams != 0.0) output.writeDouble(3, request.targetProteinsGrams)
        if (request.targetFatsGrams != 0.0) output.writeDouble(4, request.targetFatsGrams)
        if (request.targetCarbsGrams != 0.0) output.writeDouble(5, request.targetCarbsGrams)
        if (request.reset) output.writeBool(6, true)
    }

    fun encode(request: EndCoachLinkRequest): ByteArray = write { output -> output.writeText(1, request.linkId) }

    fun encode(request: AssignMealPlanRequest): ByteArray = write { output ->
        output.writeText(1, request.linkId)
        output.writeText(2, request.planId)
        output.writeText(3, request.note)
        output.writeText(4, request.suggestedStartDate)
        request.dayOffsets.forEach { output.writeInt32(5, it) }
        if (request.placeOnDate) output.writeBool(6, true)
    }

    fun encode(request: RespondMealPlanAssignmentRequest): ByteArray = write { output ->
        output.writeText(1, request.assignmentId)
        if (request.accept) output.writeBool(2, true)
        output.writeText(3, request.startDate)
    }

    fun encode(request: CancelMealPlanAssignmentRequest): ByteArray =
        write { output -> output.writeText(1, request.assignmentId) }

    fun clientTargetsRequest(clientId: String): ByteArray = write { output -> output.writeText(1, clientId) }

    fun linkResponse(bytes: ByteArray): CoachLinkResponse =
        CoachLinkResponse(RecipeCatalogWireCodec.coachLinkFromBytes(PhotoWire.bytesField(bytes, 1)))

    fun assignmentResponse(bytes: ByteArray): PlanAssignmentResponse =
        PlanAssignmentResponse(assignment(PhotoWire.bytesField(bytes, 1)))

    fun assignmentsResponse(bytes: ByteArray): ListMealPlanAssignmentsResponse =
        ListMealPlanAssignmentsResponse(repeated(bytes, 1).map(::assignment))

    fun entitlementsResponse(bytes: ByteArray): ListMyEntitlementsResponse =
        ListMyEntitlementsResponse(repeated(bytes, 1).map(::entitlement))

    fun eventsResponse(bytes: ByteArray): ListCoachingEventsResponse =
        ListCoachingEventsResponse(repeated(bytes, 1).map(::event))

    private fun event(bytes: ByteArray): CoachingEventDtoProto {
        var value = CoachingEventDtoProto() // mutable by design: накапливается при разборе
        read(bytes) { input, field, tag ->
            value = when (field) {
                1 -> value.copy(id = input.readString())
                2 -> value.copy(type = input.readEnum())
                3 -> value.copy(linkId = input.readString())
                4 -> value.copy(coachId = input.readString())
                5 -> value.copy(studentId = input.readString())
                6 -> value.copy(actorId = input.readString())
                7 -> value.copy(planTitle = input.readString())
                8 -> value.copy(note = input.readString())
                9 -> value.copy(createdAt = RecipeCatalogWireCodec.readTimestamp(input.readByteArray()))
                else -> value.also { input.skipField(tag) }
            }
        }
        return value
    }

    fun assignment(bytes: ByteArray): PlanAssignmentDtoProto {
        var value = PlanAssignmentDtoProto() // mutable by design: накапливается при разборе
        read(bytes) { input, field, tag ->
            value = when (field) {
                1 -> value.copy(id = input.readString())
                2 -> value.copy(linkId = input.readString())
                3 -> value.copy(coachId = input.readString())
                4 -> value.copy(studentId = input.readString())
                5 -> value.copy(status = PlanAssignmentStatusProto.fromValue(input.readEnum()))
                6 -> value.copy(startDate = input.readString())
                7 -> value.copy(note = input.readString())
                8 -> value.copy(createdAt = RecipeCatalogWireCodec.readTimestamp(input.readByteArray()))
                10 -> value.copy(mealPlan = RecipeCatalogWireCodec.mealPlanTemplateFromBytes(input.readByteArray()))
                11 -> value.copy(hasAccess = input.readBool())
                12 -> value.copy(accessExpiresAt = RecipeCatalogWireCodec.readTimestamp(input.readByteArray()))
                13 -> value.copy(dayOffsets = value.dayOffsets + input.readNumbers(tag))
                else -> value.also { input.skipField(tag) }
            }
        }
        return value
    }

    private fun entitlement(bytes: ByteArray): EntitlementDtoProto {
        var value = EntitlementDtoProto() // mutable by design: накапливается при разборе
        read(bytes) { input, field, tag ->
            value = when (field) {
                1 -> value.copy(grant = RecipeCatalogWireCodec.accessGrantFromBytes(input.readByteArray()))
                2 -> value.copy(title = input.readString())
                3 -> value.copy(isActive = input.readBool())
                else -> value.also { input.skipField(tag) }
            }
        }
        return value
    }

    fun clientTargets(bytes: ByteArray): ClientTargetsDtoProto {
        var value = ClientTargetsDtoProto() // mutable by design: накапливается при разборе
        read(bytes) { input, field, tag ->
            value = when (field) {
                1 -> value.copy(clientId = input.readString())
                2 -> value.copy(goalType = input.readEnum())
                3 -> value.copy(targetCalories = input.readInt32())
                4 -> value.copy(targetProteinsGrams = input.readDouble())
                5 -> value.copy(targetFatsGrams = input.readDouble())
                6 -> value.copy(targetCarbsGrams = input.readDouble())
                7 -> value.copy(weeklyBudget = input.readDouble())
                else -> value.also { input.skipField(tag) }
            }
        }
        return value
    }

    /** Повторяющееся число приходит одним упакованным полем или по одному. */
    private fun CodedInputStream.readNumbers(tag: Int): List<Int> {
        if (tag and WIRE_TYPE_MASK != LENGTH_DELIMITED) return listOf(readInt32())
        val limit = pushLimit(readRawVarint32())
        val numbers = buildList { while (bytesUntilLimit > 0) add(readInt32()) }
        popLimit(limit)
        return numbers
    }

    private const val WIRE_TYPE_MASK = 7
    private const val LENGTH_DELIMITED = 2

    private fun repeated(bytes: ByteArray, number: Int): List<ByteArray> = buildList {
        read(bytes) { input, field, tag ->
            if (field == number) add(input.readByteArray()) else input.skipField(tag)
        }
    }

    private inline fun read(bytes: ByteArray, onField: (CodedInputStream, Int, Int) -> Unit) {
        val input = CodedInputStream.newInstance(bytes)
        while (true) {
            val tag = input.readTag()
            if (tag == 0) break
            onField(input, WireFormat.getTagFieldNumber(tag), tag)
        }
    }

    private fun CodedOutputStream.writeText(field: Int, text: String) {
        if (text.isNotEmpty()) writeString(field, text)
    }

    private inline fun write(block: (CodedOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        block(output)
        output.flush()
        return bytes.toByteArray()
    }
}
