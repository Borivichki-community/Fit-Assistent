package dev.andre.nutritionist.recipe

import java.math.BigDecimal
import dev.andre.nutritionist.recipe.persistence.entity.RecipeIngredientEntity
import com.budgetntr.proto.recipe.v1.AccessMode
import com.budgetntr.proto.recipe.v1.ActivatePurchaseRequest
import com.budgetntr.proto.recipe.v1.AssignMealPlanRequest
import com.budgetntr.proto.recipe.v1.CancelMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.CheckCoachAccessRequest
import com.budgetntr.proto.recipe.v1.CoachLinkInitiator
import com.budgetntr.proto.recipe.v1.CoachLinkStatus
import com.budgetntr.proto.recipe.v1.CoachingEventType
import com.budgetntr.proto.recipe.v1.ContentVisibility
import com.budgetntr.proto.recipe.v1.CreateMealPlanRequest
import com.budgetntr.proto.recipe.v1.EndCoachLinkRequest
import com.budgetntr.proto.recipe.v1.GetMealPlanRequest
import com.budgetntr.proto.recipe.v1.GrantAccessRequest
import com.budgetntr.proto.recipe.v1.GrantSource
import com.budgetntr.proto.recipe.v1.InviteStudentRequest
import com.budgetntr.proto.recipe.v1.ListBlockedUsersRequest
import com.budgetntr.proto.recipe.v1.ListCoachDayNotesRequest
import com.budgetntr.proto.recipe.v1.ListCoachingEventsRequest
import com.budgetntr.proto.recipe.v1.ListMealPlanAssignmentsRequest
import com.budgetntr.proto.recipe.v1.ListMyEntitlementsRequest
import com.budgetntr.proto.recipe.v1.MealPlanItemProto
import com.budgetntr.proto.recipe.v1.MealType
import com.budgetntr.proto.recipe.v1.PaymentProvider
import com.budgetntr.proto.recipe.v1.PlanAssignmentStatus
import com.budgetntr.proto.recipe.v1.PlanItemType
import com.budgetntr.proto.recipe.v1.PublishCoachFeedbackRequest
import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpcKt
import com.budgetntr.proto.recipe.v1.RequestCoachRequest
import com.budgetntr.proto.recipe.v1.RespondCoachInviteRequest
import com.budgetntr.proto.recipe.v1.RespondMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.SearchRecipesRequest
import com.budgetntr.proto.recipe.v1.SetUserBlockedRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkRequest
import com.google.protobuf.Timestamp
import dev.andre.nutritionist.recipe.domain.payment.PaymentGateway
import dev.andre.nutritionist.recipe.domain.payment.PurchaseReceipt
import dev.andre.nutritionist.recipe.domain.payment.VerifiedPurchase
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeGrpcService
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeIdentityInterceptor
import dev.andre.nutritionist.recipe.infrastructure.grpc.client.CatalogClient
import dev.andre.nutritionist.recipe.persistence.entity.RecipeEntity
import dev.andre.nutritionist.recipe.persistence.repository.CoachStudentLinkRepository
import dev.andre.nutritionist.recipe.persistence.repository.RecipeRepository
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.Server
import io.grpc.ServerInterceptors
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.inprocess.InProcessChannelBuilder
import io.grpc.inprocess.InProcessServerBuilder
import io.grpc.stub.MetadataUtils
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import java.time.Instant
import java.util.UUID
import dev.andre.nutritionist.recipe.domain.payment.PaymentProvider as DomainPaymentProvider

