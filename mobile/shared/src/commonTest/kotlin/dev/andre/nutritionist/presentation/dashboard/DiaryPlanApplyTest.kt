package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.scheduleOn
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class DiaryPlanApplyTest {

    private val update = DiaryUpdate(TimeZone.UTC)
    private val mapper = DiaryUiStateMapper(timeZone = TimeZone.UTC)
    private val monday = LocalDate(2026, 11, 30)
    private val wednesday = LocalDate(2026, 12, 2)
    private val friday = LocalDate(2026, 12, 4)

    private fun plan(days: Int) = MealPlanTemplate(
        id = MealPlanTemplateId("plan-$days"),
        authorId = UserId("me"),
        title = "Неделя",
        durationDays = days,
        days = (1..days).map { number ->
            MealPlanDay(
                number,
                listOf(
                    MealPlanItem(
                        id = MealPlanItemId("item-$number"),
                        planId = MealPlanTemplateId("plan-$days"),
                        dayNumber = number,
                        mealSlot = MealType.LUNCH,
                        itemType = PlanItemType.RECIPE,
                        itemId = "recipe-$number",
                        nameSnapshot = "Суп $number",
                        weightGrams = 200.0,
                        nutrition = NutritionFacts(200.0, 10.0, 5.0, 20.0),
                    ),
                ),
            )
        },
    )

    private fun state(days: Int) = DiaryState(
        selectedDateEpochMs = Instant.parse("2026-11-30T12:00:00Z").toEpochMilliseconds(),
        shownPlans = listOf(plan(days)),
    )

    private fun DiaryState.on(event: DiaryEvent) = update.update(this, event).state ?: this

    @Test
    fun `one day plan goes straight to the selected day once`() {
        val clicked = update.update(state(1), DiaryEvent.Ui.PlanChipClicked(MealPlanTemplateId("plan-1")))

        assertEquals(
            listOf<DiaryCommand>(DiaryCommand.ApplyPlan(plan(1), listOf(monday))),
            clicked.commands,
        )
        val applying = requireNotNull(clicked.state)
        assertNull(applying.planCalendar)
        val again = update.update(applying, DiaryEvent.Ui.PlanChipClicked(MealPlanTemplateId("plan-1")))
        assertTrue(again.commands.isEmpty())
    }

    @Test
    fun `two day plan asks for exactly two dates`() {
        val open = state(2).on(DiaryEvent.Ui.PlanChipClicked(MealPlanTemplateId("plan-2")))
        assertFalse(requireNotNull(mapper.map(open).planCalendar).canConfirm)
        assertTrue(update.update(open, DiaryEvent.Ui.PlanDatesConfirmed).commands.isEmpty())

        val full = open.on(DiaryEvent.Ui.PlanDateToggled(friday))
        val third = full.on(DiaryEvent.Ui.PlanDateToggled(wednesday))
        assertEquals(setOf(monday, friday), third.planCalendar?.selected)
        val cells = requireNotNull(mapper.map(third).planCalendar).weeks.flatten()
        assertFalse(cells.first { it.date == wednesday }.isEnabled)
        assertTrue(cells.first { it.date == friday }.isEnabled)

        val confirmed = update.update(third, DiaryEvent.Ui.PlanDatesConfirmed)
        assertEquals(
            listOf<DiaryCommand>(DiaryCommand.ApplyPlan(plan(2), listOf(monday, friday))),
            confirmed.commands,
        )
        assertNull(confirmed.state?.planCalendar)
    }

    @Test
    fun `long plan with a single filled day asks for dates and repeats the day`() {
        val sparse = plan(1).copy(durationDays = 7)
        val clicked = update.update(
            state(1).copy(shownPlans = listOf(sparse)),
            DiaryEvent.Ui.PlanChipClicked(sparse.id),
        )

        val opened = requireNotNull(clicked.state)
        assertEquals(setOf(monday), opened.planCalendar?.selected)
        val two = requireNotNull(update.update(opened, DiaryEvent.Ui.PlanDateToggled(friday)).state)
        val confirmed = update.update(two, DiaryEvent.Ui.PlanDatesConfirmed)
        assertEquals(
            listOf<DiaryCommand>(DiaryCommand.ApplyPlan(sparse, listOf(monday, friday))),
            confirmed.commands,
        )
        assertEquals(listOf(monday, friday), sparse.scheduleOn(listOf(monday, friday)).map { it.first })
    }

    @Test
    fun `plan days follow the order of the chosen dates`() {
        val schedule = plan(2).scheduleOn(listOf(friday, monday))

        assertEquals(listOf(monday to 1, friday to 2), schedule.map { it.first to it.second.dayNumber })
    }
}
