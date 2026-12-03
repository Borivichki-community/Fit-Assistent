package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.copyFor
import dev.andre.nutritionist.domain.model.copyForClient
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase
import dev.andre.nutritionist.fake.FakeMealPlanRepository
import dev.andre.nutritionist.presentation.coaching.ClientDiaryCommand
import dev.andre.nutritionist.presentation.coaching.ClientDiaryEvent
import dev.andre.nutritionist.presentation.coaching.ClientDiaryState
import dev.andre.nutritionist.presentation.coaching.ClientDiaryUpdate
import dev.andre.nutritionist.presentation.coaching.ClientSummary
import dev.andre.nutritionist.presentation.model.DetailPlanPicker
import dev.andre.nutritionist.presentation.model.loadDetailPlanPicker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class ClientPlanSectionsTest {

    private val coach = UserId("coach")
    private val anna = UserId("anna")
    private val update = MealPlansUpdate()
    private val mapper = MealPlansUiStateMapper()

    private val personal = plan("personal", AccessMode.FREE)
    private val shared = plan("shared", AccessMode.COACH_ASSIGNED)
    private val annas = plan("annas", AccessMode.COACH_ASSIGNED).copy(clientId = anna)
    private val boris = plan("boris", AccessMode.COACH_ASSIGNED).copy(clientId = UserId("boris"))
    private val loaded = MealPlansEvent.Internal.DataLoaded(
        MealPlansSnapshot(plans = listOf(personal, shared, annas, boris), recipes = emptyList()),
    )

    private fun shown(state: MealPlansState) = requireNotNull(update.update(state, loaded).state)

    @Test
    fun eachSectionShowsOnlyItsOwnPlans() {
        val mine = shown(MealPlansState(currentUserId = coach, isCoach = true))
        val common = shown(MealPlansState(currentUserId = coach, isCoach = true, clientPlansOnly = true))
        val client = shown(
            MealPlansState(currentUserId = coach, isCoach = true, clientPlansOnly = true, clientId = anna),
        )

        assertEquals(listOf(personal), mine.plans)
        assertEquals(listOf(shared), common.plans)
        assertEquals(listOf(annas), client.plans)
        assertEquals(listOf(shared), client.sharedPlans)
        assertTrue(assertIs<MealPlansUiState.Content.Success>(mapper.map(client).content).canAddShared)
        assertTrue(!assertIs<MealPlansUiState.Content.Success>(mapper.map(common).content).canAddShared)
    }

    @Test
    fun personalPlansCannotBecomeCoachingPlans() {
        val mine = MealPlansState(currentUserId = coach, isCoach = true, sheet = MealPlansSheet.Create)

        assertNull(update.update(mine, MealPlansEvent.Ui.AccessModeSelected(AccessMode.COACH_ASSIGNED)).state)
        val sheet = assertIs<PlanSheetUiModel.Create>(mapper.map(mine).sheet)
        assertEquals(listOf(AccessMode.FREE, AccessMode.PAID), sheet.accessOptions.map { it.mode })
    }

    @Test
    fun newAndCopiedPlansBelongToTheClient() {
        val client = MealPlansState(
            currentUserId = coach,
            isCoach = true,
            clientPlansOnly = true,
            clientId = anna,
            sharedPlans = listOf(shared),
            titleInput = "Сушка",
            accessMode = AccessMode.COACH_ASSIGNED,
        )

        val created = update.update(client, MealPlansEvent.Ui.CreatePlanClicked).commands.single()
        assertEquals(anna, assertIs<MealPlansCommand.CreatePlan>(created).clientId)
        val copied = update.update(client, MealPlansEvent.Ui.SharedPlanPicked(shared.id))
        assertEquals(MealPlansCommand.CopyToClient(shared.id, anna), copied.commands.single())
        // Пока копия создаётся, повторное нажатие не создаёт вторую.
        val busy = requireNotNull(copied.state)
        assertTrue(update.update(busy, MealPlansEvent.Ui.SharedPlanPicked(shared.id)).commands.isEmpty())
    }

    @Test
    fun copyForClientStaysClosedAndOwnCopyForgetsTheClient() {
        val copy = shared.copyForClient(anna, MealPlanTemplateId("copy"))

        assertEquals(anna, copy.clientId)
        assertEquals(coach, copy.authorId)
        assertEquals(AccessMode.COACH_ASSIGNED, copy.accessMode)
        assertNull(annas.copyFor(coach, RecipeAuthorType.COACH).clientId)
    }

    @Test
    fun catalogOffersOnlyPersonalPlans() = runTest {
        val repository = FakeMealPlanRepository().apply { plans.addAll(listOf(personal, shared, annas)) }

        val picker = loadDetailPlanPicker(PlaceFoodInMealPlansUseCase(repository), coach)

        assertEquals(listOf(personal.id), assertIs<DetailPlanPicker.Ready>(picker).plans.map { it.id })
    }

    @Test
    fun assigningASharedPlanAsksForACopyAndRetryUsesTheCopy() {
        val diary = ClientDiaryUpdate()
        val link = CoachStudentLink(CoachLinkId("link"), coach, anna, CoachLinkStatus.ACTIVE)
        val state = ClientDiaryState(
            coachId = coach,
            studentId = anna,
            client = ClientSummary(link = link, plans = listOf(shared)),
            assignSheet = ClientDiaryState.AssignSheet(
                selectedPlanId = shared.id,
                startDate = LocalDate(2026, 12, 2),
            ),
        )

        val sent = diary.update(state, ClientDiaryEvent.Ui.SendAssignment)
        assertTrue(assertIs<ClientDiaryCommand.Assign>(sent.commands.single()).isShared)

        val failed = requireNotNull(
            diary.update(requireNotNull(sent.state), ClientDiaryEvent.Internal.AssignFailed("нет сети", annas)).state,
        )
        val retried = diary.update(failed, ClientDiaryEvent.Ui.SendAssignment).commands.single()
        val command = assertIs<ClientDiaryCommand.Assign>(retried)
        assertEquals(annas.id, command.planId)
        assertTrue(!command.isShared)
    }

    private fun plan(id: String, access: AccessMode) = MealPlanTemplate(
        id = MealPlanTemplateId(id),
        authorId = coach,
        title = id,
        durationDays = 1,
        accessMode = access,
    )
}
