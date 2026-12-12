package dev.andre.nutritionist.presentation.exercises

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ExerciseCardRepository
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.usecase.WorkoutCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/** Поля формы карточки упражнения. */
enum class ExerciseField { TITLE, MUSCLE, DESCRIPTION, INSTRUCTIONS, SETS, REPS, MINUTES, MET }

data class ExerciseDetailState(
    val day: LocalDate? = null,
    val card: ExerciseCard? = null,
    val me: UserId? = null,
    val form: Form? = null,
    val workout: Workout = Workout(),
    /** Подходы прошлой тренировки с этой карточкой. */
    val lastSets: List<ExerciseSet> = emptyList(),
    /** Прошлые тренировки с этой карточкой, новые первыми: история и личные рекорды. */
    val history: List<ExerciseRecord> = emptyList(),
    val bodyWeightKg: Double = WorkoutCalculator.DEFAULT_BODY_WEIGHT_KG,
    /** Открыта записанная тренировка: «Записать» меняет её, а не добавляет новую. */
    val record: ExerciseRecord? = null,
    /** Запись без карточки (внесена вручную): действия карточки скрыты. */
    val isRecordOnly: Boolean = false,
    val isBusy: Boolean = false,
    /** Выбор своего плана и дня, куда встанет упражнение. */
    val planPicker: PlanPicker? = null,
    /** Карточка открыта из каталога дня (дневник, «Сегодня»): галочка сверху записывает её в этот день. */
    val quickAdd: Boolean = false,
    /** Своя копия этой чужой карточки в «Моих». */
    val ownCopyId: ExerciseCardId? = null,
    /** Отдых между подходами, секунды; последнее значение запоминается для упражнения. */
    val restSeconds: Int = ExerciseLabels.DEFAULT_REST_SECONDS,
    /** Идёт отдых: когда он закончится (мс с начала эпохи). */
    val restEndsAtMs: Long? = null,
    /** Режим «Начать тренировку»: подход → отдых → следующий подход. */
    val session: Session? = null,
    val content: Content = Content.Loading,
) {
    /** [current] — подход, который делается сейчас; [done] — отмеченные подходы. */
    data class Session(
        val current: Int = 0,
        val done: Set<Int> = emptySet(),
        val isFinished: Boolean = false,
    )

    data class PlanPicker(
        val plans: List<PlanOption> = emptyList(),
        val selected: Set<dev.andre.nutritionist.domain.model.MealPlanTemplateId> = emptySet(),
        val day: Int = 1,
        val isLoading: Boolean = true,
    )

    data class PlanOption(val id: dev.andre.nutritionist.domain.model.MealPlanTemplateId, val title: String, val days: Int)

    sealed interface Content {
        data object Loading : Content
        data object Ready : Content
        data class Error(val message: String) : Content
    }

    /** Текст полей правки; карточка создаётся или меняется только по «Сохранить». */
    data class Form(
        val title: String = "",
        val muscleGroup: String = "",
        val kind: ExerciseKind = ExerciseKind.STRENGTH,
        val description: String = "",
        val instructions: String = "",
        val sets: String = "",
        val reps: String = "",
        val minutes: String = "",
        val met: String = "",
        val error: String? = null,
        /** Черновое фото новой карточки: живёт на телефоне до сохранения. */
        val imageId: dev.andre.nutritionist.domain.model.ImageId? = null,
    )

    /** Запись тренировки дня: подходы «повторы и вес» или минуты. */
    data class Workout(
        val sets: List<SetDraft> = emptyList(),
        val minutes: String = "",
    )

    data class SetDraft(val reps: String, val weight: String)
}

sealed interface ExerciseDetailEvent {
    sealed interface Ui : ExerciseDetailEvent {
        /** [id] == null — новая карточка; [day] — день, в который записывается тренировка. */
        data class Load(
            val id: ExerciseCardId?,
            val day: LocalDate,
            val recordId: ExerciseRecordId? = null,
            /** Открыта из каталога дня: галочка сверху записывает упражнение в [day]. */
            val quickAdd: Boolean = false,
        ) : Ui
        data object DeleteRecordClicked : Ui
        data object EditClicked : Ui
        data object CancelEditClicked : Ui
        data class FieldChanged(val field: ExerciseField, val text: String) : Ui
        data class KindSelected(val kind: ExerciseKind) : Ui
        data object SaveClicked : Ui
        data object DeleteClicked : Ui
        data object PublishClicked : Ui
        data object FavoriteClicked : Ui
        /** «Добавить в мои»: своя копия сразу на телефоне, на сервер — фоном. */
        data object AddToMineClicked : Ui
        /** Галочка сверху или «Добавить в день»: упражнение с нормой карточки записывается в день. */
        data object QuickAddClicked : Ui
        data object StartWorkoutClicked : Ui
        data class SetDoneClicked(val index: Int) : Ui
        data object SkipRestClicked : Ui
        data object FinishWorkoutClicked : Ui
        data object StopWorkoutClicked : Ui
        /** Таймер отдыха вне режима тренировки. */
        data object RestStartClicked : Ui
        data class RestPresetSelected(val seconds: Int) : Ui
        /** Своё время отдыха: «90» (секунды) или «1:30». */
        data class RestCustomEntered(val text: String) : Ui
        /** Кнопки «−» и «+» у полей нормы в форме. */
        data class FieldStepped(val field: ExerciseField, val delta: Int) : Ui
        data class MuscleToggled(val muscle: String) : Ui
        data object ShareClicked : Ui
        data class SetRepsChanged(val index: Int, val text: String) : Ui
        data class SetWeightChanged(val index: Int, val text: String) : Ui
        data object AddSetClicked : Ui
        data class RemoveSetClicked(val index: Int) : Ui
        data class WorkoutMinutesChanged(val text: String) : Ui
        data object LogClicked : Ui
        data object ToPlanClicked : Ui
        data class PlanToggled(val id: dev.andre.nutritionist.domain.model.MealPlanTemplateId) : Ui
        data class PlanDayChanged(val delta: Int) : Ui
        data object PlanConfirmClicked : Ui
        data object PlanPickerDismissed : Ui
        /** Новое фото отправлено (или убрано) редактором фото. */
        data class PhotoChanged(val imageId: dev.andre.nutritionist.domain.model.ImageId?) : Ui
    }

