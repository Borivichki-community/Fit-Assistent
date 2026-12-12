package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

/** Дневник клиента глазами тренера: «план против факта», приёмы пищи и назначение рациона. */
data class ClientDiaryState(
    val coachId: UserId = UserId(""),
    val studentId: UserId = UserId(""),
    val today: LocalDate = LocalDate(1970, 1, 1),
    val selectedDate: LocalDate = LocalDate(1970, 1, 1),
    /** Записи недели, в которую входит выбранная дата. */
    val week: WeekDiary = WeekDiary.Loading,
    val client: ClientSummary = ClientSummary(),
    val assignSheet: AssignSheet? = null,
    val note: NoteEditor? = null,
    val targetsEditor: TargetsEditor? = null,
    val isApproving: Boolean = false,
    /** Замечания показанной недели. */
    val dayNotes: Map<LocalDate, CoachDayNote> = emptyMap(),
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data object Loaded : Content
        data class Error(val message: String) : Content
    }

    sealed interface WeekDiary {
        data object Loading : WeekDiary
        data class Loaded(
            val meals: List<DatedMeal>,
            /** Тренировки клиента за неделю: тренер видит и правит их, как блюда. */
            val workouts: List<dev.andre.nutritionist.domain.model.ExerciseRecord> = emptyList(),
        ) : WeekDiary
        data class Unavailable(val reason: String) : WeekDiary
    }

    data class AssignSheet(
        val selectedPlanId: MealPlanTemplateId? = null,
        /** Какие планы предлагаются: питания или упражнений. */
        val kind: dev.andre.nutritionist.domain.model.PlanKind = dev.andre.nutritionist.domain.model.PlanKind.MEAL,
        val startDate: LocalDate,
        val note: String = "",
        /** null — доступ без срока. */
        val accessDays: Int? = null,
        /** true — план сразу ставится с даты старта; false — уходит клиенту на согласование. */
        val placeOnDate: Boolean = false,
        val isSending: Boolean = false,
        /** Выбранные в календаре даты дней плана; пусто — дни идут подряд от старта. */
        val dates: List<LocalDate> = emptyList(),
        /** Открытый календарь выбора дат. */
        val calendar: DateChoice? = null,
    )

    data class DateChoice(
        val selected: Set<LocalDate>,
        /** Любой день показанного месяца. */
        val month: LocalDate,
    )

    /** Нормы, которые тренер назначает клиенту: текст полей и ход отправки. */
    data class TargetsEditor(
        val calories: String = "",
        val proteins: String = "",
        val fats: String = "",
        val carbs: String = "",
        val isSaving: Boolean = false,
        val error: String? = null,
    )

    data class NoteEditor(val text: String = "", val isSending: Boolean = false, val key: IdempotencyKey? = null)
}

enum class TargetField { CALORIES, PROTEINS, FATS, CARBS }

/** Сведения о клиенте и связи с ним. */
data class ClientSummary(
    val link: dev.andre.nutritionist.domain.model.CoachStudentLink? = null,
    val overview: CoachClientOverview = CoachClientOverview(),
    /** Планы этого клиента и общие планы тренера: их можно назначить. */
    val plans: List<MealPlanTemplate> = emptyList(),
)

sealed interface ClientDiaryEvent {
    sealed interface Ui : ClientDiaryEvent {
        data class Load(val coachId: UserId, val studentId: UserId, val openAssign: Boolean = false) : Ui
        data object Retry : Ui

        /** Потянули список вниз: данные перечитываются, показанное остаётся на экране. */
        data object Refresh : Ui
        data class DateSelected(val dateEpochMs: Long) : Ui
        data object PreviousWeek : Ui
        data object NextWeek : Ui
        data object OpenAssign : Ui
        data object CloseAssign : Ui
        data class AssignPlanSelected(val planId: MealPlanTemplateId) : Ui

        /** Назначить план питания или план упражнений. */
        data class AssignKindSelected(val kind: dev.andre.nutritionist.domain.model.PlanKind) : Ui

