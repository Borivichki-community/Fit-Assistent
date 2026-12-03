package dev.andre.nutritionist.data.mapper

import dev.andre.nutritionist.data.local.entity.AssignedPlanEntity
import dev.andre.nutritionist.data.local.entity.AssignedPlanItemEntity
import dev.andre.nutritionist.data.local.entity.AssignedPlanWithItems
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

object AssignedPlanEntityMapper {

    fun AssignedPlanWithItems.toDomain(): PlanAssignment {
        val planId = MealPlanTemplateId(assignment.planId)
        val days = items
            .map { it.toDomain(planId) }
            .groupBy { it.dayNumber }
            .entries
            .sortedBy { it.key }
            .map { (dayNumber, dayItems) -> MealPlanDay(dayNumber = dayNumber, items = dayItems) }
        return PlanAssignment(
            id = PlanAssignmentId(assignment.assignmentId),
            linkId = CoachLinkId(assignment.linkId),
            coachId = UserId(assignment.coachId),
            studentId = UserId(assignment.studentId),
            status = PlanAssignmentStatus.entries.firstOrNull { it.name == assignment.status }
                ?: PlanAssignmentStatus.CANCELLED,
            plan = MealPlanTemplate(
                id = planId,
                authorId = UserId(assignment.coachId),
                authorType = RecipeAuthorType.COACH,
                title = assignment.planTitle,
                description = assignment.planDescription,
                durationDays = assignment.planDurationDays,
                visibility = ContentVisibility.PRIVATE,
                accessMode = AccessMode.COACH_ASSIGNED,
                avgDailyNutrition = NutritionFacts(
                    calories = assignment.planAvgCalories,
                    proteins = assignment.planAvgProteins,
                    fats = assignment.planAvgFats,
                    carbs = assignment.planAvgCarbs,
                ),
                days = days,
            ),
            startDate = assignment.startDate?.let { LocalDate.parse(it) },
            note = assignment.note,
            hasAccess = assignment.hasAccess,
            accessExpiresAt = assignment.accessExpiresAtEpochMs?.let { Instant.fromEpochMilliseconds(it) },
            createdAt = Instant.fromEpochMilliseconds(assignment.createdAtEpochMs),
            appliedDays = assignment.appliedDays.split(",").mapNotNull { it.toIntOrNull() }.toSet(),
            dayOffsets = assignment.dayOffsets.split(",").mapNotNull { it.toIntOrNull() },
        )
    }

    fun PlanAssignment.toEntity(): AssignedPlanEntity = AssignedPlanEntity(
        assignmentId = id.raw,
        studentId = studentId.raw,
        coachId = coachId.raw,
        linkId = linkId.raw,
        status = status.name,
        startDate = startDate?.toString(),
        note = note,
        hasAccess = hasAccess,
        accessExpiresAtEpochMs = accessExpiresAt?.toEpochMilliseconds(),
        createdAtEpochMs = createdAt?.toEpochMilliseconds() ?: 0L,
        planId = plan.id.raw,
        planTitle = plan.title,
        planDescription = plan.description,
        planDurationDays = plan.durationDays,
        planAvgCalories = plan.avgDailyNutrition.calories,
        planAvgProteins = plan.avgDailyNutrition.proteins,
        planAvgFats = plan.avgDailyNutrition.fats,
        planAvgCarbs = plan.avgDailyNutrition.carbs,
        dayOffsets = dayOffsets.joinToString(","),
    )

    /** Без доступа блюда на устройстве не хранятся. */
    fun PlanAssignment.toItemEntities(): List<AssignedPlanItemEntity> =
        if (!hasAccess) {
            emptyList()
        } else {
            plan.days.flatMap { day ->
                day.items.map { item ->
                    AssignedPlanItemEntity(
                        assignmentId = id.raw,
                        id = item.id.raw,
                        dayNumber = item.dayNumber,
                        mealSlot = item.mealSlot.name,
                        itemType = item.itemType.name,
                        itemId = item.itemId,
                        nameSnapshot = item.nameSnapshot,
                        weightGrams = item.weightGrams,
                        calories = item.nutrition.calories,
                        proteins = item.nutrition.proteins,
                        fats = item.nutrition.fats,
                        carbs = item.nutrition.carbs,
                        estimatedCostMinor = item.estimatedCost?.amountMinor,
                    )
                }
            }
        }

    private fun AssignedPlanItemEntity.toDomain(planId: MealPlanTemplateId): MealPlanItem = MealPlanItem(
        id = MealPlanItemId(id),
        planId = planId,
        dayNumber = dayNumber,
        mealSlot = MealType.entries.firstOrNull { it.name == mealSlot } ?: MealType.SNACK,
        itemType = PlanItemType.entries.firstOrNull { it.name == itemType } ?: PlanItemType.UNSPECIFIED,
        itemId = itemId,
        nameSnapshot = nameSnapshot,
        weightGrams = weightGrams,
        nutrition = NutritionFacts(calories = calories, proteins = proteins, fats = fats, carbs = carbs),
        estimatedCost = estimatedCostMinor?.let(Money::fromMinor),
    )
}