    sealed interface Internal : ExerciseDetailEvent {
        data class Loaded(
            val card: ExerciseCard?,
            val me: UserId?,
            val lastSets: List<ExerciseSet>,
            val bodyWeightKg: Double?,
            val history: List<ExerciseRecord> = emptyList(),
            val record: ExerciseRecord? = null,
            val restSeconds: Int? = null,
            val ownCopyId: ExerciseCardId? = null,
        ) : Internal
        data object RecordDeleted : Internal
        data object LoadFailed : Internal
        data class CardChanged(val card: ExerciseCard, val message: String?) : Internal
        data class ActionFailed(val message: String) : Internal
        data object Deleted : Internal
        data class AddedToMine(val card: ExerciseCard) : Internal
        data class RestStarted(val endsAtMs: Long) : Internal
        data class RestFinished(val endsAtMs: Long) : Internal
        data class Logged(val isRecord: Boolean = false) : Internal
        data class PlansLoaded(val plans: List<ExerciseDetailState.PlanOption>) : Internal
        data object PlacedInPlan : Internal
    }
}

sealed interface ExerciseDetailCommand {
    data class Load(val id: ExerciseCardId?, val day: LocalDate, val recordId: ExerciseRecordId? = null) : ExerciseDetailCommand
    data class DeleteRecord(val id: ExerciseRecordId) : ExerciseDetailCommand
    data class Save(val card: ExerciseCard) : ExerciseDetailCommand
    data class Delete(val id: ExerciseCardId) : ExerciseDetailCommand
    data class Publish(val id: ExerciseCardId, val visibility: ContentVisibility) : ExerciseDetailCommand
    data class SetFavorite(val card: ExerciseCard, val favorite: Boolean) : ExerciseDetailCommand
    data class AddToMine(val card: ExerciseCard) : ExerciseDetailCommand
    data class SaveRest(val id: ExerciseCardId, val seconds: Int) : ExerciseDetailCommand

    /** Таймер отдыха: один на экран, новый заменяет прежний. */
    sealed interface Rest : ExerciseDetailCommand
    data class StartRest(val seconds: Int) : Rest
    data object CancelRest : Rest
    data class Log(val record: ExerciseRecord) : ExerciseDetailCommand
    data object LoadPlans : ExerciseDetailCommand
    data class Place(
        val food: dev.andre.nutritionist.domain.usecase.PlannedFood,
        val placement: dev.andre.nutritionist.domain.usecase.MealPlanPlacement,
    ) : ExerciseDetailCommand
}

sealed interface ExerciseDetailNews {
    data object Close : ExerciseDetailNews
    /** Тренировка записана: экран сразу уходит к тренировке дня, сообщение показывается коротко поверх. */
    data class Logged(val message: String) : ExerciseDetailNews
    data class ShowMessage(val message: String) : ExerciseDetailNews
    data class Share(val link: CardLink) : ExerciseDetailNews
    data class OpenCard(val id: ExerciseCardId) : ExerciseDetailNews
    /** Отдых закончился: телефон вибрирует. */
    data object RestFinished : ExerciseDetailNews
}

class ExerciseDetailUpdate : DslUpdate<ExerciseDetailState, ExerciseDetailEvent, ExerciseDetailCommand, ExerciseDetailNews>() {

