package dev.andre.nutritionist.recipe.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class AssignmentStatus { PROPOSED, ACCEPTED, DECLINED, CANCELLED }

@Entity
@Table(name = "meal_plan_assignments")
class MealPlanAssignmentEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID = UUID.randomUUID(),
    @Column(name = "link_id", nullable = false)
    var linkId: UUID = UUID.randomUUID(),
    @Column(name = "coach_id", nullable = false, length = 64)
    var coachId: String = "",
    @Column(name = "student_id", nullable = false, length = 64)
    var studentId: String = "",
    @Column(name = "plan_id", nullable = false)
    var planId: UUID = UUID.randomUUID(),
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    var status: AssignmentStatus = AssignmentStatus.PROPOSED,
    @Column(name = "start_date")
    var startDate: LocalDate? = null,
    /** Через запятую: сколько дней от старта до каждого дня рациона; null — дни подряд. */
    @Column(name = "day_offsets", length = 255)
    var dayOffsets: String? = null,
    @Column(name = "note", length = 500)
    var note: String? = null,
    /** Доступ к рациону открыт этим назначением и закрывается вместе с отказом от него. */
    @Column(name = "created_grant", nullable = false)
    var createdGrant: Boolean = false,
    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MealPlanAssignmentEntity) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
