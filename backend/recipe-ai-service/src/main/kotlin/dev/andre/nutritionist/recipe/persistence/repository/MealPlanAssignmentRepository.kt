package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.persistence.entity.AssignmentStatus
import dev.andre.nutritionist.recipe.persistence.entity.MealPlanAssignmentEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface MealPlanAssignmentRepository : JpaRepository<MealPlanAssignmentEntity, UUID> {
    fun findByCoachIdOrStudentIdOrderByCreatedAtDesc(
        coachId: String,
        studentId: String,
    ): List<MealPlanAssignmentEntity>

    fun findByLinkIdAndStatus(
        linkId: UUID,
        status: AssignmentStatus,
    ): List<MealPlanAssignmentEntity>

    fun findByStudentIdAndPlanId(
        studentId: String,
        planId: UUID,
    ): List<MealPlanAssignmentEntity>
}
