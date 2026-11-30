package dev.andre.nutritionist.recipe

import com.budgetntr.proto.recipe.v1.MealPlanItemProto
import com.budgetntr.proto.recipe.v1.MealType
import com.budgetntr.proto.recipe.v1.PlanItemType
import dev.andre.nutritionist.recipe.domain.service.MealPlanService
import dev.andre.nutritionist.recipe.domain.service.PlanAssignmentService
import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.CoachStudentLinkEntity
import dev.andre.nutritionist.recipe.persistence.entity.MealPlanEntity
import dev.andre.nutritionist.recipe.persistence.repository.CoachStudentLinkRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class ClientPlanIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var plans: MealPlanService

    @Autowired
    private lateinit var assignments: PlanAssignmentService

    @Autowired
    private lateinit var links: CoachStudentLinkRepository

    private val run = UUID.randomUUID().toString().take(8)
    private val coach = AuthContext("coach-$run", setOf(AuthContext.ROLE_COACH), isAuthenticated = true)
    private val anna = "anna-$run"
    private val boris = "boris-$run"

    private fun link(
        client: String,
        status: String = "ACTIVE",
    ): UUID = links.save(CoachStudentLinkEntity(coachId = "coach-$run", studentId = client, status = status)).id

    private fun dish(): MealPlanItemProto =
        MealPlanItemProto
            .newBuilder()
            .setDayNumber(1)
            .setMealSlot(MealType.MEAL_TYPE_BREAKFAST)
            .setItemType(PlanItemType.PLAN_ITEM_TYPE_RECIPE)
            .setItemId(UUID.randomUUID().toString())
            .setNameSnapshot("Каша")
            .setWeightGrams(200.0)
            .setCalories(250.0)
            .build()

    private fun create(client: String): MealPlanEntity =
        plans.createMealPlan(
            title = "План $client",
            description = null,
            durationDays = 1,
            visibility = "CONTENT_VISIBILITY_PUBLIC",
            accessMode = "ACCESS_MODE_FREE",
            priceAmountMinor = 0,
            currency = "RUB",
            items = listOf(dish()),
            authContext = coach,
            clientId = client,
        )

    @Test
    fun `a plan of a client is closed and cannot be assigned to another client`() {
        val annaLink = link(anna)
        val borisLink = link(boris)

        val plan = create(anna)

        assertEquals(anna, plan.clientId)
        assertEquals("PRIVATE", plan.visibility)
        assertEquals("COACH_ASSIGNED", plan.accessMode)
        assertThrows(IllegalArgumentException::class.java) {
            assignments.assign(borisLink, plan.id, "", "", coach)
        }
        assertEquals(anna, assignments.assign(annaLink, plan.id, "", "", coach).assignment.studentId)
    }

    @Test
    fun `repeating a creation with the device id updates the same plan`() {
        val id = UUID.randomUUID()

        fun send(title: String) =
            plans.createMealPlan(
                title = title,
                description = null,
                durationDays = 1,
                visibility = "CONTENT_VISIBILITY_PRIVATE",
                accessMode = "ACCESS_MODE_FREE",
                priceAmountMinor = 0,
                currency = "RUB",
                items = listOf(dish()),
                authContext = coach,
                planId = id,
            )

        send("Первый")
        val repeated = send("Исправленный")

        assertEquals(id, repeated.id)
        assertEquals("Исправленный", repeated.title)
        val stranger = AuthContext("stranger-$run", isAuthenticated = true)
        assertThrows(SecurityException::class.java) {
            plans.createMealPlan(
                title = "Чужой",
                description = null,
                durationDays = 1,
                visibility = "CONTENT_VISIBILITY_PRIVATE",
                accessMode = "ACCESS_MODE_FREE",
                priceAmountMinor = 0,
                currency = "RUB",
                items = emptyList(),
                authContext = stranger,
                planId = id,
            )
        }
    }

    @Test
    fun `a plan is made only for an active client`() {
        link(anna, status = "PENDING")

        assertThrows(SecurityException::class.java) { create(anna) }
        assertThrows(SecurityException::class.java) { create(boris) }
    }
}
