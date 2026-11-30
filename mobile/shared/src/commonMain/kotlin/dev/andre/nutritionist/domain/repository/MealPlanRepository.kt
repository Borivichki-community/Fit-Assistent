package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.MealPlanSearchCriteria
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PagedResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import dev.andre.nutritionist.domain.model.UserId

interface MealPlanRepository {
    suspend fun searchMealPlans(
        criteria: MealPlanSearchCriteria = MealPlanSearchCriteria(),
    ): Result<PagedResult<MealPlanTemplate>>

    /** Сохранённые на устройстве планы — то, что можно показать без сети. */
    suspend fun getCachedMealPlans(query: String = ""): Result<List<MealPlanTemplate>> =
        Result.success(emptyList())

    /** Сохранённые планы с обновлениями: нужны там, где план показан постоянно. */
    fun observeCachedMealPlans(): Flow<List<MealPlanTemplate>> = emptyFlow()

    suspend fun getMealPlanById(id: MealPlanTemplateId): Result<MealPlanTemplate>

    suspend fun saveMealPlan(plan: MealPlanTemplate): Result<MealPlanTemplate>

    suspend fun updateMealPlan(plan: MealPlanTemplate): Result<MealPlanTemplate> = saveMealPlan(plan)

    suspend fun deleteMealPlan(id: MealPlanTemplateId): Result<Unit>

    /** Отправляет изменения планов, сделанные без сети. Ошибка означает «повторить позже». */
    suspend fun syncPendingMealPlans(userId: UserId): Result<Unit> = Result.success(Unit)
}