    override fun NextBuilder<ExerciseDetailState, ExerciseDetailCommand, ExerciseDetailNews>.update(event: ExerciseDetailEvent) {
        when (event) {
            is ExerciseDetailEvent.Ui.Load -> {
                state { ExerciseDetailState(day = event.day, quickAdd = event.quickAdd && event.recordId == null) }
                commands(ExerciseDetailCommand.Load(event.id, event.day, event.recordId))
            }

            is ExerciseDetailEvent.Internal.Loaded -> {
                val record = event.record
                // Запись без карточки открывается как карточка из самой записи: её подходы и минуты правятся так же.
                val card = event.card ?: record?.let {
                    ExerciseCard(
                        id = ExerciseCardId("record-${it.id.raw}"),
                        title = it.name,
                        kind = if (it.sets.isNotEmpty()) ExerciseKind.STRENGTH else ExerciseKind.CARDIO,
                        met = if (it.minutes > 0) it.caloriesBurned * 60.0 / (it.minutes * (event.bodyWeightKg ?: WorkoutCalculator.DEFAULT_BODY_WEIGHT_KG)) else 0.0,
                        authorType = RecipeAuthorType.SYSTEM,
                    )
                }
                val weight = event.bodyWeightKg?.takeIf { it > 0.0 } ?: WorkoutCalculator.DEFAULT_BODY_WEIGHT_KG
                state {
                    copy(
                        card = card,
                        me = event.me,
                        lastSets = event.lastSets,
                        history = event.history,
                        bodyWeightKg = weight,
                        // Новая карточка сразу открывается правкой.
                        form = if (card == null) ExerciseDetailState.Form(sets = "3", reps = "10") else null,
                        workout = record?.let { recordWorkout(it) } ?: card?.let { startWorkout(it, event.lastSets) } ?: ExerciseDetailState.Workout(),
                        record = record,
                        isRecordOnly = event.card == null && record != null,
                        restSeconds = event.restSeconds?.takeIf { it in MIN_REST..MAX_REST } ?: restSeconds,
                        ownCopyId = event.ownCopyId,
                        content = ExerciseDetailState.Content.Ready,
                    )
                }
            }

            ExerciseDetailEvent.Internal.LoadFailed ->
                state { copy(content = ExerciseDetailState.Content.Error("Не удалось открыть упражнение")) }

            ExerciseDetailEvent.Ui.EditClicked -> {
                val card = state.card ?: return
                if (!state.isOwn()) return
                state { copy(form = card.toForm()) }
            }

            ExerciseDetailEvent.Ui.CancelEditClicked -> {
                if (state.card == null) news(ExerciseDetailNews.Close) else state { copy(form = null) }
            }

            is ExerciseDetailEvent.Ui.FieldChanged -> {
                val form = state.form ?: return
                val text = event.text
                state {
                    copy(
                        form = when (event.field) {
                            ExerciseField.TITLE -> form.copy(title = text.take(MAX_TITLE))
                            ExerciseField.MUSCLE -> form.copy(muscleGroup = text.take(MAX_MUSCLE))
                            ExerciseField.DESCRIPTION -> form.copy(description = text.take(MAX_TEXT))
                            ExerciseField.INSTRUCTIONS -> form.copy(instructions = text.take(MAX_TEXT))
                            ExerciseField.SETS -> form.copy(sets = text.digits(2))
                            ExerciseField.REPS -> form.copy(reps = text.digits(3))
                            ExerciseField.MINUTES -> form.copy(minutes = text.digits(3))
                            ExerciseField.MET -> form.copy(met = text.decimal())
                        }.copy(error = null),
                    )
                }
            }

            is ExerciseDetailEvent.Ui.KindSelected -> state { copy(form = form?.copy(kind = event.kind)) }

            is ExerciseDetailEvent.Ui.FieldStepped -> {
                val form = state.form ?: return
                state {
                    copy(
                        form = when (event.field) {
                            ExerciseField.SETS -> form.copy(sets = form.sets.stepped(event.delta, 1, MAX_FORM_SETS))
                            ExerciseField.REPS -> form.copy(reps = form.reps.stepped(event.delta, 1, MAX_REPS))
                            ExerciseField.MINUTES -> form.copy(minutes = form.minutes.stepped(event.delta * MINUTES_STEP, MINUTES_STEP, MAX_MINUTES))
                            ExerciseField.MET -> {
                                val current = form.met.replace(',', '.').toDoubleOrNull() ?: defaultMet(form.kind)
                                val next = (current + event.delta * MET_STEP).coerceIn(MET_STEP, MAX_MET)
                                form.copy(met = ExerciseLabels.met(next))
                            }
                            ExerciseField.TITLE, ExerciseField.MUSCLE, ExerciseField.DESCRIPTION, ExerciseField.INSTRUCTIONS -> form
                        }.copy(error = null),
                    )
                }
            }

            is ExerciseDetailEvent.Ui.MuscleToggled -> {
                val form = state.form ?: return
                val chosen = ExerciseLabels.muscleList(form.muscleGroup)
                val next = if (chosen.any { it.equals(event.muscle, ignoreCase = true) }) {
                    chosen.filterNot { it.equals(event.muscle, ignoreCase = true) }
                } else {
                    chosen + event.muscle
                }
                state { copy(form = form.copy(muscleGroup = next.joinToString(", ").take(MAX_MUSCLE))) }
            }

            ExerciseDetailEvent.Ui.SaveClicked -> {
                val form = state.form ?: return
                if (state.isBusy) return
                if (form.title.isBlank()) {
                    state { copy(form = form.copy(error = "Назовите упражнение")) }
                    return
                }
                val base = state.card ?: ExerciseCard(id = ExerciseCardId.generate(), title = "")
                val card = base.copy(
                    title = form.title.trim(),
                    muscleGroup = form.muscleGroup.trim(),
                    kind = form.kind,
                    description = form.description.trim(),
                    instructions = form.instructions.trim(),
                    defaultSets = form.sets.toIntOrNull() ?: 0,
                    defaultReps = form.reps.toIntOrNull() ?: 0,
                    defaultMinutes = form.minutes.toIntOrNull() ?: 0,
                    met = form.met.replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..MAX_MET } ?: defaultMet(form.kind),
                )
                state { copy(isBusy = true) }
                commands(ExerciseDetailCommand.Save(card))
            }

            ExerciseDetailEvent.Ui.DeleteClicked -> {
                val card = state.card ?: return
                if (!state.isOwn() || state.isBusy) return
                state { copy(isBusy = true) }
                commands(ExerciseDetailCommand.Delete(card.id))
            }

            ExerciseDetailEvent.Ui.PublishClicked -> {
                val card = state.card ?: return
                if (!state.isOwn() || state.isBusy) return
                val target = if (card.visibility == ContentVisibility.PUBLIC) ContentVisibility.PRIVATE else ContentVisibility.PUBLIC
                state { copy(isBusy = true) }
                commands(ExerciseDetailCommand.Publish(card.id, target))
            }

            ExerciseDetailEvent.Ui.FavoriteClicked -> {
                val card = state.card ?: return
                val favorite = !card.isFavorite
                state { copy(card = card.copy(isFavorite = favorite)) }
                commands(ExerciseDetailCommand.SetFavorite(card, favorite))
            }

            ExerciseDetailEvent.Ui.AddToMineClicked -> {
                val card = state.card ?: return
                if (state.isBusy || state.isOwn() || state.ownCopyId != null) return
                state { copy(isBusy = true) }
                commands(ExerciseDetailCommand.AddToMine(card))
            }

            ExerciseDetailEvent.Ui.QuickAddClicked -> logWorkout(state.workout.sets, fallbackToCard = true)

            ExerciseDetailEvent.Ui.StartWorkoutClicked -> {
                if (state.workout.sets.none { (it.reps.toIntOrNull() ?: 0) > 0 }) {
                    news(ExerciseDetailNews.ShowMessage("Добавьте подходы, чтобы начать тренировку"))
                    return
                }
                state { copy(session = ExerciseDetailState.Session()) }
            }

            is ExerciseDetailEvent.Ui.SetDoneClicked -> {
                val session = state.session ?: return
                val sets = state.workout.sets
                if (event.index !in sets.indices || session.isFinished) return
                val done = if (event.index in session.done) session.done - event.index else session.done + event.index
                val next = sets.indices.firstOrNull { it !in done }
                state { copy(session = session.copy(current = next ?: session.current, done = done, isFinished = next == null)) }
                when {
                    next == null -> {
                        state { copy(restEndsAtMs = null) }
                        commands(ExerciseDetailCommand.CancelRest)
                    }
                    // Отдых начинается только после отмеченного подхода, снятая отметка его не запускает.
                    event.index !in session.done -> commands(ExerciseDetailCommand.StartRest(state.restSeconds))
                    else -> Unit
                }
            }

            ExerciseDetailEvent.Ui.SkipRestClicked -> {
                state { copy(restEndsAtMs = null) }
                commands(ExerciseDetailCommand.CancelRest)
            }

            ExerciseDetailEvent.Ui.StopWorkoutClicked -> {
                state { copy(session = null, restEndsAtMs = null) }
                commands(ExerciseDetailCommand.CancelRest)
            }

            ExerciseDetailEvent.Ui.FinishWorkoutClicked -> {
                val session = state.session ?: return
                val done = state.workout.sets.filterIndexed { index, _ -> index in session.done }
                if (done.isEmpty()) {
                    news(ExerciseDetailNews.ShowMessage("Отметьте хотя бы один сделанный подход"))
                    return
                }
                logWorkout(done, fallbackToCard = false)
            }

            ExerciseDetailEvent.Ui.RestStartClicked -> commands(ExerciseDetailCommand.StartRest(state.restSeconds))

            is ExerciseDetailEvent.Ui.RestPresetSelected -> chooseRest(event.seconds)

            is ExerciseDetailEvent.Ui.RestCustomEntered -> {
                val seconds = ExerciseLabels.parseRest(event.text)
                if (seconds == null || seconds !in MIN_REST..MAX_REST) {
                    news(ExerciseDetailNews.ShowMessage("Впишите отдых секундами (90) или минутами и секундами (1:30), до 60 минут"))
                    return
                }
                chooseRest(seconds)
            }

            is ExerciseDetailEvent.Internal.RestStarted -> state { copy(restEndsAtMs = event.endsAtMs) }

            is ExerciseDetailEvent.Internal.RestFinished -> {
                if (state.restEndsAtMs != event.endsAtMs) return
                state { copy(restEndsAtMs = null) }
                news(ExerciseDetailNews.RestFinished)
            }

            ExerciseDetailEvent.Ui.ShareClicked -> {
                val card = state.card ?: return
                val link = CardLink.OfExercise(card.id)
                when {
                    card.isPendingSync || !link.isOnServer ->
                        news(ExerciseDetailNews.ShowMessage("Ссылкой можно поделиться, когда упражнение сохранится на сервере"))
                    card.visibility == ContentVisibility.PRIVATE && state.isOwn() ->
                        news(ExerciseDetailNews.ShowMessage("Сначала опубликуйте упражнение: личное по ссылке не откроется"))
                    else -> news(ExerciseDetailNews.Share(link))
                }
            }

            is ExerciseDetailEvent.Ui.SetRepsChanged -> editSet(event.index) { it.copy(reps = event.text.digits(3)) }
            is ExerciseDetailEvent.Ui.SetWeightChanged -> editSet(event.index) { it.copy(weight = event.text.decimal()) }
            ExerciseDetailEvent.Ui.AddSetClicked -> {
                val sets = state.workout.sets
                if (sets.size >= MAX_SETS) return
                val next = sets.lastOrNull() ?: ExerciseDetailState.SetDraft(reps = "10", weight = "")
                state { copy(workout = workout.copy(sets = sets + next)) }
            }
            is ExerciseDetailEvent.Ui.RemoveSetClicked -> {
                val sets = state.workout.sets
                if (event.index !in sets.indices) return
                state { copy(workout = workout.copy(sets = sets.filterIndexed { index, _ -> index != event.index })) }
            }
            is ExerciseDetailEvent.Ui.WorkoutMinutesChanged ->
                state { copy(workout = workout.copy(minutes = event.text.digits(3))) }

            ExerciseDetailEvent.Ui.LogClicked -> logWorkout(state.workout.sets, fallbackToCard = false)

            ExerciseDetailEvent.Ui.DeleteRecordClicked -> {
                val record = state.record ?: return
                if (state.isBusy) return
                state { copy(isBusy = true) }
                commands(ExerciseDetailCommand.DeleteRecord(record.id))
            }
            ExerciseDetailEvent.Internal.RecordDeleted -> {
                state { copy(isBusy = false) }
                news(ExerciseDetailNews.ShowMessage("Удалено из тренировки"), ExerciseDetailNews.Close)
            }

            is ExerciseDetailEvent.Ui.PhotoChanged -> state {
                // У новой карточки фото черновое: оно в форме, пока карточку не сохранят.
                if (card == null) copy(form = form?.copy(imageId = event.imageId)) else copy(card = card.copy(imageId = event.imageId))
            }

            ExerciseDetailEvent.Ui.ToPlanClicked -> {
                if (state.card == null) return
                state { copy(planPicker = ExerciseDetailState.PlanPicker()) }
                commands(ExerciseDetailCommand.LoadPlans)
            }
            is ExerciseDetailEvent.Internal.PlansLoaded -> {
                val picker = state.planPicker ?: return
                state { copy(planPicker = picker.copy(plans = event.plans, isLoading = false, selected = event.plans.singleOrNull()?.let { setOf(it.id) }.orEmpty())) }
            }
            is ExerciseDetailEvent.Ui.PlanToggled -> {
                val picker = state.planPicker ?: return
                val selected = if (event.id in picker.selected) picker.selected - event.id else picker.selected + event.id
                state { copy(planPicker = picker.copy(selected = selected)) }
            }
            is ExerciseDetailEvent.Ui.PlanDayChanged -> {
                val picker = state.planPicker ?: return
                val maxDays = picker.plans.filter { it.id in picker.selected }.minOfOrNull { it.days }?.coerceAtLeast(1) ?: MAX_PLAN_DAYS
                state { copy(planPicker = picker.copy(day = (picker.day + event.delta).coerceIn(1, maxDays))) }
            }
            ExerciseDetailEvent.Ui.PlanPickerDismissed -> state { copy(planPicker = null) }
            ExerciseDetailEvent.Ui.PlanConfirmClicked -> {
                val picker = state.planPicker ?: return
                val card = state.card ?: return
                if (picker.selected.isEmpty()) {
                    news(ExerciseDetailNews.ShowMessage("Выберите план"))
                    return
                }
                state { copy(planPicker = picker.copy(isLoading = true)) }
                commands(
                    ExerciseDetailCommand.Place(
                        food = ExerciseLabels.plannedFood(card),
                        placement = dev.andre.nutritionist.domain.usecase.MealPlanPlacement(
                            plans = picker.selected,
                            meal = dev.andre.nutritionist.domain.model.MealType.SNACK,
                            dayNumber = picker.day,
                        ),
                    ),
                )
            }
            ExerciseDetailEvent.Internal.PlacedInPlan -> {
                state { copy(planPicker = null) }
                news(ExerciseDetailNews.ShowMessage("Добавлено в раздел «Тренировка» плана"))
            }

            is ExerciseDetailEvent.Internal.CardChanged -> {
                state { copy(card = event.card, form = null, isBusy = false, workout = if (card == null) startWorkout(event.card, lastSets) else workout) }
                event.message?.let { news(ExerciseDetailNews.ShowMessage(it)) }
            }

            is ExerciseDetailEvent.Internal.ActionFailed -> {
                state { copy(isBusy = false, planPicker = planPicker?.copy(isLoading = false)) }
                news(ExerciseDetailNews.ShowMessage(event.message))
            }

            ExerciseDetailEvent.Internal.Deleted -> {
                state { copy(isBusy = false) }
                news(ExerciseDetailNews.ShowMessage("Упражнение удалено"), ExerciseDetailNews.Close)
            }

            is ExerciseDetailEvent.Internal.AddedToMine -> {
                state { copy(isBusy = false, ownCopyId = event.card.id) }
                news(
                    ExerciseDetailNews.ShowMessage(
                        if (event.card.isPendingSync) "Добавлено в «Мои». На сервер отправится при связи" else "Добавлено в «Мои»",
                    ),
                )
            }

            is ExerciseDetailEvent.Internal.Logged -> {
                state { copy(isBusy = false, session = null, restEndsAtMs = null) }
                news(
                    ExerciseDetailNews.Logged(
                        if (event.isRecord) "Новый личный рекорд! Записано в тренировку дня" else "Записано в тренировку дня",
                    ),
                )
            }
        }
    }

    /**
     * Записывает тренировку в день. [fallbackToCard] — быстрое добавление: без подходов и минут берутся минуты
     * карточки (или 10 минут), чтобы галочка всегда что-то записывала.
     */
    private fun NextBuilder<ExerciseDetailState, ExerciseDetailCommand, ExerciseDetailNews>.logWorkout(
        drafts: List<ExerciseDetailState.SetDraft>,
        fallbackToCard: Boolean,
    ) {
        val card = state.card ?: return
        val day = state.record?.day ?: state.day ?: return
        if (state.isBusy) return
        val sets = drafts.mapNotNull { draft ->
            val reps = draft.reps.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            ExerciseSet(reps, draft.weight.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, MAX_WEIGHT) ?: 0.0)
        }
        val typed = state.workout.minutes.toIntOrNull()?.takeIf { it > 0 }
        val minutes = typed ?: WorkoutCalculator.minutesFor(sets).takeIf { it > 0 }
            ?: card.defaultMinutes.takeIf { fallbackToCard && it > 0 }
            ?: DEFAULT_QUICK_MINUTES.takeIf { fallbackToCard }
            ?: 0
        if (minutes <= 0) {
            news(ExerciseDetailNews.ShowMessage("Добавьте подходы или минуты"))
            return
        }
        state { copy(isBusy = true) }
        commands(
            ExerciseDetailCommand.Log(
                ExerciseRecord(
                    id = state.record?.id ?: ExerciseRecordId.generate(),
                    day = day,
                    name = card.title,
                    minutes = minutes,
                    caloriesBurned = WorkoutCalculator.calories(card.met, state.bodyWeightKg, minutes),
                    cardId = card.id.takeUnless { state.isRecordOnly },
                    sets = sets,
                ),
            ),
        )
    }

    private fun NextBuilder<ExerciseDetailState, ExerciseDetailCommand, ExerciseDetailNews>.chooseRest(seconds: Int) {
        state { copy(restSeconds = seconds) }
        val card = state.card ?: return
        if (!state.isRecordOnly) commands(ExerciseDetailCommand.SaveRest(card.id, seconds))
    }

    private fun NextBuilder<ExerciseDetailState, ExerciseDetailCommand, ExerciseDetailNews>.editSet(
        index: Int,
        change: (ExerciseDetailState.SetDraft) -> ExerciseDetailState.SetDraft,
    ) {
        val sets = state.workout.sets
        if (index !in sets.indices) return
        state { copy(workout = workout.copy(sets = sets.mapIndexed { i, set -> if (i == index) change(set) else set })) }
    }

    private fun ExerciseDetailState.isOwn(): Boolean {
        val card = card ?: return true
        return card.authorType != RecipeAuthorType.SYSTEM && me != null && card.authorId == me
    }

    private companion object {
        const val MAX_TITLE = 120
        const val MAX_MUSCLE = 60
        const val MAX_TEXT = 2000
        const val MAX_SETS = 20
        const val MAX_MET = 25.0
        const val MAX_WEIGHT = 500.0
        const val MAX_PLAN_DAYS = 30
        const val DEFAULT_QUICK_MINUTES = 10
        const val MIN_REST = 5
        const val MAX_REST = 3600
        const val MAX_FORM_SETS = 20
        const val MAX_REPS = 100
        const val MAX_MINUTES = 600
        const val MINUTES_STEP = 5
        const val MET_STEP = 0.5

        /** «3» + 1 → «4»; пустое поле начинается с [step]; «−» до нуля очищает поле. */
        fun String.stepped(delta: Int, step: Int, max: Int): String {
            val next = ((toIntOrNull() ?: 0) + delta).coerceIn(0, max)
            return if (next <= 0) "" else if (isBlank() && delta > 0) step.toString() else next.toString()
        }

        fun String.digits(max: Int) = filter(Char::isDigit).take(max)

        fun String.decimal(): String {
            val clean = filter { it.isDigit() || it == ',' || it == '.' }.replace('.', ',')
            val parts = clean.split(',')
            return if (parts.size <= 1) clean.take(4) else "${parts[0].take(3)},${parts.drop(1).joinToString("").take(2)}"
        }

        fun defaultMet(kind: ExerciseKind): Double = when (kind) {
            ExerciseKind.STRENGTH -> 5.0
            ExerciseKind.CARDIO -> 7.0
            ExerciseKind.MOBILITY -> 2.5
        }

        /** Тренировка начинается с весов прошлого раза (или чуть больше), иначе — с подходов карточки. */
        fun startWorkout(card: ExerciseCard, last: List<ExerciseSet>): ExerciseDetailState.Workout {
            val suggested = WorkoutCalculator.nextSets(last, card.defaultReps)
            val sets = when {
                suggested.isNotEmpty() -> suggested.map { ExerciseDetailState.SetDraft(it.reps.toString(), it.weightKg.toWeightText()) }
                card.defaultSets > 0 -> List(card.defaultSets) {
                    ExerciseDetailState.SetDraft(card.defaultReps.takeIf { reps -> reps > 0 }?.toString() ?: "10", "")
                }
                else -> emptyList()
            }
            return ExerciseDetailState.Workout(sets = sets, minutes = card.defaultMinutes.takeIf { it > 0 && sets.isEmpty() }?.toString().orEmpty())
        }

        /** Записанная тренировка: её подходы и минуты в полях. */
        fun recordWorkout(record: ExerciseRecord) = ExerciseDetailState.Workout(
            sets = record.sets.map { ExerciseDetailState.SetDraft(it.reps.toString(), it.weightKg.toWeightText()) },
            minutes = record.minutes.takeIf { record.sets.isEmpty() && it > 0 }?.toString().orEmpty(),
        )

        fun Double.toWeightText(): String = if (this <= 0.0) "" else ExerciseLabels.weight(this).removeSuffix(" кг")

        fun ExerciseCard.toForm() = ExerciseDetailState.Form(
            title = title,
            muscleGroup = muscleGroup,
            kind = kind,
            description = description,
            instructions = instructions,
            sets = defaultSets.takeIf { it > 0 }?.toString().orEmpty(),
            reps = defaultReps.takeIf { it > 0 }?.toString().orEmpty(),
            minutes = defaultMinutes.takeIf { it > 0 }?.toString().orEmpty(),
            met = ExerciseLabels.met(met),
            imageId = imageId,
        )
    }
}