@Import(CoachingLifecycleIntegrationTest.FakePayments::class)
class CoachingLifecycleIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var recipeGrpcService: RecipeGrpcService

    @Autowired
    private lateinit var recipeIdentityInterceptor: RecipeIdentityInterceptor

    private lateinit var server: Server
    private lateinit var channel: ManagedChannel
    private lateinit var stub: RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub

    private val run = UUID.randomUUID().toString().take(8)
    private val coachId = "coach-$run"
    private val clientId = "client-$run"

    @BeforeEach
    fun setUp() {
        val serverName = InProcessServerBuilder.generateName()
        server =
            InProcessServerBuilder
                .forName(serverName)
                .directExecutor()
                .addService(ServerInterceptors.intercept(recipeGrpcService, recipeIdentityInterceptor))
                .build()
                .start()
        channel = InProcessChannelBuilder.forName(serverName).directExecutor().build()
        stub = RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub(channel)
    }

    @AfterEach
    fun tearDown() {
        channel.shutdownNow()
        server.shutdownNow()
    }

    private fun user(
        userId: String,
        roles: String = "ROLE_USER",
    ): RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub {
        val headers =
            Metadata().apply {
                put(CatalogClient.userHeader, userId)
                put(CatalogClient.devBypassHeader, "true")
                put(Metadata.Key.of("x-user-roles", Metadata.ASCII_STRING_MARSHALLER), roles)
            }
        return stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
    }

    @Autowired
    private lateinit var recipes: RecipeRepository

    @Autowired
    private lateinit var links: CoachStudentLinkRepository

    @Test
    fun `blocking ends coaching, refuses new requests and hides the recipes until unblocked`() =
        runTest {
            recipes.save(
                RecipeEntity(authorType = "USER", authorId = coachId, title = "Блюдо $run", visibility = "PUBLIC").apply {
                    // В каталоге ищутся только рецепты с составом.
                    addIngredient(
                        RecipeIngredientEntity(
                            id = UUID.randomUUID(),
                            productId = null,
                            productNameSnapshot = "Овсянка",
                            weightGrams = BigDecimal("100.00"),
                            caloriesPer100g = BigDecimal("360.00"),
                            proteinsPer100g = BigDecimal("12.00"),
                            fatsPer100g = BigDecimal("6.00"),
                            carbsPer100g = BigDecimal("60.00"),
                        ),
                    )
                },
            )
            val search = SearchRecipesRequest.newBuilder().setQuery(run).build()
            client.requestCoach(RequestCoachRequest.newBuilder().setCoachId(coachId).build())
            assertEquals(1, client.searchRecipes(search).recipesCount)

            val block =
                SetUserBlockedRequest
                    .newBuilder()
                    .setUserId(coachId)
                    .setBlocked(true)
                    .build()
            assertEquals(listOf(coachId), client.setUserBlocked(block).userIdsList)
            assertEquals(listOf(coachId), client.setUserBlocked(block).userIdsList)

            assertEquals("REVOKED", links.findByCoachIdAndStudentId(coachId, clientId)?.status)
            assertEquals(0, client.searchRecipes(search).recipesCount)
            assertEquals(1, stranger.searchRecipes(search).recipesCount)
            assertEquals(
                Status.Code.FAILED_PRECONDITION,
                code { coach.inviteStudent(InviteStudentRequest.newBuilder().setStudentId(clientId).build()) },
            )

            val unblocked = client.setUserBlocked(block.toBuilder().setBlocked(false).build())
            assertTrue(unblocked.userIdsList.isEmpty())
            assertTrue(client.listBlockedUsers(ListBlockedUsersRequest.getDefaultInstance()).userIdsList.isEmpty())
            assertEquals(1, client.searchRecipes(search).recipesCount)
            coach.inviteStudent(InviteStudentRequest.newBuilder().setStudentId(clientId).build())
        }

    private val coach get() = user(coachId, "ROLE_COACH")
    private val client get() = user(clientId)
    private val stranger get() = user("stranger-$run")

    private suspend fun code(block: suspend () -> Unit): Status.Code = assertThrows<StatusException> { block() }.status.code

    private fun respond(
        linkId: String,
        accept: Boolean = true,
    ): RespondCoachInviteRequest.Builder = RespondCoachInviteRequest.newBuilder().setLinkId(linkId).setAccept(accept)

    private suspend fun activeLinkId(): String {
        val link =
            coach
                .inviteStudent(
                    InviteStudentRequest
                        .newBuilder()
                        .setStudentId(clientId)
                        .setCanViewDiary(true)
                        .build(),
                ).link
        client.respondCoachInvite(respond(link.id).build())
        return link.id
    }

    private suspend fun canViewDiary(): Boolean =
        coach
            .checkCoachAccess(
                CheckCoachAccessRequest
                    .newBuilder()
                    .setCoachId(coachId)
                    .setStudentId(clientId)
                    .build(),
            ).canViewDiary

    private fun planRequest(
        days: Int = 3,
        accessMode: AccessMode = AccessMode.ACCESS_MODE_COACH_ASSIGNED,
    ): CreateMealPlanRequest =
        CreateMealPlanRequest
            .newBuilder()
            .setTitle("План $run")
            .setDurationDays(days)
            .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PRIVATE)
            .setAccessMode(accessMode)
            .addItems(
                MealPlanItemProto
                    .newBuilder()
                    .setDayNumber(1)
                    .setMealSlot(MealType.MEAL_TYPE_BREAKFAST)
                    .setItemType(PlanItemType.PLAN_ITEM_TYPE_PRODUCT)
                    .setItemId(UUID.randomUUID().toString())
                    .setNameSnapshot("Творог")
                    .setWeightGrams(150.0)
                    .setCalories(180.0),
            ).build()

    private suspend fun assignments(status: PlanAssignmentStatus = PlanAssignmentStatus.PLAN_ASSIGNMENT_STATUS_UNSPECIFIED) =
        client
            .listMealPlanAssignments(ListMealPlanAssignmentsRequest.newBuilder().setStatusFilter(status).build())
            .assignmentsList

    private fun assign(
        linkId: String,
        planId: String,
    ): AssignMealPlanRequest =
        AssignMealPlanRequest
            .newBuilder()
            .setLinkId(linkId)
            .setPlanId(planId)
            .build()

    private fun answer(
        assignmentId: String,
        accept: Boolean,
        startDate: String = "",
    ): RespondMealPlanAssignmentRequest =
        RespondMealPlanAssignmentRequest
            .newBuilder()
            .setAssignmentId(assignmentId)
            .setAccept(accept)
            .setStartDate(startDate)
            .build()

    private suspend fun feed(who: RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub) =
        who.listCoachingEvents(ListCoachingEventsRequest.getDefaultInstance()).eventsList

    @Test
    fun `both participants read every step in the feed and nobody else does`() =
        runTest {
            val request =
                RequestCoachRequest
                    .newBuilder()
                    .setCoachId(coachId)
                    .setCanViewDiary(true)
                    .build()
            val link = client.requestCoach(request).link
            // Повтор неотвеченной заявки не добавляет второго события.
            client.requestCoach(request)
            coach.respondCoachInvite(respond(link.id).build())
            client.updateCoachLink(
                UpdateCoachLinkRequest
                    .newBuilder()
                    .setLinkId(link.id)
                    .setCanViewDiary(false)
                    .build(),
            )
            val plan = coach.createMealPlan(planRequest()).mealPlan
            val assignment = coach.assignMealPlan(assign(link.id, plan.id)).assignment
            coach.assignMealPlan(assign(link.id, plan.id))
            client.respondMealPlanAssignment(answer(assignment.id, accept = true, startDate = "2026-12-01"))
            val keyHeader =
                Metadata().apply {
                    put(Metadata.Key.of("idempotency-key", Metadata.ASCII_STRING_MARSHALLER), "note-$run")
                }
            val note =
                PublishCoachFeedbackRequest
                    .newBuilder()
                    .setLinkId(link.id)
                    .setFeedback("Больше белка")
                    .build()
            val noting = coach.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(keyHeader))
            noting.publishCoachFeedback(note)
            noting.publishCoachFeedback(note)
            client.endCoachLink(EndCoachLinkRequest.newBuilder().setLinkId(link.id).build())

            val seen = feed(client)
            assertEquals(
                listOf(
                    CoachingEventType.COACHING_EVENT_TYPE_LINK_ENDED,
                    CoachingEventType.COACHING_EVENT_TYPE_FEEDBACK_PUBLISHED,
                    CoachingEventType.COACHING_EVENT_TYPE_PLAN_ACCEPTED,
                    CoachingEventType.COACHING_EVENT_TYPE_PLAN_PROPOSED,
                    CoachingEventType.COACHING_EVENT_TYPE_DIARY_ACCESS_REVOKED,
                    CoachingEventType.COACHING_EVENT_TYPE_LINK_ACCEPTED,
                    CoachingEventType.COACHING_EVENT_TYPE_LINK_REQUESTED,
                ),
                seen.map { it.type },
            )
            assertEquals(listOf(clientId, coachId, clientId, coachId, clientId, coachId, clientId), seen.map { it.actorId })
            assertEquals("Больше белка", seen[1].note)
            assertEquals("План $run", seen[3].planTitle)
            assertEquals(seen.map { it.id }, feed(coach).map { it.id })
            assertTrue(feed(stranger).isEmpty())
        }

    @Test
    fun `comments and approval stay with their day and are seen only by the two`() =
        runTest {
            val link = coach.inviteStudent(InviteStudentRequest.newBuilder().setStudentId(clientId).build()).link
            client.respondCoachInvite(respond(link.id, accept = true).build())

            suspend fun publish(
                key: String,
                text: String,
                day: String,
                approved: Boolean = false,
            ) {
                val header =
                    Metadata().apply { put(Metadata.Key.of("idempotency-key", Metadata.ASCII_STRING_MARSHALLER), key) }
                val request =
                    PublishCoachFeedbackRequest
                        .newBuilder()
                        .setLinkId(link.id)
                        .setFeedback(text)
                        .setDay(day)
                        .setApproved(approved)
                        .build()
                coach.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(header)).publishCoachFeedback(request)
            }
            publish("a-$run", "Мало белка", "2026-12-01")
            publish("b-$run", "Уже лучше", "2026-12-01")
            publish("c-$run", "План за 1 декабря одобрен", "2026-12-01", approved = true)
            publish("d-$run", "План за 2 декабря одобрен", "2026-12-02", approved = true)

            val request =
                ListCoachDayNotesRequest
                    .newBuilder()
                    .setLinkId(link.id)
                    .setFrom("2026-11-30")
                    .setTo("2026-12-06")
                    .build()
            val notes = client.listCoachDayNotes(request).notesList

            assertEquals(listOf("2026-12-01", "2026-12-02"), notes.map { it.day })
            assertEquals(listOf("Уже лучше", ""), notes.map { it.comment })
            assertTrue(notes.all { it.approved })
            assertEquals(notes, coach.listCoachDayNotes(request).notesList)
            val denied = assertThrows<StatusException> { stranger.listCoachDayNotes(request) }
            assertEquals(Status.Code.PERMISSION_DENIED, denied.status.code)
            val tooLong = request.toBuilder().setTo("2027-06-01").build()
            assertEquals(
                Status.Code.INVALID_ARGUMENT,
                assertThrows<StatusException> { coach.listCoachDayNotes(tooLong) }.status.code,
            )
        }

    @Test
    fun `an invitation that is declined or withdrawn is reported as such`() =
        runTest {
            val invite =
                InviteStudentRequest
                    .newBuilder()
                    .setStudentId(clientId)
                    .build()
            val first = coach.inviteStudent(invite).link
            client.respondCoachInvite(respond(first.id, accept = false).build())
            val second = coach.inviteStudent(invite).link
            coach.endCoachLink(EndCoachLinkRequest.newBuilder().setLinkId(second.id).build())

            assertEquals(
                listOf(
                    CoachingEventType.COACHING_EVENT_TYPE_LINK_WITHDRAWN,
                    CoachingEventType.COACHING_EVENT_TYPE_LINK_INVITED,
                    CoachingEventType.COACHING_EVENT_TYPE_LINK_DECLINED,
                    CoachingEventType.COACHING_EVENT_TYPE_LINK_INVITED,
                ),
                feed(client).map { it.type },
            )
        }

    @Test
    fun `a client applies, only the coach answers and the diary permission stays with the client`() =
        runTest {
            val request =
                RequestCoachRequest
                    .newBuilder()
                    .setCoachId(coachId)
                    .setCanViewDiary(false)
                    .build()
            val link = client.requestCoach(request).link
            assertEquals(CoachLinkInitiator.COACH_LINK_INITIATOR_STUDENT, link.initiator)
            assertEquals(CoachLinkStatus.COACH_LINK_STATUS_PENDING, link.status)

            assertEquals(Status.Code.PERMISSION_DENIED, code { client.respondCoachInvite(respond(link.id).build()) })
            assertEquals(Status.Code.PERMISSION_DENIED, code { stranger.respondCoachInvite(respond(link.id).build()) })

            // Тренер одобряет, но выдать себе доступ к дневнику не может.
            val accepted = coach.respondCoachInvite(respond(link.id).setCanViewDiary(true).build()).link
            assertEquals(CoachLinkStatus.COACH_LINK_STATUS_ACTIVE, accepted.status)
            assertFalse(accepted.canViewDiary)
            assertFalse(canViewDiary())

            val permission =
                UpdateCoachLinkRequest
                    .newBuilder()
                    .setLinkId(link.id)
                    .setCanViewDiary(true)
                    .build()
            assertEquals(Status.Code.PERMISSION_DENIED, code { coach.updateCoachLink(permission) })
            assertTrue(client.updateCoachLink(permission).link.canViewDiary)
            assertTrue(canViewDiary())

            // Повторное приглашение не сбрасывает действующую связь.
            val again = coach.inviteStudent(InviteStudentRequest.newBuilder().setStudentId(clientId).build()).link
            assertEquals(CoachLinkStatus.COACH_LINK_STATUS_ACTIVE, again.status)
            assertTrue(again.canViewDiary)

            assertEquals(
                Status.Code.PERMISSION_DENIED,
                code {
                    stranger.checkCoachAccess(
                        CheckCoachAccessRequest
                            .newBuilder()
                            .setCoachId(coachId)
                            .setStudentId(clientId)
                            .build(),
                    )
                },
            )
        }

    @Test
    fun `crossing requests activate the link and an ended link needs a new request`() =
        runTest {
            coach.inviteStudent(
                InviteStudentRequest
                    .newBuilder()
                    .setStudentId(clientId)
                    .setCanViewDiary(true)
                    .build(),
            )
            val link =
                client
                    .requestCoach(
                        RequestCoachRequest
                            .newBuilder()
                            .setCoachId(coachId)
                            .setCanViewDiary(false)
                            .build(),
                    ).link
            assertEquals(CoachLinkStatus.COACH_LINK_STATUS_ACTIVE, link.status)
            assertFalse(link.canViewDiary)

            val end = EndCoachLinkRequest.newBuilder().setLinkId(link.id).build()
            assertEquals(Status.Code.PERMISSION_DENIED, code { stranger.endCoachLink(end) })
            assertEquals(CoachLinkStatus.COACH_LINK_STATUS_REVOKED, client.endCoachLink(end).link.status)
            assertEquals(CoachLinkStatus.COACH_LINK_STATUS_REVOKED, coach.endCoachLink(end).link.status)
            assertEquals(Status.Code.FAILED_PRECONDITION, code { coach.respondCoachInvite(respond(link.id).build()) })

            val renewed = coach.inviteStudent(InviteStudentRequest.newBuilder().setStudentId(clientId).build()).link
            assertEquals(CoachLinkStatus.COACH_LINK_STATUS_PENDING, renewed.status)
            assertEquals(CoachLinkInitiator.COACH_LINK_INITIATOR_COACH, renewed.initiator)
        }

    @Test
    fun `the client accepts a proposed plan with a start date and loses it when the link ends`() =
        runTest {
            val linkId = activeLinkId()
            val plan = coach.createMealPlan(planRequest()).mealPlan
            val proposed = coach.assignMealPlan(assign(linkId, plan.id)).assignment
            assertEquals(PlanAssignmentStatus.PLAN_ASSIGNMENT_STATUS_PROPOSED, proposed.status)
            assertEquals(proposed.id, coach.assignMealPlan(assign(linkId, plan.id)).assignment.id)
            assertEquals(1, assignments().size)
            assertEquals(1, assignments().single().mealPlan.itemsCount)
            assertTrue(assignments().single().hasAccess)

            assertEquals(Status.Code.PERMISSION_DENIED, code { coach.respondMealPlanAssignment(answer(proposed.id, true, "2026-12-01")) })
            assertEquals(Status.Code.INVALID_ARGUMENT, code { client.respondMealPlanAssignment(answer(proposed.id, true)) })
            assertEquals(Status.Code.INVALID_ARGUMENT, code { client.respondMealPlanAssignment(answer(proposed.id, true, "01.12.2026")) })

            val accepted = client.respondMealPlanAssignment(answer(proposed.id, true, "2026-12-01")).assignment
            assertEquals(PlanAssignmentStatus.PLAN_ASSIGNMENT_STATUS_ACCEPTED, accepted.status)
            assertEquals("2026-12-01", accepted.startDate)
            assertEquals(
                "2026-12-03",
                client.respondMealPlanAssignment(answer(proposed.id, true, "2026-12-03")).assignment.startDate,
            )
            val cancel = CancelMealPlanAssignmentRequest.newBuilder().setAssignmentId(proposed.id).build()
            assertEquals(Status.Code.FAILED_PRECONDITION, code { coach.cancelMealPlanAssignment(cancel) })

            coach.endCoachLink(EndCoachLinkRequest.newBuilder().setLinkId(linkId).build())
            val after = assignments().single()
            assertFalse(after.hasAccess)
            assertEquals(0, after.mealPlan.itemsCount)
        }

    @Test
    fun `declined and withdrawn proposals close the access they opened`() =
        runTest {
            val linkId = activeLinkId()
            val first = coach.createMealPlan(planRequest()).mealPlan
            val declined = coach.assignMealPlan(assign(linkId, first.id)).assignment
            client.respondMealPlanAssignment(answer(declined.id, false))
            client.respondMealPlanAssignment(answer(declined.id, false))
            assertEquals(
                Status.Code.FAILED_PRECONDITION,
                code { client.respondMealPlanAssignment(answer(declined.id, true, "2026-12-01")) },
            )

            val second = coach.createMealPlan(planRequest()).mealPlan
            val withdrawn = coach.assignMealPlan(assign(linkId, second.id)).assignment
            val cancel = CancelMealPlanAssignmentRequest.newBuilder().setAssignmentId(withdrawn.id).build()
            assertEquals(Status.Code.PERMISSION_DENIED, code { client.cancelMealPlanAssignment(cancel) })
            coach.cancelMealPlanAssignment(cancel)
            assertEquals(
                Status.Code.FAILED_PRECONDITION,
                code { client.respondMealPlanAssignment(answer(withdrawn.id, true, "2026-12-01")) },
            )

            assertTrue(assignments().none { it.hasAccess })
            assertEquals(0, client.listMyEntitlements(ListMyEntitlementsRequest.getDefaultInstance()).entitlementsCount)
            assertEquals(1, assignments(PlanAssignmentStatus.PLAN_ASSIGNMENT_STATUS_DECLINED).size)
        }

    @Test
    fun `a coach assigns the plan to days picked in the calendar`() =
        runTest {
            val linkId = activeLinkId()
            val plan = coach.createMealPlan(planRequest(days = 3)).mealPlan

            fun onDays(
                vararg offsets: Int,
                start: String = "2026-12-01",
            ): AssignMealPlanRequest =
                assign(linkId, plan.id)
                    .toBuilder()
                    .setSuggestedStartDate(start)
                    .addAllDayOffsets(offsets.toList())
                    .build()

            val wrong =
                listOf(onDays(0, 2), onDays(0, 2, 2), onDays(1, 2, 3), onDays(0, 2, 400), onDays(0, 2, 5, start = ""))
            wrong.forEach { request ->
                assertEquals(Status.Code.INVALID_ARGUMENT, code { coach.assignMealPlan(request) })
            }

            val sent = coach.assignMealPlan(onDays(0, 2, 5)).assignment
            assertEquals(listOf(0, 2, 5), sent.dayOffsetsList)
            // Клиент переносит старт — промежутки между днями остаются.
            val accepted =
                client.respondMealPlanAssignment(answer(sent.id, accept = true, startDate = "2026-12-03")).assignment
            assertEquals("2026-12-03", accepted.startDate)
            assertEquals(listOf(0, 2, 5), assignments().single().dayOffsetsList)
        }

    @Test
    fun `only an active coach assigns own plans of one to thirty days`() =
        runTest {
            assertEquals(Status.Code.INVALID_ARGUMENT, code { coach.createMealPlan(planRequest(days = 31)) })
            assertEquals(30, coach.createMealPlan(planRequest(days = 30)).mealPlan.durationDays)

            val pending = coach.inviteStudent(InviteStudentRequest.newBuilder().setStudentId(clientId).build()).link
            val own = coach.createMealPlan(planRequest()).mealPlan
            assertEquals(Status.Code.FAILED_PRECONDITION, code { coach.assignMealPlan(assign(pending.id, own.id)) })
            assertEquals(
                Status.Code.NOT_FOUND,
                code { client.respondMealPlanAssignment(answer(UUID.randomUUID().toString(), false)) },
            )
            client.respondCoachInvite(respond(pending.id).build())

            val foreign = stranger.createMealPlan(planRequest()).mealPlan
            assertEquals(Status.Code.PERMISSION_DENIED, code { coach.assignMealPlan(assign(pending.id, foreign.id)) })
            val empty = coach.createMealPlan(planRequest().toBuilder().clearItems().build()).mealPlan
            assertEquals(Status.Code.INVALID_ARGUMENT, code { coach.assignMealPlan(assign(pending.id, empty.id)) })
            assertEquals(Status.Code.PERMISSION_DENIED, code { stranger.assignMealPlan(assign(pending.id, own.id)) })
        }

    @Test
    fun `only the author grants personal access and only a payment opens paid access`() =
        runTest {
            val plan = coach.createMealPlan(planRequest(accessMode = AccessMode.ACCESS_MODE_PAID)).mealPlan
            val grant =
                GrantAccessRequest
                    .newBuilder()
                    .setUserId(clientId)
                    .setTargetType("MEAL_PLAN")
                    .setTargetId(plan.id)
                    .setGrantSource(GrantSource.GRANT_SOURCE_COACH_GRANT)
                    .build()
            assertEquals(Status.Code.PERMISSION_DENIED, code { client.grantAccess(grant) })
            assertEquals(Status.Code.PERMISSION_DENIED, code { stranger.grantAccess(grant) })
            assertEquals(
                Status.Code.PERMISSION_DENIED,
                code { coach.grantAccess(grant.toBuilder().setGrantSource(GrantSource.GRANT_SOURCE_PURCHASE).build()) },
            )

            // Служебный источник записывает просроченную подписку: блюда скрыты, право видно как истёкшее.
            val expired =
                grant
                    .toBuilder()
                    .setGrantSource(GrantSource.GRANT_SOURCE_SUBSCRIPTION)
                    .setExpiresAt(Timestamp.newBuilder().setSeconds(Instant.now().epochSecond - 60))
                    .build()
            user("billing", "ROLE_SERVICE").grantAccess(expired)
            val mine = client.listMyEntitlements(ListMyEntitlementsRequest.getDefaultInstance()).entitlementsList.single()
            assertFalse(mine.isActive)
            assertEquals("План $run", mine.title)
            assertEquals(GrantSource.GRANT_SOURCE_SUBSCRIPTION, mine.grant.grantSource)
        }

    @Test
    fun `a verified receipt opens access once and an unconnected store is refused`() =
        runTest {
            val request =
                CreateMealPlanRequest
                    .newBuilder(planRequest(accessMode = AccessMode.ACCESS_MODE_PAID))
                    .setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC)
                    .build()
            val plan = coach.createMealPlan(request).mealPlan
            val read = GetMealPlanRequest.newBuilder().setPlanId(plan.id).build()
            val purchase =
                ActivatePurchaseRequest
                    .newBuilder()
                    .setProvider(PaymentProvider.PAYMENT_PROVIDER_RUSTORE)
                    .setReceipt("receipt-$run")
                    .setTargetType("MEAL_PLAN")
                    .setTargetId(plan.id)
                    .build()
            assertEquals(
                Status.Code.FAILED_PRECONDITION,
                code { client.activatePurchase(purchase.toBuilder().setProvider(PaymentProvider.PAYMENT_PROVIDER_YOOKASSA).build()) },
            )
            assertEquals(
                Status.Code.INVALID_ARGUMENT,
                code { client.activatePurchase(purchase.toBuilder().setReceipt("rejected").build()) },
            )
            assertEquals(0, client.getMealPlan(read).mealPlan.itemsCount)

            val first = client.activatePurchase(purchase).grant
            assertEquals(GrantSource.GRANT_SOURCE_SUBSCRIPTION, first.grantSource)
            assertEquals(first.id, client.activatePurchase(purchase).grant.id)
            assertEquals(1, client.getMealPlan(read).mealPlan.itemsCount)
            assertEquals(Status.Code.PERMISSION_DENIED, code { stranger.activatePurchase(purchase) })
        }

    @TestConfiguration(proxyBeanMethods = false)
    class FakePayments {
        @Bean
        fun fakeRuStore(): PaymentGateway =
            object : PaymentGateway {
                override val provider = DomainPaymentProvider.RUSTORE

                override fun verify(receipt: PurchaseReceipt): VerifiedPurchase {
                    require(receipt.receipt != "rejected") { "The store rejected the receipt" }
                    return VerifiedPurchase(receipt.receipt, isSubscription = true, expiresAt = Instant.now().plusSeconds(3600))
                }
            }
    }
}
