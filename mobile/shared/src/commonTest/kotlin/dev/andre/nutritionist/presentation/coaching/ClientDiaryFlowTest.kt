package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.planAssignment
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class ClientDiaryFlowTest {

    private val today = LocalDate(2026, 12, 2)
    private val update = ClientDiaryUpdate(
        now = { Instant.parse("2026-12-02T10:00:00Z") },
        timeZone = { TimeZone.UTC },
    )
    private val mapper = ClientDiaryUiStateMapper(timeZone = { TimeZone.UTC })
    private val link = CoachStudentLink(
        id = CoachLinkId("link"),
        coachId = UserId("coach"),
        studentId = UserId("student"),
        status = CoachLinkStatus.ACTIVE,
        canViewDiary = true,
    )

    private fun loaded(vararg meals: DatedMeal) = ClientDiaryState(
        coachId = link.coachId,
        studentId = link.studentId,
        today = today,
        selectedDate = today,
        week = ClientDiaryState.WeekDiary.Loaded(meals.toList()),
        client = ClientSummary(
            link = link,
            overview = CoachClientOverview(
                targets = ClientTargets(link.studentId, GoalType.LOSE_WEIGHT, 2000, 150.0, 60.0, 200.0, Money.fromRubles(4900.0)),
                assignments = listOf(planAssignment(startDate = LocalDate(2026, 12, 1))),
            ),
        ),
        content = ClientDiaryState.Content.Loaded,
    )

    private fun meal(date: LocalDate, calories: Double, type: MealType = MealType.LUNCH) = DatedMeal(
        date,
        MealRecord(
            id = MealRecordId("meal-$date-$calories"),
            mealType = type,
            recordedAt = Instant.parse("${date}T12:30:00Z"),
            sourceType = EntrySourceType.PRODUCT,
            sourceId = "product-1",
            nameSnapshot = "Творог",
            weightGrams = 150.0,
            nutrition = NutritionFacts(calories = calories, proteins = 40.0),
            cost = Money.fromRubles(120.0),
            idempotencyKey = IdempotencyKey("key-$date-$calories"),
            syncStatus = SyncStatus.SYNCED,
        ),
    )

    @Test
    fun `compares the day with the client's targets and shows the running plan`() {
        val ui = mapper.map(loaded(meal(today, 1000.0), meal(LocalDate(2026, 12, 1), 700.0)))

        val content = assertIs<ClientDiaryUiState.Content.Success>(ui.content)
        assertEquals("Сушка · день 2 из 2", content.planLabel)
        val day = requireNotNull(content.day)
        assertEquals("Дефицит −50%", day.headline)
        assertEquals("Расход: 120 ₽ из 700 ₽", day.spendLabel)
        assertEquals("Осталось: 1 000 ккал", content.remainingLabel)
        assertEquals(1, content.slots.single { it.type == MealType.LUNCH }.entries.size)
        assertTrue(content.slots.single { it.type == MealType.DINNER }.entries.isEmpty())
        assertTrue(content.canApprove)
    }

    @Test
    fun `approving the same day twice keeps one request key`() {
        val state = loaded(meal(today, 900.0))

        val first = update.update(state, ClientDiaryEvent.Ui.ApproveDay)
        val sending = requireNotNull(first.state)
        assertTrue(update.update(sending, ClientDiaryEvent.Ui.ApproveDay).commands.isEmpty())
        val retried = update.update(
            requireNotNull(update.update(sending, ClientDiaryEvent.Internal.FeedbackFailed(true)).state),
            ClientDiaryEvent.Ui.ApproveDay,
        )

        val command = assertIs<ClientDiaryCommand.SendFeedback>(first.commands.single())
        assertEquals("План за 2 декабря одобрен", command.text)
        assertEquals(first.commands, retried.commands)
    }

    @Test
    fun `assigning needs a chosen plan and a start that has not passed`() {
        val opened = requireNotNull(update.update(loaded(), ClientDiaryEvent.Ui.OpenAssign).state)
        assertTrue(update.update(opened, ClientDiaryEvent.Ui.SendAssignment).commands.isEmpty())
        val past = Instant.parse("2026-12-01T00:00:00Z").toEpochMilliseconds()
        assertEquals(null, update.update(opened, ClientDiaryEvent.Ui.AssignStartPicked(past)).state)

        val chosen = requireNotNull(
            update.update(opened, ClientDiaryEvent.Ui.AssignPlanSelected(MealPlanTemplateId("plan-1"))).state,
        )
        val termed = requireNotNull(update.update(chosen, ClientDiaryEvent.Ui.AssignAccessSelected(30)).state)

        assertEquals(
            listOf(ClientDiaryCommand.Assign(link, MealPlanTemplateId("plan-1"), "", today, 30)),
            update.update(termed, ClientDiaryEvent.Ui.SendAssignment).commands,
        )
    }

    @Test
    fun `changing the week reloads it and a late answer for another week is ignored`() {
        val state = loaded()

        val moved = update.update(state, ClientDiaryEvent.Ui.PreviousWeek)
        assertEquals(
            listOf(ClientDiaryCommand.LoadWeek(link.studentId, LocalDate(2026, 11, 25), link.id)),
            moved.commands,
        )
        val late = ClientDiaryEvent.Internal.WeekLoaded(LocalDate(2026, 11, 30), ClientDiaryState.WeekDiary.Loaded(emptyList()))
        assertEquals(null, update.update(requireNotNull(moved.state), late).state)
    }

    @Test
    fun `the coach edits the client targets, saves them and can return the calculation`() {
        val opened = requireNotNull(update.update(loaded(), ClientDiaryEvent.Ui.OpenTargets).state)
        val editor = requireNotNull(opened.targetsEditor)
        assertEquals("2000", editor.calories)
        assertEquals("150", editor.proteins)
        assertTrue(mapper.map(opened).canEditTargets)

        val edited = requireNotNull(
            update.update(opened, ClientDiaryEvent.Ui.TargetChanged(TargetField.CALORIES, "1800")).state,
        )
        val saving = update.update(edited, ClientDiaryEvent.Ui.SaveTargets)
        assertEquals(
            listOf<ClientDiaryCommand>(ClientDiaryCommand.SetTargets(link.studentId, 1800, 150.0, 60.0, 200.0)),
            saving.commands,
        )
        assertTrue(requireNotNull(requireNotNull(saving.state).targetsEditor).isSaving)

        val assigned = ClientTargets(link.studentId, GoalType.LOSE_WEIGHT, 1800, 150.0, 60.0, 200.0, Money.fromRubles(4900.0))
        val saved = requireNotNull(
            update.update(requireNotNull(saving.state), ClientDiaryEvent.Internal.TargetsSaved(assigned, false)).state,
        )
        assertEquals(null, saved.targetsEditor)
        assertEquals(1800, saved.client.overview.targets?.calories)
    }

    @Test
    fun `targets outside sensible limits are not sent`() {
        val opened = requireNotNull(update.update(loaded(), ClientDiaryEvent.Ui.OpenTargets).state)
        val tooLow = requireNotNull(
            update.update(opened, ClientDiaryEvent.Ui.TargetChanged(TargetField.CALORIES, "300")).state,
        )

        val rejected = update.update(tooLow, ClientDiaryEvent.Ui.SaveTargets)

        assertTrue(rejected.commands.isEmpty())
        assertTrue("800" in requireNotNull(requireNotNull(rejected.state).targetsEditor?.error))
    }
}