class ExerciseDetailCommandsFlowHandler(
    private val cards: ExerciseCardRepository,
    private val exercises: ExerciseRepository,
    private val profiles: ProfileRepository,
    private val userIdProvider: UserIdProvider,
    private val placeInPlans: dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase? = null,
    private val settings: dev.andre.nutritionist.domain.settings.AppSettingsRepository? = null,
    private val nowMillis: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() },
) : CommandsFlowHandler<ExerciseDetailCommand, ExerciseDetailEvent> {

    override fun handle(commands: Flow<ExerciseDetailCommand>): Flow<ExerciseDetailEvent> = channelFlow {
        var resting: Job? = null // mutable by design: новый отдых заменяет прежний
        commands.collect { command ->
            if (command is ExerciseDetailCommand.Rest) {
                resting?.cancel()
                resting = (command as? ExerciseDetailCommand.StartRest)?.let { rest ->
                    // Одно ожидание до конца отдыха, без ежесекундных пробуждений: отсчёт рисует экран.
                    launch {
                        val endsAt = nowMillis() + rest.seconds * MILLIS_PER_SECOND
                        send(ExerciseDetailEvent.Internal.RestStarted(endsAt))
                        delay(rest.seconds * MILLIS_PER_SECOND)
                        send(ExerciseDetailEvent.Internal.RestFinished(endsAt))
                    }
                }
            } else {
                launch { execute(command)?.let { send(it) } }
            }
        }
    }

    private suspend fun execute(command: ExerciseDetailCommand): ExerciseDetailEvent? = try {
        when (command) {
            is ExerciseDetailCommand.Load -> {
                val me = userIdProvider.getUserId()
                val record = command.recordId?.let { exercises.getRecord(it) }
                val card = command.id?.let { cards.get(it).getOrNull() ?: if (record == null) cards.get(it).getOrThrow() else null }
                val last = card?.let { exercises.lastSets(it.id, command.day) }.orEmpty()
                val history = card?.let { exercises.history(it.id) }.orEmpty()
                val weight = me?.let { profiles.observeProfile(it).firstOrNull()?.weightKg }
                val ownCopy = card?.takeIf { me != null && it.authorId != me }?.let { original ->
                    cards.observeCards().firstOrNull()?.firstOrNull { it.originId == original.id && it.authorId == me }?.id
                }
                ExerciseDetailEvent.Internal.Loaded(
                    card = card,
                    me = me,
                    lastSets = last,
                    bodyWeightKg = weight,
                    history = history,
                    record = record,
                    restSeconds = card?.let { settings?.settings?.value?.exerciseRestSeconds?.get(it.id.raw) },
                    ownCopyId = ownCopy,
                )
            }
            is ExerciseDetailCommand.Save -> {
                val saved = cards.save(command.card).getOrThrow()
                ExerciseDetailEvent.Internal.CardChanged(
                    saved,
                    if (saved.isPendingSync) "Сохранено на телефоне, отправится при связи" else "Сохранено",
                )
            }
            is ExerciseDetailCommand.Delete -> {
                cards.delete(command.id).getOrThrow()
                ExerciseDetailEvent.Internal.Deleted
            }
            is ExerciseDetailCommand.Publish -> {
                val card = cards.publish(command.id, command.visibility).getOrThrow()
                ExerciseDetailEvent.Internal.CardChanged(
                    card,
                    if (card.visibility == ContentVisibility.PUBLIC) "Опубликовано в каталоге" else "Снято с публикации",
                )
            }
            is ExerciseDetailCommand.SetFavorite ->
                ExerciseDetailEvent.Internal.CardChanged(cards.setFavorite(command.card, command.favorite).getOrThrow(), null)
            is ExerciseDetailCommand.AddToMine -> ExerciseDetailEvent.Internal.AddedToMine(cards.copyToMine(command.card).getOrThrow())
            is ExerciseDetailCommand.SaveRest -> {
                settings?.update { it.copy(exerciseRestSeconds = it.exerciseRestSeconds + (command.id.raw to command.seconds)) }
                null
            }
            // Таймер отдыха ведёт handle.
            is ExerciseDetailCommand.StartRest, ExerciseDetailCommand.CancelRest -> null
            is ExerciseDetailCommand.Log -> {
                // Рекорд сравнивается с тренировками до этой записи.
                val before = command.record.cardId?.let { dev.andre.nutritionist.domain.usecase.WorkoutStats.records(exercises.history(it)) }
                exercises.save(command.record).getOrThrow()
                ExerciseDetailEvent.Internal.Logged(dev.andre.nutritionist.domain.usecase.WorkoutStats.isNewRecord(command.record.sets, before))
            }
            is ExerciseDetailCommand.DeleteRecord -> {
                exercises.delete(command.id).getOrThrow()
                ExerciseDetailEvent.Internal.RecordDeleted
            }
            ExerciseDetailCommand.LoadPlans -> {
                val me = requireNotNull(userIdProvider.getUserId())
                val place = requireNotNull(placeInPlans)
                // Свои планы с телефона сразу; без связи их и предлагаем.
                val plans = place.ownedPlans(me).getOrNull() ?: place.savedOwnPlans(me)
                ExerciseDetailEvent.Internal.PlansLoaded(
                    // План клиента тренер видит с пометкой: так упражнение назначают клиенту.
                    plans.map { ExerciseDetailState.PlanOption(it.id, it.title + if (it.clientId != null) " · клиента" else "", it.durationDays) },
                )
            }
            is ExerciseDetailCommand.Place -> {
                val me = requireNotNull(userIdProvider.getUserId())
                requireNotNull(placeInPlans).invoke(me, command.food, command.placement).getOrThrow()
                ExerciseDetailEvent.Internal.PlacedInPlan
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        when (command) {
            is ExerciseDetailCommand.Load -> ExerciseDetailEvent.Internal.LoadFailed
            is ExerciseDetailCommand.Publish -> ExerciseDetailEvent.Internal.ActionFailed("Опубликовать не удалось. Нужна связь")
            is ExerciseDetailCommand.Delete -> ExerciseDetailEvent.Internal.ActionFailed("Не удалось удалить")
            is ExerciseDetailCommand.Save -> ExerciseDetailEvent.Internal.ActionFailed("Не удалось сохранить")
            is ExerciseDetailCommand.SetFavorite -> ExerciseDetailEvent.Internal.ActionFailed("Не удалось сохранить отметку")
            is ExerciseDetailCommand.AddToMine -> ExerciseDetailEvent.Internal.ActionFailed("Не удалось добавить в «Мои»")
            is ExerciseDetailCommand.SaveRest, is ExerciseDetailCommand.StartRest, ExerciseDetailCommand.CancelRest -> null
            is ExerciseDetailCommand.Log -> ExerciseDetailEvent.Internal.ActionFailed("Не удалось записать тренировку")
            ExerciseDetailCommand.LoadPlans -> ExerciseDetailEvent.Internal.ActionFailed("Не удалось загрузить планы")
            is ExerciseDetailCommand.DeleteRecord -> ExerciseDetailEvent.Internal.ActionFailed("Не удалось удалить из тренировки")
            is ExerciseDetailCommand.Place -> ExerciseDetailEvent.Internal.ActionFailed("Не удалось добавить в план")
        }
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}

data class ExerciseSetUi(val number: String, val reps: String, val weight: String)

/** Подход в режиме тренировки: [label] «8 × 60 кг». */
data class SessionSetUi(val number: String, val label: String, val isDone: Boolean, val isCurrent: Boolean)

data class WorkoutSessionUi(
    /** «Подход 2 из 4» или «Тренировка закончена». */
    val title: String,
    val sets: List<SessionSetUi>,
    /** Итог: «Сделано 4 из 4 подходов · 32 повтора · объём 1 920 кг». */
    val summary: String?,
    val isFinished: Boolean,
)

data class ExerciseFormUi(
    val title: String,
    val muscleGroup: String,
    val kinds: List<Pair<ExerciseKind, String>>,
    val kind: ExerciseKind,
    val description: String,
    val instructions: String,
    val sets: String,
    val reps: String,
    val minutes: String,
    val met: String,
    val error: String?,
    val isNew: Boolean,
    /** Готовые группы мышц: подпись и отмечена ли. */
    val muscleOptions: List<Pair<String, Boolean>> = emptyList(),
    /** «5,0 · средняя». */
    val metLabel: String = "",
    val photo: dev.andre.nutritionist.domain.model.PhotoRef? = null,
    /** Куда пишется фото: новая карточка — черновик, своя — сама карточка. */
    val photoTarget: dev.andre.nutritionist.domain.model.PhotoTarget? = null,
)

data class PlanPickerUi(
    val plans: List<Triple<dev.andre.nutritionist.domain.model.MealPlanTemplateId, String, Boolean>>,
    val dayLabel: String,
    val isLoading: Boolean,
    val emptyMessage: String?,
)

data class ExerciseDetailUiState(
    val content: Content = Content.Loading,
    val planPicker: PlanPickerUi? = null,
) {
    sealed interface Content {
        data object Loading : Content
        data class Error(val message: String) : Content
        data class Editing(val form: ExerciseFormUi, val isBusy: Boolean) : Content
        data class Card(
            val title: String,
            val kindLabel: String,
            val meta: String,
            val badge: String?,
            val description: String,
            val instructions: String,
            val likesLabel: String,
            val copiesLabel: String?,
            val isFavorite: Boolean,
            val isOwn: Boolean,
            val canCopy: Boolean,
            val publishLabel: String?,
            val statusLabel: String?,
            val hasPhoto: Boolean,
            val photo: dev.andre.nutritionist.domain.model.PhotoRef? = null,
            /** Своя карточка на сервере: фото можно поставить или сменить. */
            val photoTarget: dev.andre.nutritionist.domain.model.PhotoTarget? = null,
            /** «Прошлый раз: 4 × 8 · 60 кг» — память весов. */
            val lastTimeLabel: String?,
            /** «Сегодня предлагаем 62,5 кг» или null. */
            val suggestionLabel: String?,
            /** Личные рекорды: «Лучший вес» → «62,5 кг» и т. п.; пусто, пока подходов не было. */
            val records: List<Pair<String, String>> = emptyList(),
            /** Прошлые тренировки: «08.12» → «4 × 8 · 60 кг». */
            val history: List<Pair<String, String>> = emptyList(),
            val isStrength: Boolean,
            val sets: List<ExerciseSetUi>,
            val minutes: String,
            val caloriesLabel: String,
            val isBusy: Boolean,
            /** Открыта записанная тренировка: кнопка сохраняет изменения, есть «Удалить из тренировки». */
            val isEditingRecord: Boolean = false,
            /** Запись без карточки: действия карточки скрыты. */
            val isRecordOnly: Boolean = false,
            /** Автор чужой карточки: значок сверху открывает его профиль; null у своих и системных. */
            val foreignAuthorId: UserId? = null,
            /** Открыта из каталога дня: галочка «Добавить в этот день» вместо «Поделиться». */
            val quickAdd: Boolean = false,
            /** Чужую карточку можно добавить в «Мои»; [addToMineLabel] — «Добавить в мои» или «В моих». */
            val canAddToMine: Boolean = false,
            val addToMineLabel: String = "",
            val canAddToDay: Boolean = false,
            /** Отдых между подходами: «1:30»; варианты — секунды и подпись, отмечен выбранный. */
            val restLabel: String = "",
            val restOptions: List<Triple<Int, String, Boolean>> = emptyList(),
            val restEndsAtMs: Long? = null,
            val canStartWorkout: Boolean = false,
            val session: WorkoutSessionUi? = null,
        ) : Content
    }
}

class ExerciseDetailUiStateMapper : UiStateMapper<ExerciseDetailState, ExerciseDetailUiState> {
    override fun map(state: ExerciseDetailState): ExerciseDetailUiState {
        val form = state.form
        val card = state.card
        val content = when {
            state.content is ExerciseDetailState.Content.Error -> ExerciseDetailUiState.Content.Error(state.content.message)
            state.content == ExerciseDetailState.Content.Loading -> ExerciseDetailUiState.Content.Loading
            form != null -> ExerciseDetailUiState.Content.Editing(form.toUi(card, own = card == null || card.isOwnBy(state.me)), state.isBusy)
            card == null -> ExerciseDetailUiState.Content.Error("Упражнение не найдено")
            else -> card.toUi(state)
        }
        return ExerciseDetailUiState(
            content = content,
            planPicker = state.planPicker?.let { picker ->
                PlanPickerUi(
                    plans = picker.plans.map { Triple(it.id, it.title, it.id in picker.selected) },
                    dayLabel = "День ${picker.day}",
                    isLoading = picker.isLoading,
                    emptyMessage = "Своих планов пока нет: создайте план в «Моих планах»"
                        .takeIf { !picker.isLoading && picker.plans.isEmpty() },
                )
            },
        )
    }

    private fun ExerciseCard.isOwnBy(me: UserId?) = authorType != RecipeAuthorType.SYSTEM && me != null && authorId == me

    private fun ExerciseDetailState.Form.toUi(card: ExerciseCard?, own: Boolean) = ExerciseFormUi(
        title = title,
        muscleGroup = muscleGroup,
        kinds = ExerciseKind.entries.map { it to kindLabel(it) },
        kind = kind,
        description = description,
        instructions = instructions,
        sets = sets,
        reps = reps,
        minutes = minutes,
        met = met,
        error = error,
        isNew = card == null,
        muscleOptions = ExerciseLabels.muscles.map { muscle ->
            muscle to ExerciseLabels.muscleList(muscleGroup).any { it.equals(muscle, ignoreCase = true) }
        },
        metLabel = (met.replace(',', '.').toDoubleOrNull() ?: 0.0).takeIf { it > 0.0 }
            ?.let { "${ExerciseLabels.met(it)} · ${ExerciseLabels.intensity(it)}" } ?: "по виду упражнения",
        photo = (card?.imageId ?: imageId)?.let { dev.andre.nutritionist.domain.model.PhotoRef(dev.andre.nutritionist.domain.model.PhotoKind.EXERCISE, it) },
        photoTarget = when {
            card == null -> dev.andre.nutritionist.domain.model.PhotoTarget.OfExercise(ExerciseCardId(dev.andre.nutritionist.domain.model.DRAFT_CARD_ID))
            own -> dev.andre.nutritionist.domain.model.PhotoTarget.OfExercise(card.id)
            else -> null
        },
    )

    private fun ExerciseCard.toUi(state: ExerciseDetailState): ExerciseDetailUiState.Content.Card {
        val own = authorType != RecipeAuthorType.SYSTEM && state.me != null && authorId == state.me
        val minutes = state.workout.minutes.toIntOrNull()?.takeIf { it > 0 }
            ?: WorkoutCalculator.minutesFor(state.workout.sets.filter { (it.reps.toIntOrNull() ?: 0) > 0 }.map { ExerciseSet(1, 0.0) })
        val last = state.lastSets
        val suggested = WorkoutCalculator.nextSets(last, defaultReps)
        return ExerciseDetailUiState.Content.Card(
            title = title,
            kindLabel = kindLabel(kind),
            meta = ExerciseLabels.plan(this),
            badge = when {
                authorType == RecipeAuthorType.SYSTEM -> "Системное"
                own -> "Моё"
                authorType == RecipeAuthorType.COACH -> "От тренера"
                else -> "Сообщество"
            },
            description = description,
            instructions = instructions,
            likesLabel = likesCount.toString(),
            copiesLabel = copiesCount.takeIf { it > 0 }?.let { "Копий: $it" },
            isFavorite = isFavorite,
            isOwn = own,
            canCopy = !own,
            foreignAuthorId = authorId.takeIf { !own && authorType != RecipeAuthorType.SYSTEM },
            quickAdd = state.quickAdd && state.record == null,
            canAddToMine = !own && !state.isRecordOnly && state.ownCopyId == null,
            addToMineLabel = if (state.ownCopyId != null) "В моих" else "Добавить в мои",
            canAddToDay = state.record == null && !state.isRecordOnly,
            restLabel = ExerciseLabels.timer(state.restSeconds),
            restOptions = (ExerciseLabels.restOptions + state.restSeconds).distinct().sorted()
                .map { Triple(it, ExerciseLabels.timer(it), it == state.restSeconds) },
            restEndsAtMs = state.restEndsAtMs,
            canStartWorkout = state.session == null && state.workout.sets.any { (it.reps.toIntOrNull() ?: 0) > 0 },
            session = state.session?.let { session -> sessionUi(session, state.workout.sets) },
            publishLabel = if (own) {
                if (visibility == ContentVisibility.PUBLIC) "Снять с публикации" else "Опубликовать"
            } else {
                null
            },
            statusLabel = when {
                isPendingSync -> "Сохранено на телефоне, ждёт связи"
                own && visibility == ContentVisibility.PUBLIC -> "Опубликовано в каталоге"
                own -> "Видно только вам"
                else -> null
            },
            hasPhoto = imageId != null,
            photo = imageId?.let { dev.andre.nutritionist.domain.model.PhotoRef(dev.andre.nutritionist.domain.model.PhotoKind.EXERCISE, it) },
            photoTarget = dev.andre.nutritionist.domain.model.PhotoTarget.OfExercise(id).takeIf { own },
            lastTimeLabel = last.takeIf { it.isNotEmpty() }?.let { "Прошлый раз: ${setsSummary(it)}" },
            suggestionLabel = suggested.zip(last).firstOrNull { (next, before) -> next.weightKg > before.weightKg }
                ?.let { (next, _) -> "Сегодня можно ${ExerciseLabels.weight(next.weightKg)}: в прошлый раз все повторы сделаны" },
            records = dev.andre.nutritionist.domain.usecase.WorkoutStats.records(state.history)?.let { r ->
                listOfNotNull(
                    ("Лучший вес" to ExerciseLabels.weight(r.bestWeightKg)).takeIf { r.bestWeightKg > 0.0 },
                    ("1 повтор ≈" to ExerciseLabels.weight(r.estimatedOneRepMaxKg)).takeIf { r.estimatedOneRepMaxKg > 0.0 },
                    ("Объём" to ExerciseLabels.weight(r.bestVolumeKg)).takeIf { r.bestVolumeKg > 0.0 },
                    "Тренировок" to r.sessions.toString(),
                )
            }.orEmpty(),
            history = state.history.take(HISTORY_SHOWN).map { record ->
                val day = record.day
                val date = "${day.day.toString().padStart(2, '0')}.${day.month.number.toString().padStart(2, '0')}"
                date to (if (record.sets.isNotEmpty()) setsSummary(record.sets) else "${record.minutes} мин")
            },
            isStrength = kind == ExerciseKind.STRENGTH || state.workout.sets.isNotEmpty(),
            sets = state.workout.sets.mapIndexed { index, set -> ExerciseSetUi("${index + 1}", set.reps, set.weight) },
            minutes = state.workout.minutes,
            caloriesLabel = WorkoutCalculator.calories(met, state.bodyWeightKg, minutes).takeIf { it > 0 }?.let { "≈ $it ккал" }.orEmpty(),
            isBusy = state.isBusy,
            isEditingRecord = state.record != null,
            isRecordOnly = state.isRecordOnly,
        )
    }

    private companion object {
        const val HISTORY_SHOWN = 5
    }

    private fun sessionUi(session: ExerciseDetailState.Session, drafts: List<ExerciseDetailState.SetDraft>): WorkoutSessionUi {
        val done = drafts.filterIndexed { index, _ -> index in session.done }
        val reps = done.sumOf { it.reps.toIntOrNull() ?: 0 }
        val volume = done.sumOf { (it.reps.toIntOrNull() ?: 0) * (it.weight.replace(',', '.').toDoubleOrNull() ?: 0.0) }
        return WorkoutSessionUi(
            title = if (session.isFinished) "Тренировка закончена" else "Подход ${session.current + 1} из ${drafts.size}",
            sets = drafts.mapIndexed { index, draft ->
                val weight = draft.weight.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                SessionSetUi(
                    number = "${index + 1}",
                    label = "${draft.reps.ifBlank { "0" }} повт." + (weight?.let { " × ${ExerciseLabels.weight(it)}" } ?: ""),
                    isDone = index in session.done,
                    isCurrent = !session.isFinished && index == session.current,
                )
            },
            summary = done.takeIf { it.isNotEmpty() }?.let {
                listOfNotNull(
                    "Сделано ${done.size} из ${drafts.size}",
                    "$reps повт.",
                    volume.takeIf { v -> v > 0.0 }?.let { v -> "объём ${ExerciseLabels.weight(v)}" },
                ).joinToString(" · ")
            },
            isFinished = session.isFinished,
        )
    }

    private fun setsSummary(sets: List<ExerciseSet>): String {
        val reps = sets.map { it.reps }.distinct().singleOrNull()
        val weight = sets.maxOf { it.weightKg }
        val load = if (reps != null) "${sets.size} × $reps" else sets.joinToString(", ") { "${it.reps}" }
        return if (weight > 0.0) "$load · ${ExerciseLabels.weight(weight)}" else load
    }
}