        /** Полночь выбранной даты по UTC, как отдаёт календарь. */
        data class AssignStartPicked(val utcDateMillis: Long) : Ui
        data object OpenAssignCalendar : Ui
        data class AssignDateToggled(val date: LocalDate) : Ui
        data class AssignMonthShifted(val months: Int) : Ui
        data object AssignDatesConfirmed : Ui
        data object CloseAssignCalendar : Ui
        data class AssignNoteChanged(val text: String) : Ui
        data class AssignAccessSelected(val days: Int?) : Ui
        data class AssignModeSelected(val placeOnDate: Boolean) : Ui
        data object SendAssignment : Ui
        data class CancelAssignment(val id: PlanAssignmentId) : Ui
        data object ApproveDay : Ui
        data object OpenNote : Ui
        data class NoteChanged(val text: String) : Ui
        data object SendNote : Ui
        data object CloseNote : Ui
        data class EntryClicked(val id: MealRecordId) : Ui
        data class AddEntryClicked(val type: MealType) : Ui
        data class EditEntryClicked(val id: MealRecordId) : Ui
        data class WorkoutClicked(val id: dev.andre.nutritionist.domain.model.ExerciseRecordId) : Ui
        data object AddWorkoutClicked : Ui
        /** Тренер изменил запись: неделя читается заново. */
        data class EntriesChanged(val message: String) : Ui
        data object OpenPlans : Ui
        data object OpenTargets : Ui
        data object CloseTargets : Ui
        data class TargetChanged(val field: TargetField, val text: String) : Ui
        data object SaveTargets : Ui
        data object ResetTargets : Ui
    }

    sealed interface Internal : ClientDiaryEvent {
        data class Loaded(
            val client: ClientSummary,
            val week: ClientDiaryState.WeekDiary,
            val dayNotes: List<CoachDayNote> = emptyList(),
        ) : Internal
        data class LoadFailed(val message: String) : Internal
        data class WeekLoaded(
            val monday: LocalDate,
            val week: ClientDiaryState.WeekDiary,
            val dayNotes: List<CoachDayNote> = emptyList(),
        ) : Internal
        data class Assigned(
            val assignment: PlanAssignment,
            val accessTermFailed: Boolean,
            val placedOnDate: Boolean = false,
        ) : Internal
        /** @param copy копия общего плана, оставшаяся у клиента: повтор назначает уже её. */
        data class AssignFailed(val message: String, val copy: MealPlanTemplate? = null) : Internal
        data class Cancelled(val assignment: PlanAssignment) : Internal
        data class FeedbackSent(val text: String, val isApproval: Boolean, val day: LocalDate? = null) : Internal
        data class FeedbackFailed(val isApproval: Boolean) : Internal
        data class ActionFailed(val message: String) : Internal
        data class TargetsSaved(val targets: dev.andre.nutritionist.domain.model.ClientTargets, val isReset: Boolean) : Internal
        data class TargetsFailed(val message: String) : Internal
    }
}

sealed interface ClientDiaryCommand {
    data class Load(val coachId: UserId, val studentId: UserId, val date: LocalDate) : ClientDiaryCommand
    data class LoadWeek(val studentId: UserId, val date: LocalDate, val linkId: CoachLinkId? = null) :
        ClientDiaryCommand
    data class Assign(
        val link: dev.andre.nutritionist.domain.model.CoachStudentLink,
        val planId: MealPlanTemplateId,
        val note: String,
        val startDate: LocalDate,
        val accessDays: Int?,
        /** Выбран общий план: клиенту сначала делается его копия. */
        val isShared: Boolean = false,
        /** Сдвиги дней плана от даты старта; пусто — дни подряд. */
        val dayOffsets: List<Int> = emptyList(),
        val placeOnDate: Boolean = false,
    ) : ClientDiaryCommand
    data class Cancel(val id: PlanAssignmentId) : ClientDiaryCommand
    data class SetTargets(
        val clientId: UserId,
        val calories: Int,
        val proteinsGrams: Double,
        val fatsGrams: Double,
        val carbsGrams: Double,
    ) : ClientDiaryCommand
    data class ResetTargets(val clientId: UserId) : ClientDiaryCommand
    data class SendFeedback(
        val link: dev.andre.nutritionist.domain.model.CoachStudentLink,
        val text: String,
        val key: IdempotencyKey,
        val isApproval: Boolean,
        val day: LocalDate? = null,
    ) : ClientDiaryCommand
}

sealed interface ClientDiaryNews {
    data class ShowSnackbar(val message: String) : ClientDiaryNews
    data class OpenRecipe(val id: RecipeId) : ClientDiaryNews
    data class OpenProduct(val id: ProductId) : ClientDiaryNews
    data class EditEntry(val target: ClientEntryTarget) : ClientDiaryNews
    /** Тренировка клиента открывается экраном упражнения; [record] == null — добавить новую. */
    data class EditWorkout(
        val clientId: UserId,
        val date: LocalDate,
        val record: dev.andre.nutritionist.domain.model.ExerciseRecord?,
    ) : ClientDiaryNews
    data object OpenPlans : ClientDiaryNews
}
