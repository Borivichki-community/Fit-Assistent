package dev.andre.nutritionist.data.remote.grpc

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import dev.andre.nutritionist.data.local.MarkedCardType
import dev.andre.nutritionist.data.local.PendingCardMark
import dev.andre.nutritionist.domain.repository.CardMarkKind
import io.grpc.ManagedChannel
import io.grpc.MethodDescriptor
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Все три метода отметок принимают одинаковый запрос; счётчики из ответа приложению здесь не нужны. */
class AndroidCardMarkGrpcServiceClient(
    private val channel: ManagedChannel,
) : CardMarkGrpcServiceClient {

    override suspend fun send(mark: PendingCardMark) {
        val method = when (mark.type) {
            MarkedCardType.PRODUCT -> productMethod
            MarkedCardType.RECIPE -> recipeMethod
            MarkedCardType.MEAL_PLAN -> mealPlanMethod
        }
        try {
            channel.unaryCall(method, mark)
        } catch (e: StatusException) {
            throw GrpcErrorMapper.map(e)
        } catch (e: StatusRuntimeException) {
            throw GrpcErrorMapper.map(e)
        }
    }

    internal companion object {
        private const val CATALOG = "nutritionist.catalog.v1.CatalogService"
        private const val RECIPES = "com.budgetntr.recipe.v1.RecipeAiService"

        /** Поля SetProductMarkRequest, SetRecipeMarkRequest и SetMealPlanMarkRequest. */
        val requestMarshaller = object : MethodDescriptor.Marshaller<PendingCardMark> {
            override fun stream(value: PendingCardMark): InputStream {
                val bytes = ByteArrayOutputStream()
                val output = CodedOutputStream.newInstance(bytes)
                output.writeString(1, value.cardId)
                output.writeEnum(
                    2,
                    when (value.kind) {
                        CardMarkKind.LIKE -> 1
                        CardMarkKind.COPY -> 2
                    },
                )
                if (value.active) output.writeBool(3, true)
                output.flush()
                return ByteArrayInputStream(bytes.toByteArray())
            }

            override fun parse(stream: InputStream): PendingCardMark =
                throw UnsupportedOperationException("The client only sends card marks")
        }

        private val responseMarshaller = object : MethodDescriptor.Marshaller<Unit> {
            override fun stream(value: Unit): InputStream = ByteArrayInputStream(ByteArray(0))

            override fun parse(stream: InputStream) {
                val input = CodedInputStream.newInstance(stream)
                while (true) {
                    val tag = input.readTag()
                    if (tag == 0) break
                    input.skipField(tag)
                }
            }
        }

        private val productMethod = method(CATALOG, "SetProductMark")
        private val recipeMethod = method(RECIPES, "SetRecipeMark")
        private val mealPlanMethod = method(RECIPES, "SetMealPlanMark")

        private fun method(service: String, name: String): MethodDescriptor<PendingCardMark, Unit> =
            MethodDescriptor.newBuilder<PendingCardMark, Unit>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(service, name))
                .setRequestMarshaller(requestMarshaller)
                .setResponseMarshaller(responseMarshaller)
                .build()
    }
}
