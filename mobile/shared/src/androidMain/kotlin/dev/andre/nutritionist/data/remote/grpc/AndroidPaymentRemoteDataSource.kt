package dev.andre.nutritionist.data.remote.grpc

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import com.google.protobuf.WireFormat
import dev.andre.nutritionist.data.remote.PaymentRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.interceptors.UnifiedGrpcClientInterceptor
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachSubscription
import dev.andre.nutritionist.domain.model.CoachSubscriptionStatus
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PaymentProvider
import dev.andre.nutritionist.domain.model.PaymentReceipt
import dev.andre.nutritionist.domain.model.PaymentSettings
import dev.andre.nutritionist.domain.model.PlanPurchase
import dev.andre.nutritionist.domain.model.UserId
import io.grpc.CallOptions
import io.grpc.Channel
import io.grpc.MethodDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Оплата планов и подписки на тренера: сообщения кодируются [PaymentWire], по сети идут готовые байты. */
class AndroidPaymentRemoteDataSource(
    private val channel: Channel,
    private val dispatchers: CoroutineDispatchers,
) : PaymentRemoteDataSource {

    override suspend fun settings(): Result<PaymentSettings> = call {
        PaymentWire.settings(channel.unaryCall(settingsMethod, ByteArray(0)))
    }

    override suspend fun buyPlan(
        planId: MealPlanTemplateId,
        receipt: PaymentReceipt,
        key: IdempotencyKey,
    ): Result<PlanPurchase> = call {
        val request = PaymentWire.write { output ->
            output.writeString(1, planId.raw)
            output.writeEnum(2, PaymentWire.providerNumber(receipt.provider))
            output.writeString(3, receipt.token)
        }
        PaymentWire.purchase(channel.unaryCall(buyPlanMethod, request, withKey(key)))
    }

    override suspend fun subscription(coachId: UserId): Result<CoachSubscription> = call {
        val request = PaymentWire.write { output -> output.writeString(1, coachId.raw) }
        PaymentWire.subscription(channel.unaryCall(getSubscriptionMethod, request))
    }

    override suspend fun subscribe(
        coachId: UserId,
        receipt: PaymentReceipt,
        key: IdempotencyKey,
    ): Result<CoachSubscription> = call {
        val request = PaymentWire.write { output ->
            output.writeString(1, coachId.raw)
            output.writeEnum(2, PaymentWire.providerNumber(receipt.provider))
            output.writeString(3, receipt.token)
        }
        PaymentWire.subscription(channel.unaryCall(subscribeMethod, request, withKey(key)))
    }

    override suspend fun setAutoRenew(coachId: UserId, autoRenew: Boolean): Result<CoachSubscription> = call {
        val request = PaymentWire.write { output ->
            output.writeString(1, coachId.raw)
            output.writeBool(2, autoRenew)
        }
        PaymentWire.subscription(channel.unaryCall(autoRenewMethod, request))
    }

    /** Один ключ на попытку оплаты: повтор после обрыва сети не спишет деньги второй раз. */
    private fun withKey(key: IdempotencyKey): CallOptions =
        CallOptions.DEFAULT.withOption(UnifiedGrpcClientInterceptor.IDEMPOTENCY_KEY_CALL_OPTION, key.raw)

    private suspend inline fun <T> call(crossinline block: suspend () -> T): Result<T> =
        withContext(dispatchers.io) {
            try {
                Result.success(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                // Сервер версии 1.3 ещё не умеет оплату: для телефона это «оплата пока недоступна».
                val unsupported = io.grpc.Status.fromThrowable(failure).code == io.grpc.Status.Code.UNIMPLEMENTED
                Result.failure(
                    if (unsupported) DomainError.NetworkUnavailable("Payments are not on the server yet", failure)
                    else GrpcErrorMapper.map(failure),
                )
            }
        }

    private companion object {
        const val RECIPES = "com.budgetntr.recipe.v1.RecipeAiService"

        val settingsMethod = method("GetPaymentSettings")
        val buyPlanMethod = method("BuyMealPlan")
        val getSubscriptionMethod = method("GetCoachSubscription")
        val subscribeMethod = method("SubscribeCoach")
        val autoRenewMethod = method("SetCoachSubscriptionAutoRenew")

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

/** Разбор сообщений оплаты из recipe.proto (PaymentSettingsProto, BuyMealPlanResponse, CoachSubscriptionProto). */
internal object PaymentWire {

    fun providerNumber(provider: PaymentProvider): Int = when (provider) {
        PaymentProvider.RUSTORE -> 1
        PaymentProvider.GOOGLE_PLAY -> 2
        PaymentProvider.YOOKASSA -> 3
        PaymentProvider.TEST -> 4
    }

    fun settings(bytes: ByteArray): PaymentSettings {
        // mutable by design: поля сообщения собираются по мере чтения
        var enabled = false
        var testMode = false
        var commission = 0
        var price = 0L
        read(bytes) { input, field, tag ->
            when (field) {
                1 -> enabled = input.readBool()
                2 -> testMode = input.readBool()
                3 -> commission = input.readInt32()
                4 -> price = input.readInt64()
                else -> input.skipField(tag)
            }
        }
        return PaymentSettings(enabled, testMode, commission, Money(price))
    }

    fun purchase(bytes: ByteArray): PlanPurchase {
        // mutable by design: поля сообщения собираются по мере чтения
        var title = ""
        var amount = 0L
        var commission = 0L
        var seller = 0L
        read(bytes) { input, field, tag ->
            when (field) {
                1 -> read(input.readByteArray()) { order, orderField, orderTag ->
                    when (orderField) {
                        5 -> amount = order.readInt64()
                        6 -> commission = order.readInt64()
                        7 -> seller = order.readInt64()
                        else -> order.skipField(orderTag)
                    }
                }
                2 -> title = input.readString()
                else -> input.skipField(tag)
            }
        }
        return PlanPurchase(title, Money(amount), Money(commission), Money(seller))
    }

    fun subscription(bytes: ByteArray): CoachSubscription {
        // mutable by design: поля сообщения собираются по мере чтения
        var coachId = ""
        var status = CoachSubscriptionStatus.NONE
        var active = false
        var autoRenew = false
        var price = 0L
        var periodEnd: Instant? = null
        read(bytes) { input, field, tag ->
            when (field) {
                1 -> coachId = input.readString()
                2 -> status = when (input.readEnum()) {
                    2 -> CoachSubscriptionStatus.ACTIVE
                    3 -> CoachSubscriptionStatus.EXPIRED
                    else -> CoachSubscriptionStatus.NONE
                }
                3 -> active = input.readBool()
                4 -> autoRenew = input.readBool()
                5 -> price = input.readInt64()
                7 -> periodEnd = timestamp(input.readByteArray())
                else -> input.skipField(tag)
            }
        }
        return CoachSubscription(UserId(coachId), status, active, autoRenew, Money(price), periodEnd)
    }

    private fun timestamp(bytes: ByteArray): Instant {
        // mutable by design: поля сообщения собираются по мере чтения
        var seconds = 0L
        var nanos = 0
        read(bytes) { input, field, tag ->
            when (field) {
                1 -> seconds = input.readInt64()
                2 -> nanos = input.readInt32()
                else -> input.skipField(tag)
            }
        }
        return Instant.fromEpochSeconds(seconds, nanos)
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
        val buffer = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(buffer)
        block(output)
        output.flush()
        return buffer.toByteArray()
    }
}
