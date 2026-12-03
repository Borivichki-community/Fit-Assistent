package dev.andre.nutritionist.recipe

import dev.andre.nutritionist.recipe.persistence.entity.MealPlanEntity
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanRepository
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanSearchCriteria
import dev.andre.nutritionist.recipe.persistence.repository.MealPlanSearchRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class MealPlanSearchAccessIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var plans: MealPlanRepository

    @Autowired
    private lateinit var search: MealPlanSearchRepository

    private val coach = "coach-" + UUID.randomUUID()

    private fun plan(
        title: String,
        visibility: String,
    ): UUID = plans.save(MealPlanEntity(authorId = coach, title = title, visibility = visibility)).id

    private fun found(criteria: MealPlanSearchCriteria): Set<UUID> =
        search
            .searchMealPlans(criteria)
            .items
            .map { it.id }
            .toSet()

    @Test
    fun `a visibility filter never opens closed plans of another author`() {
        val open = plan("Открытый", "PUBLIC")
        val closed = plan("Закрытый", "PRIVATE")
        val reader = MealPlanSearchCriteria(currentUserId = "reader", authorId = coach)

        assertEquals(setOf(open), found(reader))
        assertEquals(setOf(open), found(reader.copy(visibility = "PUBLIC")))
        assertEquals(emptySet<UUID>(), found(reader.copy(visibility = "PRIVATE")))
        assertEquals(setOf(closed), found(reader.copy(visibility = "PRIVATE", allowedPlanIds = setOf(closed))))
        assertEquals(setOf(open, closed), found(MealPlanSearchCriteria(currentUserId = coach, authorId = coach)))
    }
}
