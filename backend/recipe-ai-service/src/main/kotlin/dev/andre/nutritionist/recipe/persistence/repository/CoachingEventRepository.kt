package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.persistence.entity.CoachingEventEntity
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface CoachingEventRepository : JpaRepository<CoachingEventEntity, UUID> {
    fun findByCoachIdOrStudentIdOrderByCreatedAtDesc(
        coachId: String,
        studentId: String,
        page: Pageable,
    ): List<CoachingEventEntity>
}
