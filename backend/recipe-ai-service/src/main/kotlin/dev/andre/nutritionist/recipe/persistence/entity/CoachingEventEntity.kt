package dev.andre.nutritionist.recipe.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

enum class CoachingEventType {
    LINK_REQUESTED,
    LINK_INVITED,
    LINK_ACCEPTED,
    LINK_DECLINED,
    LINK_WITHDRAWN,
    LINK_ENDED,
    DIARY_ACCESS_GRANTED,
    DIARY_ACCESS_REVOKED,
    PLAN_PROPOSED,
    PLAN_ACCEPTED,
    PLAN_DECLINED,
    PLAN_CANCELLED,
    FEEDBACK_PUBLISHED,
    PLAN_SCHEDULED,
}

/** Неизменяемая запись о шаге связи «тренер — клиент»; видна обоим участникам. */
@Entity
@Table(name = "coaching_events")
class CoachingEventEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID = UUID.randomUUID(),
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 32)
    val type: CoachingEventType = CoachingEventType.LINK_REQUESTED,
    @Column(name = "link_id", nullable = false)
    val linkId: UUID = UUID.randomUUID(),
    @Column(name = "coach_id", nullable = false, length = 64)
    val coachId: String = "",
    @Column(name = "student_id", nullable = false, length = 64)
    val studentId: String = "",
    @Column(name = "actor_id", nullable = false, length = 64)
    val actorId: String = "",
    @Column(name = "plan_title", length = 255)
    val planTitle: String? = null,
    @Column(name = "note", length = 1000)
    val note: String? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CoachingEventEntity) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
