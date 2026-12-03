package dev.andre.nutritionist.diary.grpc.client

import com.budgetntr.proto.recipe.v1.CheckCoachAccessRequest
import com.budgetntr.proto.recipe.v1.CheckCoachAccessResponse
import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpcKt
import dev.andre.nutritionist.diary.config.DiaryClientProperties
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import io.grpc.Status
import io.grpc.StatusRuntimeException
import io.grpc.inprocess.InProcessChannelBuilder
import io.grpc.inprocess.InProcessServerBuilder
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Timeout(30)
class RecipeAccessClientTest {
    private val recipe = SlowStartingRecipe()
    private val serverName = InProcessServerBuilder.generateName()
    private val server =
        InProcessServerBuilder
            .forName(serverName)
            .addService(recipe)
            .build()
            .start()
    private val channel = InProcessChannelBuilder.forName(serverName).build()
    private val client =
        RecipeAccessClient(
            channel,
            DiaryClientProperties(
                clients =
                    DiaryClientProperties.Clients(
                        recipe = DiaryClientProperties.RecipeClient(deadline = Duration.ofMillis(500)),
                    ),
            ),
            CircuitBreakerRegistry.ofDefaults(),
        )

    @AfterEach
    fun shutdown() {
        channel.shutdownNow().awaitTermination(5, TimeUnit.SECONDS)
        server.shutdownNow().awaitTermination(5, TimeUnit.SECONDS)
    }

    @Test
    fun `a first call that misses its deadline is repeated once and succeeds`() {
        recipe.unansweredCalls = 1

        val allowed = runBlocking { client.checkCoachAccess("coach-1", "student-1") }

        assertTrue(allowed)
        assertEquals(2, recipe.calls.get())
    }

    @Test
    fun `a service that stays silent is asked twice and access is refused`() {
        recipe.unansweredCalls = Int.MAX_VALUE

        val failure = assertThrows(StatusRuntimeException::class.java) { runBlocking { client.checkCoachAccess("coach-1", "student-1") } }

        assertEquals(Status.Code.UNAVAILABLE, failure.status.code)
        assertEquals(2, recipe.calls.get())
    }

    @Test
    fun `a refusal is not repeated`() {
        recipe.refusal = Status.PERMISSION_DENIED

        assertThrows(StatusRuntimeException::class.java) { runBlocking { client.checkCoachAccess("coach-1", "student-1") } }

        assertEquals(1, recipe.calls.get())
    }

    private class SlowStartingRecipe : RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineImplBase() {
        val calls = AtomicInteger()

        @Volatile var unansweredCalls = 0

        @Volatile var refusal: Status? = null

        override suspend fun checkCoachAccess(request: CheckCoachAccessRequest): CheckCoachAccessResponse {
            val number = calls.incrementAndGet()
            refusal?.let { throw it.asException() }
            if (number <= unansweredCalls) awaitCancellation()
            return CheckCoachAccessResponse
                .newBuilder()
                .setHasAccess(true)
                .setCanViewDiary(true)
                .build()
        }
    }
}
