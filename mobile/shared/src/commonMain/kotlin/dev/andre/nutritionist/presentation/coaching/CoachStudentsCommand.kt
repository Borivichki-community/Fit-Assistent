package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.IdempotencyKey

import dev.andre.nutritionist.domain.model.UserId

sealed interface CoachStudentsCommand {
    data class LoadLinks(val coachUserId: UserId) : CoachStudentsCommand
    data class PublishFeedback(
        val linkId: CoachLinkId,
        val text: String,
        val key: IdempotencyKey?,
    ) : CoachStudentsCommand
    data class RespondRequest(val linkId: CoachLinkId, val accept: Boolean) : CoachStudentsCommand
    /** [releaseTargetsOf]: клиент действующей связи, которому возвращается автоматический расчёт норм. */
    data class EndLink(val linkId: CoachLinkId, val releaseTargetsOf: UserId? = null) : CoachStudentsCommand
    data class SearchPeople(val query: String) : CoachStudentsCommand
    data class InviteStudent(
        val coachUserId: UserId,
        val studentId: UserId,
        val canViewDiary: Boolean,
    ) : CoachStudentsCommand
}
