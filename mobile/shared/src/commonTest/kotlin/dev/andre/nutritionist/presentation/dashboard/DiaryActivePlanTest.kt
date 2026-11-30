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
    fun `diary shows the active plan and removes it on dismiss`() = runTest {
        val settings = FakeAppSettingsRepository(AppSettings(activeMealPlanId = plan.id))
        val commands = MutableSharedFlow<DiaryCommand>(replay = 1)
        commands.emit(DiaryCommand.ObserveActivePlan(me))

        handler(settings, testScheduler).handle(commands).test {
            assertEquals(DiaryEvent.Internal.ActivePlanLoaded(plan), awaitItem())
            commands.emit(DiaryCommand.DismissActivePlan)
            assertEquals(DiaryEvent.Internal.ActivePlanLoaded(null), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(settings.settings.value.activeMealPlanId)
    }

    @Test
    fun `private plan of another account stays hidden`() = runTest {
        val settings = FakeAppSettingsRepository(AppSettings(activeMealPlanId = plan.id))
        val commands = MutableSharedFlow<DiaryCommand>(replay = 1)
        commands.emit(DiaryCommand.ObserveActivePlan(UserId("other")))

        handler(settings, testScheduler).handle(commands).test {
            assertEquals(DiaryEvent.Internal.ActivePlanLoaded(null), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `loaded plan becomes the only diary chip`() {
        val next = DiaryUpdate().update(DiaryState(), DiaryEvent.Internal.ActivePlanLoaded(plan))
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
