package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.persistence.entity.CoachSubscriptionEntity
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.UUID

@Repository
interface CoachSubscriptionRepository : JpaRepository<CoachSubscriptionEntity, UUID> {
    fun findByClientIdAndCoachId(
        clientId: String,
        coachId: String,
    ): CoachSubscriptionEntity?

    fun findByStatusAndCurrentPeriodEndLessThanEqualOrderByCurrentPeriodEnd(
        status: String,
        periodEnd: Instant,
        page: Pageable,
    ): List<CoachSubscriptionEntity>
}
