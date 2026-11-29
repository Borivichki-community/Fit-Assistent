package dev.andre.nutritionist.profile.client

import com.budgetntr.proto.recipe.v1.CheckCoachAccessRequest
import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpcKt
import dev.andre.nutritionist.profile.grpc.security.AuthContext
import io.github.resilience4j.circuitbreaker.CallNotPermittedException
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import io.github.resilience4j.kotlin.circuitbreaker.executeSuspendFunction
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

@Component
class RecipeCoachAccessClient(
    @Qualifier(RecipeClientConfiguration.RECIPE_CHANNEL) private val channel: ManagedChannel,
    private val properties: RecipeClientProperties,
    circuitBreakers: CircuitBreakerRegistry,
) : CoachAccessChecker {
    private val logger = LoggerFactory.getLogger(RecipeCoachAccessClient::class.java)
    private val stub = RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub(channel)
    private val circuitBreaker = circuitBreakers.circuitBreaker(CIRCUIT_BREAKER)

    override suspend fun canViewClientData(
        coach: AuthContext,
        clientId: String,
    ): Boolean {
        val coachId = checkNotNull(coach.userId) { "Authenticated coach required" }
        val headers =
            Metadata().apply {
                put(USER_ID_HEADER, coachId)
                put(ROLES_HEADER, coach.roles.joinToString(","))
                if (properties.devBypass) put(DEV_BYPASS_HEADER, "true")
            }
        val request =
            CheckCoachAccessRequest
                .newBuilder()
                .setCoachId(coachId)
                .setStudentId(clientId)
                .build()
        return try {
            val response =
                circuitBreaker.executeSuspendFunction {
                    retryOnce {
                        stub
                            .withDeadlineAfter(properties.deadline.toMillis(), TimeUnit.MILLISECONDS)
                            .checkCoachAccess(request, headers)
                    }
                }
            response.hasAccess && response.canViewDiary
        } catch (blocked: CallNotPermittedException) {
            throw unavailable(blocked)
        } catch (failure: StatusException) {
            throw unavailable(failure)
        } catch (failure: StatusRuntimeException) {
            throw unavailable(failure)
        }
    }

    /**
     * После простоя или рестарта дедлайн первого вызова уходит на установку соединения и прогрев получателя.
     * Проверка только читает данные, поэтому при таком сбое выполняется ровно одна повторная попытка.
     */
    private suspend fun <T> retryOnce(call: suspend () -> T): T =
        try {
            call()
        } catch (failure: StatusException) {
            if (failure.status.code !in RETRYABLE_CODES) throw failure
            logger.info("Retrying coach access check after {}", failure.status.code)
            call()
        }

    /** Соединение устанавливается при старте, чтобы первый запрос не тратил на него свой дедлайн. */
    @EventListener(ApplicationReadyEvent::class)
    fun connect() {
        channel.getState(true)
    }

    /** Без подтверждения доступа данные клиента не отдаются: сбой проверки — это отказ, а не разрешение. */
    private fun unavailable(cause: Exception): StatusRuntimeException {
        logger.warn("Coach access check failed: {}", cause.message)
        return Status.UNAVAILABLE
            .withDescription("Coach access cannot be checked right now")
            .withCause(cause)
            .asRuntimeException()
    }

    private companion object {
        const val CIRCUIT_BREAKER = "profile-recipe-access"
        val RETRYABLE_CODES = setOf(Status.Code.DEADLINE_EXCEEDED, Status.Code.UNAVAILABLE)
        val USER_ID_HEADER: Metadata.Key<String> = Metadata.Key.of("x-user-id", Metadata.ASCII_STRING_MARSHALLER)
        val ROLES_HEADER: Metadata.Key<String> = Metadata.Key.of("x-user-roles", Metadata.ASCII_STRING_MARSHALLER)
        val DEV_BYPASS_HEADER: Metadata.Key<String> = Metadata.Key.of("x-dev-bypass", Metadata.ASCII_STRING_MARSHALLER)
    }
}
