package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/** Рационы, назначенные тренером. Назначения клиента сохраняются на устройстве и читаются без сети. */
interface CoachPlanRepository {
    /** Сохранённые на устройстве назначения, где пользователь — клиент. */
    fun observeClientAssignments(studentId: UserId): Flow<List<PlanAssignment>>

    /**
     * Загружает все назначения пользователя (и как тренера, и как клиента) и обновляет сохранённые клиентские:
     * отозванный или истёкший доступ убирает блюда и с устройства.
     */
    suspend fun refresh(userId: UserId): Result<List<PlanAssignment>>

    suspend fun assign(
        linkId: CoachLinkId,
        planId: MealPlanTemplateId,
        note: String,
        suggestedStartDate: LocalDate?,
        /** Дни рациона, выбранные в календаре: сдвиги от даты старта; пусто — дни подряд. */
        dayOffsets: List<Int> = emptyList(),
        /** true — план сразу ставится с даты старта, без согласия клиента. */
        placeOnDate: Boolean = false,
    ): Result<PlanAssignment>

    /** [startDate] обязателен для принятия. */
    suspend fun respond(
        assignmentId: PlanAssignmentId,
        accept: Boolean,
        startDate: LocalDate?,
    ): Result<PlanAssignment>

    suspend fun cancel(assignmentId: PlanAssignmentId): Result<PlanAssignment>

    /** Отмечает день рациона перенесённым в дневник. */
    suspend fun markDayApplied(
        assignmentId: PlanAssignmentId,
        dayNumber: Int,
    )
}
