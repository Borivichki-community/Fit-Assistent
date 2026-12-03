package dev.andre.nutritionist.presentation.dashboard

import app.cash.turbine.test
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.settings.AppSettings
import dev.andre.nutritionist.fake.FakeAppSettingsRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeMealPlanRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiaryActivePlanTest {

    private val me = UserId("me")
    private val plan = MealPlanTemplate(MealPlanTemplateId("plan"), me, title = "Сушка", durationDays = 1)

    @Test
    fun `diary shows marked plans and offers the others`() = runTest {
        val settings = FakeAppSettingsRepository(AppSettings(shownMealPlanIds = listOf(plan.id)))
        val commands = MutableSharedFlow<DiaryCommand>(replay = 1)
        commands.emit(DiaryCommand.ObservePlans(me))

        handler(settings, testScheduler).handle(commands).test {
            assertEquals(DiaryEvent.Internal.PlansLoaded(listOf(plan), emptyList()), awaitItem())
            commands.emit(DiaryCommand.SetPlanShown(plan.id, isShown = false))
            assertEquals(DiaryEvent.Internal.PlansLoaded(emptyList(), listOf(plan)), awaitItem())
            commands.emit(DiaryCommand.SetPlanShown(plan.id, isShown = true))
            assertEquals(DiaryEvent.Internal.PlansLoaded(listOf(plan), emptyList()), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(plan.id), settings.settings.value.shownMealPlanIds)
    }

    @Test
    fun `private plan of another account stays hidden`() = runTest {
        val settings = FakeAppSettingsRepository(AppSettings(shownMealPlanIds = listOf(plan.id)))
        val commands = MutableSharedFlow<DiaryCommand>(replay = 1)
        commands.emit(DiaryCommand.ObservePlans(UserId("other")))

        handler(settings, testScheduler).handle(commands).test {
            assertEquals(DiaryEvent.Internal.PlansLoaded(emptyList(), emptyList()), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `plus offers hidden plans and marks the chosen one`() {
        val update = DiaryUpdate()
        val loaded = requireNotNull(
            update.update(DiaryState(), DiaryEvent.Internal.PlansLoaded(emptyList(), listOf(plan))).state,
        )
        assertNull(DiaryUiStateMapper().map(loaded).planPicker)
        val opened = requireNotNull(update.update(loaded, DiaryEvent.Ui.PlanPickerOpened).state)
        assertEquals(listOf("Сушка"), DiaryUiStateMapper().map(opened).planPicker?.map { it.title })

        val picked = update.update(opened, DiaryEvent.Ui.PlanShown(plan.id))
        assertEquals(DiaryCommand.SetPlanShown(plan.id, isShown = true), picked.commands.single())
        assertEquals(false, picked.state?.isPlanPickerOpen)
    }

    @Test
    fun `marked plans become diary chips`() {
        val next = DiaryUpdate().update(DiaryState(), DiaryEvent.Internal.PlansLoaded(listOf(plan), emptyList()))
        val chips = DiaryUiStateMapper().map(requireNotNull(next.state)).activePlans

        assertEquals(listOf("СУШКА"), chips.map { it.title })
        assertEquals(emptyList(), DiaryUiStateMapper().map(DiaryState()).activePlans)
    }

    private fun handler(settings: FakeAppSettingsRepository, scheduler: TestCoroutineScheduler) = DiaryCommandsFlowHandler(
        diaryRepository = FakeDiaryRepository(),
        // Общий планировщик с runTest: иначе flowOn падает и поток отдаёт «плана нет».
        dispatchers = TestCoroutineDispatchers(UnconfinedTestDispatcher(scheduler)),
        mealPlanRepository = FakeMealPlanRepository().apply { cachedFlow.value = listOf(plan) },
        settingsRepository = settings,
    )
}
