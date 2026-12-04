package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PlanAssignmentStatus
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

class ClientDiaryUpdate(
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : DslUpdate<ClientDiaryState, ClientDiaryEvent, ClientDiaryCommand, ClientDiaryNews>() {

    override fun NextBuilder<ClientDiaryState, ClientDiaryCommand, ClientDiaryNews>.update(
        event: ClientDiaryEvent,
    ) {
        when (event) {
            is ClientDiaryEvent.Ui.Load -> {
                val today = now().toLocalDateTime(timeZone()).date
                val sameClient = state.studentId == event.studentId && state.coachId == event.coachId
                val selected = if (sameClient) state.selectedDate else today
                state {
                    ClientDiaryState(
                        coachId = event.coachId,
                        studentId = event.studentId,
                        today = today,
                        selectedDate = selected,
                        assignSheet = if (event.openAssign) ClientDiaryState.AssignSheet(startDate = today) else null,
                    )
                }
                commands(ClientDiaryCommand.Load(event.coachId, event.studentId, selected))
            }

            ClientDiaryEvent.Ui.Retry -> {
                state { copy(content = ClientDiaryState.Content.Loading, week = ClientDiaryState.WeekDiary.Loading) }
                commands(ClientDiaryCommand.Load(state.coachId, state.studentId, state.selectedDate))
            }

            is ClientDiaryEvent.Ui.DateSelected ->
                select(Instant.fromEpochMilliseconds(event.dateEpochMs).toLocalDateTime(timeZone()).date)

            ClientDiaryEvent.Ui.PreviousWeek -> select(DateFormatter.addDays(state.selectedDate, -DAYS_IN_WEEK))

            ClientDiaryEvent.Ui.NextWeek -> select(DateFormatter.addDays(state.selectedDate, DAYS_IN_WEEK))

            ClientDiaryEvent.Ui.OpenAssign -> {
                if (state.client.link?.status != CoachLinkStatus.ACTIVE) return
                val start = maxOf(state.selectedDate, state.today)
                state { copy(assignSheet = ClientDiaryState.AssignSheet(startDate = start)) }
            }

            ClientDiaryEvent.Ui.CloseAssign -> {
                if (state.assignSheet?.isSending != true) state { copy(assignSheet = null) }
            }

            is ClientDiaryEvent.Ui.AssignPlanSelected -> {
                val days = state.planDays(event.planId)
                // Даты, выбранные под план другой длины, к новому не подходят.
                editSheet { sheet ->
                    sheet.copy(selectedPlanId = event.planId, dates = sheet.dates.takeIf { it.size == days }.orEmpty())
                }
            }

            is ClientDiaryEvent.Ui.AssignStartPicked -> {
                val date = Instant.fromEpochMilliseconds(event.utcDateMillis).toLocalDateTime(TimeZone.UTC).date
                if (date < state.today) {
                    news(ClientDiaryNews.ShowSnackbar("Дата старта не может быть в прошлом"))
                    return
                }
                editSheet { it.copy(startDate = date, dates = emptyList()) }
            }

            ClientDiaryEvent.Ui.OpenAssignCalendar -> {
                val sheet = state.assignSheet ?: return
                if (state.planDays(sheet.selectedPlanId) == 0) {
                    news(ClientDiaryNews.ShowSnackbar("Сначала выберите план"))
                    return
                }
                val month = sheet.dates.firstOrNull() ?: sheet.startDate
                editSheet { it.copy(calendar = ClientDiaryState.DateChoice(it.dates.toSet(), month)) }
            }

            is ClientDiaryEvent.Ui.AssignDateToggled -> {
                val sheet = state.assignSheet ?: return
                val calendar = sheet.calendar ?: return
                val selected = when {
                    event.date in calendar.selected -> calendar.selected - event.date
                    // Дат ровно столько, сколько дней в плане, и не в прошлом.
                    event.date >= state.today && calendar.selected.size < state.planDays(sheet.selectedPlanId) ->
                        calendar.selected + event.date
                    else -> return
                }
                editSheet { it.copy(calendar = calendar.copy(selected = selected)) }
            }

            is ClientDiaryEvent.Ui.AssignMonthShifted -> editSheet {
                val calendar = it.calendar
                it.copy(calendar = calendar?.copy(month = calendar.month.plus(event.months, DateTimeUnit.MONTH)))
            }

            ClientDiaryEvent.Ui.AssignDatesConfirmed -> {
                val sheet = state.assignSheet ?: return
                val dates = sheet.calendar?.selected?.sorted() ?: return
                if (dates.isEmpty() || dates.size != state.planDays(sheet.selectedPlanId)) return
                editSheet { it.copy(dates = dates, startDate = dates.first(), calendar = null) }
            }

            ClientDiaryEvent.Ui.CloseAssignCalendar -> editSheet { it.copy(calendar = null) }

            is ClientDiaryEvent.Ui.AssignNoteChanged -> editSheet { it.copy(note = event.text.take(MAX_NOTE)) }

            is ClientDiaryEvent.Ui.AssignAccessSelected -> editSheet { it.copy(accessDays = event.days) }

            ClientDiaryEvent.Ui.SendAssignment -> {
                val sheet = state.assignSheet ?: return
                val link = state.client.link ?: return
                if (sheet.isSending) return
                val planId = sheet.selectedPlanId
                if (planId == null) {
                    news(ClientDiaryNews.ShowSnackbar("Выберите план"))
                    return
                }
                state { copy(assignSheet = sheet.copy(isSending = true)) }
                val isShared = state.client.plans.any { it.id == planId && it.clientId == null }
                commands(
                    ClientDiaryCommand.Assign(
                        link,
                        planId,
                        sheet.note.trim(),
                        sheet.startDate,
                        sheet.accessDays,
                        isShared,
                        sheet.dates.map { sheet.startDate.daysUntil(it) },
                    ),
                )
            }

            is ClientDiaryEvent.Ui.CancelAssignment -> {
                val proposed = state.client.overview.assignments.orEmpty()
                    .any { it.id == event.id && it.status == PlanAssignmentStatus.PROPOSED }
                if (proposed) commands(ClientDiaryCommand.Cancel(event.id))
            }

            ClientDiaryEvent.Ui.ApproveDay -> {
                val link = state.client.link ?: return
                if (state.isApproving || state.dayMeals().isEmpty()) return
                state { copy(isApproving = true) }
                val date = state.selectedDate
                commands(
                    ClientDiaryCommand.SendFeedback(
                        link = link,
                        text = "План за ${DateFormatter.formatDayMonth(date)} одобрен",
                        // Один ключ на день: повторное нажатие не создаёт второй отзыв.
                        key = IdempotencyKey("approve-${link.id.raw}-$date"),
                        isApproval = true,
                        day = date,
                    ),
                )
            }

            ClientDiaryEvent.Ui.OpenNote -> {
                if (state.client.link?.status == CoachLinkStatus.ACTIVE) {
                    state { copy(note = ClientDiaryState.NoteEditor()) }
                }
            }

            is ClientDiaryEvent.Ui.NoteChanged -> {
                val editor = state.note ?: return
                // Изменённый текст — это новое сообщение, прежний ключ повтора к нему не относится.
                if (!editor.isSending) state { copy(note = editor.copy(text = event.text.take(MAX_FEEDBACK), key = null)) }
            }

            ClientDiaryEvent.Ui.SendNote -> {
                val editor = state.note ?: return
                val link = state.client.link ?: return
                if (editor.isSending || editor.text.isBlank()) return
                val key = editor.key ?: IdempotencyKey.generate()
                state { copy(note = editor.copy(isSending = true, key = key)) }
                commands(
                    ClientDiaryCommand.SendFeedback(
                        link,
                        editor.text.trim(),
                        key,
                        isApproval = false,
                        day = state.selectedDate,
                    ),
                )
            }

            ClientDiaryEvent.Ui.CloseNote -> {
                if (state.note?.isSending != true) state { copy(note = null) }
            }

            is ClientDiaryEvent.Ui.EntryClicked -> {
                val record = state.dayMeals().firstOrNull { it.record.id == event.id }?.record ?: return
                val sourceId = record.sourceId?.takeIf { it.isNotBlank() } ?: return
                when (record.sourceType) {
                    EntrySourceType.RECIPE -> news(ClientDiaryNews.OpenRecipe(RecipeId(sourceId)))
                    EntrySourceType.PRODUCT -> news(ClientDiaryNews.OpenProduct(ProductId(sourceId)))
                    EntrySourceType.CUSTOM, EntrySourceType.UNSPECIFIED -> Unit
                }
            }

            ClientDiaryEvent.Ui.OpenPlans -> news(ClientDiaryNews.OpenPlans)

            is ClientDiaryEvent.Ui.AddEntryClicked -> {
                if (state.week !is ClientDiaryState.WeekDiary.Loaded) return
                news(
                    ClientDiaryNews.EditEntry(
                        ClientEntryTarget(state.studentId, state.selectedDate, event.type, record = null),
                    ),
                )
            }

            is ClientDiaryEvent.Ui.EditEntryClicked -> {
                val record = state.dayMeals().firstOrNull { it.record.id == event.id }?.record ?: return
                news(
                    ClientDiaryNews.EditEntry(
                        ClientEntryTarget(state.studentId, state.selectedDate, record.mealType, record),
                    ),
                )
            }

            is ClientDiaryEvent.Ui.EntriesChanged -> {
                commands(ClientDiaryCommand.LoadWeek(state.studentId, state.selectedDate, state.client.link?.id))
                news(ClientDiaryNews.ShowSnackbar(event.message))
            }

            is ClientDiaryEvent.Internal.Loaded -> state {
                copy(
                    client = event.client,
                    week = event.week,
                    dayNotes = event.dayNotes.associateBy { it.date },
                    content = ClientDiaryState.Content.Loaded,
                )
            }

            is ClientDiaryEvent.Internal.LoadFailed -> state {
                copy(content = ClientDiaryState.Content.Error(event.message))
            }

            is ClientDiaryEvent.Internal.WeekLoaded -> {
                // Ответ по уже покинутой неделе не должен подменять выбранную.
                if (DateFormatter.mondayOf(state.selectedDate) == event.monday) {
                    state { copy(week = event.week, dayNotes = event.dayNotes.associateBy { it.date }) }
                }
            }

            is ClientDiaryEvent.Internal.Assigned -> {
                state { copy(assignSheet = null, client = client.with(event.assignment)) }
                news(
                    ClientDiaryNews.ShowSnackbar(
                        if (event.accessTermFailed) {
                            "План отправлен, но срок доступа задать не удалось"
                        } else {
                            "План отправлен клиенту"
                        },
                    ),
                )
            }

            is ClientDiaryEvent.Internal.AssignFailed -> {
                val copy = event.copy
                if (copy != null) state { copy(client = client.copy(plans = listOf(copy) + client.plans)) }
                editSheet { it.copy(isSending = false, selectedPlanId = copy?.id ?: it.selectedPlanId) }
                news(ClientDiaryNews.ShowSnackbar(event.message))
            }

            is ClientDiaryEvent.Internal.Cancelled -> {
                state { copy(client = client.with(event.assignment)) }
                news(ClientDiaryNews.ShowSnackbar("Предложение отозвано"))
            }

            is ClientDiaryEvent.Internal.FeedbackSent -> {
                state {
                    copy(
                        isApproving = false,
                        note = if (event.isApproval) note else null,
                        client = client.copy(link = client.link?.copy(feedback = event.text)),
                        dayNotes = event.day?.let { day ->
                            val before = dayNotes[day] ?: CoachDayNote(day)
                            val after = if (event.isApproval) {
                                before.copy(approved = true)
                            } else {
                                before.copy(comment = event.text)
                            }
                            dayNotes + (day to after)
                        } ?: dayNotes,
                    )
                }
                news(
                    ClientDiaryNews.ShowSnackbar(
                        if (event.isApproval) "План за день одобрен" else "Сообщение отправлено клиенту",
                    ),
                )
            }

            is ClientDiaryEvent.Internal.FeedbackFailed -> {
                state {
                    copy(isApproving = false, note = if (event.isApproval) note else note?.copy(isSending = false))
                }
                news(ClientDiaryNews.ShowSnackbar("Не удалось отправить, попробуйте ещё раз"))
            }

            is ClientDiaryEvent.Internal.ActionFailed -> news(ClientDiaryNews.ShowSnackbar(event.message))
        }
    }

    private fun NextBuilder<ClientDiaryState, ClientDiaryCommand, ClientDiaryNews>.select(date: LocalDate) {
        val sameWeek = DateFormatter.mondayOf(date) == DateFormatter.mondayOf(state.selectedDate)
        state { copy(selectedDate = date, week = if (sameWeek) week else ClientDiaryState.WeekDiary.Loading) }
        if (!sameWeek) commands(ClientDiaryCommand.LoadWeek(state.studentId, date, state.client.link?.id))
    }

    private fun NextBuilder<ClientDiaryState, ClientDiaryCommand, ClientDiaryNews>.editSheet(
        change: (ClientDiaryState.AssignSheet) -> ClientDiaryState.AssignSheet,
    ) {
        val sheet = state.assignSheet ?: return
        state { copy(assignSheet = change(sheet)) }
    }

    private fun ClientSummary.with(assignment: dev.andre.nutritionist.domain.model.PlanAssignment): ClientSummary =
        copy(
            overview = overview.copy(
                assignments = listOf(assignment) + overview.assignments.orEmpty().filterNot { it.id == assignment.id },
            ),
        )

    private companion object {
        const val DAYS_IN_WEEK = 7
        const val MAX_NOTE = 500
        const val MAX_FEEDBACK = 1000
    }
}

/** Сколько дней в плане, который можно назначить; 0 — план не выбран. */
internal fun ClientDiaryState.planDays(id: MealPlanTemplateId?): Int =
    client.plans.firstOrNull { it.id == id }?.durationDays ?: 0

/** Записи выбранного дня; пусто, пока неделя не загружена или недоступна. */
internal fun ClientDiaryState.dayMeals(): List<DatedMeal> =
    (week as? ClientDiaryState.WeekDiary.Loaded)?.meals.orEmpty().filter { it.date == selectedDate }
