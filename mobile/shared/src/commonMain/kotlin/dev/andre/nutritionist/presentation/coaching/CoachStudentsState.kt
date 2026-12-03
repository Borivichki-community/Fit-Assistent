package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

enum class CoachClientFilter { ALL, NEEDS_ATTENTION }

/** Запись дневника вместе с локальной датой, на которую она приходится. */
data class DatedMeal(val date: LocalDate, val record: MealRecord)

/** Что известно о клиенте. null означает «загрузить не удалось или доступа нет». */
data class CoachClientOverview(
    val name: String? = null,
    val avatar: ImageId? = null,
    /** Записи за последнюю неделю. */
    val meals: List<DatedMeal>? = null,
    val targets: ClientTargets? = null,
    val assignments: List<PlanAssignment>? = null,
)

data class CoachStudentsState(
    val currentUserId: UserId = UserId(""),
    val studentIdInput: String = "",
    val found: List<PublicProfile> = emptyList(),
    val canViewDiary: Boolean = true,
    val isInviting: Boolean = false,
    val links: List<CoachStudentLink> = emptyList(),
    val content: Content = Content.Loading,
    val searchQuery: String = "",
    val showInviteForm: Boolean = false,
    val feedback: FeedbackEditor? = null,
    val overview: Map<UserId, CoachClientOverview> = emptyMap(),
    val filter: CoachClientFilter = CoachClientFilter.ALL,
    val today: LocalDate = LocalDate(1970, 1, 1),
    val busyLinkIds: Set<CoachLinkId> = emptySet(),
) {
    data class FeedbackEditor(val linkId: CoachLinkId, val text: String = "", val status: FeedbackStatus = FeedbackStatus.Draft)

    sealed interface FeedbackStatus {
        data object Draft : FeedbackStatus
        data object Sending : FeedbackStatus
        data class Failed(val key: IdempotencyKey) : FeedbackStatus
    }

    sealed interface Content {
        data object Loading : Content
        data class Loaded(val links: List<CoachStudentLink>) : Content
        data class Error(val message: String) : Content
    }
}
