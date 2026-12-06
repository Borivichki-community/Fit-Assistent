package dev.andre.nutritionist.profile.grpc

import com.budgetntr.proto.profile.v1.ActivityLevelProto
import com.budgetntr.proto.profile.v1.GenderProto
import com.budgetntr.proto.profile.v1.GetClientTargetsRequest
import com.budgetntr.proto.profile.v1.GetProfileRequest
import com.budgetntr.proto.profile.v1.GoalTypeProto
import com.budgetntr.proto.profile.v1.NutritionGoalProto
import com.budgetntr.proto.profile.v1.ProfileServiceGrpcKt
import com.budgetntr.proto.profile.v1.SetClientTargetsRequest
import com.budgetntr.proto.profile.v1.UpdateProfileRequest
import dev.andre.nutritionist.profile.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.profile.client.CoachAccessChecker
import dev.andre.nutritionist.profile.grpc.interceptor.GrpcExceptionInterceptor
import dev.andre.nutritionist.profile.grpc.security.SecurityGrpcInterceptor
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.Server
import io.grpc.ServerInterceptors
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.inprocess.InProcessChannelBuilder
import io.grpc.inprocess.InProcessServerBuilder
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import java.util.UUID

@Import(ClientTargetsGrpcIntegrationTest.FakeCoaching::class)
class ClientTargetsGrpcIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var profileGrpcService: ProfileGrpcService

    @Autowired
    private lateinit var grpcExceptionInterceptor: GrpcExceptionInterceptor

    @Autowired
    private lateinit var securityGrpcInterceptor: SecurityGrpcInterceptor

    private lateinit var server: Server
    private lateinit var channel: ManagedChannel
    private lateinit var stub: ProfileServiceGrpcKt.ProfileServiceCoroutineStub

    private val clientId = "client-${UUID.randomUUID()}"

    @BeforeEach
    fun setUp() {
        val serverName = InProcessServerBuilder.generateName()
        server =
            InProcessServerBuilder
                .forName(serverName)
                .directExecutor()
                .addService(
                    ServerInterceptors.intercept(profileGrpcService, grpcExceptionInterceptor, securityGrpcInterceptor),
                ).build()
                .start()
        channel = InProcessChannelBuilder.forName(serverName).directExecutor().build()
        stub = ProfileServiceGrpcKt.ProfileServiceCoroutineStub(channel)
    }

    @AfterEach
    fun tearDown() {
        channel.shutdownNow()
        server.shutdownNow()
    }

    @Test
    fun `targets reach the client and an allowed coach but nobody else`() =
        runBlocking {
            val goal =
                NutritionGoalProto
                    .newBuilder()
                    .setTargetCalories(2100)
                    .setTargetProteinsGrams(130.0)
                    .setTargetFatsGrams(70.0)
                    .setTargetCarbsGrams(230.0)
            stub.updateProfile(
                UpdateProfileRequest
                    .newBuilder()
                    .setUserId(clientId)
                    .setHeightCm(172)
                    .setWeightKg(65.5)
                    .setGender(GenderProto.GENDER_FEMALE)
                    .setActivityLevel(ActivityLevelProto.ACTIVITY_LEVEL_MODERATE)
                    .setGoalType(GoalTypeProto.GOAL_TYPE_MAINTAIN)
                    .setWeeklyBudget(4500.0)
                    .setNutritionGoal(goal)
                    .build(),
                user(clientId),
            )
            val request = GetClientTargetsRequest.newBuilder().setClientId(clientId).build()

            for (caller in listOf(clientId, ALLOWED_COACH)) {
                val targets = stub.getClientTargets(request, user(caller))
                assertEquals(2100, targets.targetCalories)
                assertEquals(130.0, targets.targetProteinsGrams)
                assertEquals(4500.0, targets.weeklyBudget)
                assertEquals(GoalTypeProto.GOAL_TYPE_MAINTAIN, targets.goalType)
            }
            val refused = assertThrows<StatusException> { runBlocking { stub.getClientTargets(request, user("other-coach")) } }
            assertEquals(Status.Code.PERMISSION_DENIED, refused.status.code)
        }

    @Test
    fun `targets set by an allowed coach replace the calculated ones until they are reset`() =
        runBlocking {
            val goal =
                NutritionGoalProto
                    .newBuilder()
                    .setTargetCalories(2100)
                    .setTargetProteinsGrams(130.0)
                    .setTargetFatsGrams(70.0)
                    .setTargetCarbsGrams(230.0)
            val update =
                UpdateProfileRequest
                    .newBuilder()
                    .setUserId(clientId)
                    .setHeightCm(172)
                    .setWeightKg(65.5)
                    .setGender(GenderProto.GENDER_FEMALE)
                    .setActivityLevel(ActivityLevelProto.ACTIVITY_LEVEL_MODERATE)
                    .setGoalType(GoalTypeProto.GOAL_TYPE_MAINTAIN)
                    .setWeeklyBudget(4500.0)
                    .setNutritionGoal(goal)
                    .build()
            stub.updateProfile(update, user(clientId))
            val assign =
                SetClientTargetsRequest
                    .newBuilder()
                    .setClientId(clientId)
                    .setTargetCalories(1800)
                    .setTargetProteinsGrams(140.0)
                    .setTargetFatsGrams(50.0)
                    .setTargetCarbsGrams(160.0)
                    .build()

            val assigned = stub.setClientTargets(assign, user(ALLOWED_COACH))
            assertEquals(1800, assigned.targetCalories)
            assertEquals(140.0, assigned.targetProteinsGrams)

            // Клиент видит назначенные нормы в своём профиле и после собственного пересчёта.
            val own = stub.getProfile(GetProfileRequest.newBuilder().setUserId(clientId).build(), user(clientId))
            assertEquals(1800, own.nutritionGoal.targetCalories)
            val recalculated = stub.updateProfile(update, user(clientId))
            assertEquals(1800, recalculated.nutritionGoal.targetCalories)

            val reset =
                stub.setClientTargets(
                    SetClientTargetsRequest
                        .newBuilder()
                        .setClientId(clientId)
                        .setReset(true)
                        .build(),
                    user(ALLOWED_COACH),
                )
            assertEquals(2100, reset.targetCalories)
        }

    @Test
    fun `only an allowed coach may set targets and the numbers must be sensible`() =
        runBlocking {
            val request =
                SetClientTargetsRequest
                    .newBuilder()
                    .setClientId(clientId)
                    .setTargetCalories(1800)
                    .build()
            for (caller in listOf(clientId, "other-coach")) {
                val refused = assertThrows<StatusException> { runBlocking { stub.setClientTargets(request, user(caller)) } }
                assertEquals(Status.Code.PERMISSION_DENIED, refused.status.code)
            }
            val missing = assertThrows<StatusException> { runBlocking { stub.setClientTargets(request, user(ALLOWED_COACH)) } }
            assertEquals(Status.Code.NOT_FOUND, missing.status.code)
        }

    @Test
    fun `a client without a profile is reported as missing`() =
        runBlocking {
            val request = GetClientTargetsRequest.newBuilder().setClientId("nobody-$clientId").build()
            val missing = assertThrows<StatusException> { runBlocking { stub.getClientTargets(request, user(ALLOWED_COACH)) } }
            assertEquals(Status.Code.NOT_FOUND, missing.status.code)
        }

    private fun user(id: String): Metadata = Metadata().apply { put(SecurityGrpcInterceptor.X_USER_ID_HEADER, id) }

    @TestConfiguration(proxyBeanMethods = false)
    class FakeCoaching {
        @Bean
        @Primary
        fun allowOneCoach(): CoachAccessChecker = CoachAccessChecker { coach, _ -> coach.userId == ALLOWED_COACH }
    }

    private companion object {
        const val ALLOWED_COACH = "allowed-coach"
    }
}
