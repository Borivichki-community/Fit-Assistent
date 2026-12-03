package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.CoachingEventEntity
import dev.andre.nutritionist.recipe.persistence.entity.CoachingEventType
import dev.andre.nutritionist.recipe.persistence.repository.CoachingEventRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Участники связи, о которой сообщает событие. */
data class CoachingParties(
    val linkId: UUID,
    val coachId: String,
    val studentId: String,
)

/** Лента событий тренера и клиента. Событие пишется в той же транзакции, что и само изменение. */
@Service
class CoachingEventService(
    private val events: CoachingEventRepository,
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun record(
        type: CoachingEventType,
        parties: CoachingParties,
        actorId: String,
        planTitle: String? = null,
        note: String? = null,
    ) {
        events.save(
            CoachingEventEntity(
                type = type,
                linkId = parties.linkId,
                coachId = parties.coachId,
                studentId = parties.studentId,
                actorId = actorId,
                planTitle = planTitle?.take(MAX_TITLE_LENGTH),
                note = note,
            ),
        )
    }

    /** События, в которых вызывающий участвует как тренер или клиент. */
    @Transactional(readOnly = true)
    fun listMine(
        limit: Int,
        auth: AuthContext,
    ): List<CoachingEventEntity> {
        val caller = auth.requireUserId()
        val size = if (limit in 1..MAX_LIMIT) limit else DEFAULT_LIMIT
        return events.findByCoachIdOrStudentIdOrderByCreatedAtDesc(caller, caller, PageRequest.of(0, size))
    }

    private companion object {
        const val DEFAULT_LIMIT = 50
        const val MAX_LIMIT = 100
        const val MAX_TITLE_LENGTH = 255
    }
}
