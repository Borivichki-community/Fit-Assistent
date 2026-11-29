package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter

class CoachStudentsUiStateMapper : UiStateMapper<CoachStudentsState, CoachStudentsUiState> {

    override fun map(state: CoachStudentsState): CoachStudentsUiState {
        val links = (state.content as? CoachStudentsState.Content.Loaded)?.links.orEmpty()
            .map { it.toUiModel(state.feedback, state.overview[it.studentId]) }
        val query = state.searchQuery.trim()
        val content = when (val content = state.content) {
            CoachStudentsState.Content.Loading -> CoachStudentsUiState.Content.Loading
            is CoachStudentsState.Content.Loaded -> CoachStudentsUiState.Content.Success(
                links = links.filter {
                    it.matches(state.filter) &&
                        (it.studentLabel.contains(query, ignoreCase = true) || it.studentId.raw.contains(query, ignoreCase = true))
                },
            )
            is CoachStudentsState.Content.Error -> CoachStudentsUiState.Content.Error(content.message)
        }
        return CoachStudentsUiState(
            studentIdInput = state.studentIdInput,
            canViewDiary = state.canViewDiary,
            isInviting = state.isInviting,
            content = content,
            searchQuery = state.searchQuery,
            showInviteForm = state.showInviteForm,
            filter = state.filter,
            filters = CoachClientFilter.entries.map { filter ->
                CoachClientFilterUiModel(filter, links.count { it.matches(filter) }.toString())
            },
        )
    }

    private fun CoachStudentLink.toUiModel(
        editor: CoachStudentsState.FeedbackEditor?,
        overview: CoachClientOverview?,
    ): CoachStudentLinkUiModel =
        CoachStudentLinkUiModel(
        linkId = id,
        studentId = studentId,
        studentLabel = overview?.name ?: studentId.raw,
        status = status,
        statusLabel = when (status) {
            CoachLinkStatus.PENDING -> "PENDING"
            CoachLinkStatus.ACTIVE -> "ACTIVE"
            CoachLinkStatus.REVOKED -> "REVOKED"
            CoachLinkStatus.UNSPECIFIED -> "UNSPECIFIED"
        },
        canViewDiary = canViewDiary,
        diaryAccessLabel = if (canViewDiary) "Доступ к дневнику: Да" else "Доступ к дневнику: Нет",
        canOpenDiary = status == CoachLinkStatus.ACTIVE && canViewDiary,
        feedback = feedback,
        nutrition = overview?.meals?.let(::coachNutrition),
        feedbackEditor = editor?.takeIf { it.linkId == id }?.let {
            val canEdit = it.status != CoachStudentsState.FeedbackStatus.Sending
            FeedbackEditorUiModel(it.text, canEdit, canEdit && it.text.isNotBlank(), it.status is CoachStudentsState.FeedbackStatus.Failed)
        },
    )

    private fun CoachStudentLinkUiModel.matches(filter: CoachClientFilter): Boolean = when (filter) {
        CoachClientFilter.ALL -> true
        CoachClientFilter.NEEDS_ATTENTION -> status == CoachLinkStatus.PENDING || nutrition?.hasEntries == false
        CoachClientFilter.ACTIVE -> status == CoachLinkStatus.ACTIVE
    }

}

internal fun coachNutrition(meals: List<MealRecord>): CoachClientNutritionUiModel {
    val totals = NutritionCalculator.sumNutrition(meals.map { it.nutrition })
    val costs = meals.mapNotNull { it.cost }
    val totalCost = costs.takeIf { it.isNotEmpty() && it.size == meals.size }
        ?.reduce { sum, cost -> sum + cost }
    return CoachClientNutritionUiModel(
        calories = NutritionFormatter.formatCaloriesNumber(totals.calories),
        proteins = NutritionFormatter.formatMacroValue(totals.proteins),
        fats = NutritionFormatter.formatMacroValue(totals.fats),
        carbs = NutritionFormatter.formatMacroValue(totals.carbs),
        costLabel = totalCost?.let(MoneyFormatter::format),
        hasEntries = meals.isNotEmpty(),
    )
}
