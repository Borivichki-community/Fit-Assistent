package dev.andre.nutritionist.presentation.coachdirectory

import dev.andre.nutritionist.domain.model.CoachWork
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PagedResult
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.FakeMealPlanRepository
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.presentation.coachcard.CoachCardCommand
import dev.andre.nutritionist.presentation.coachcard.CoachCardEvent
import dev.andre.nutritionist.presentation.coachcard.CoachCardState
import dev.andre.nutritionist.presentation.coachcard.CoachCardUiStateMapper
import dev.andre.nutritionist.presentation.coachcard.CoachCardUpdate
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferCommand
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferCommandsFlowHandler
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferEvent
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferState
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferUiStateMapper
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferUpdate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class CoachDirectoryScreensTest {

    private val me = UserId("me")
    private val coachId = UserId("coach")
    private val anna = PublicProfile(UserId("a"), "Анна", isOpen = true, offersCoaching = true)
    private val boris = PublicProfile(UserId("b"), "Борис", isOpen = true, offersCoaching = true)

    @Test
    fun searchStartsTheListAgainAndIgnoresTheOldAnswer() {
        val update = CoachDirectoryUpdate()
        val loading = requireNotNull(update.update(CoachDirectoryState(), CoachDirectoryEvent.Ui.Load).state)
        val typed = requireNotNull(
            update.update(loading, CoachDirectoryEvent.Ui.DraftChanged(CoachWork(city = " Казань ", homeVisits = true))).state,
        )
        val searched = update.update(typed, CoachDirectoryEvent.Ui.SearchClicked)
        val wanted = CoachWork(city = "Казань", homeVisits = true)
        assertEquals(CoachDirectoryCommand.Load(null, wanted), searched.commands.single())

        val state = requireNotNull(searched.state)
        assertNull(update.update(state, CoachDirectoryEvent.Internal.Loaded(null, listOf(anna), null)).state)
        val found = requireNotNull(
            update.update(
                state,
                CoachDirectoryEvent.Internal.Loaded(null, listOf(boris.copy(work = wanted)), null, wanted),
            ).state,
        )
        val shown = CoachDirectoryUiStateMapper().map(found)
        assertEquals("Казань · выезд", shown.filterLabel)
        assertEquals("Казань · выезд", shown.coaches.single().workLabel)

        val cleared = update.update(found, CoachDirectoryEvent.Ui.SearchCleared)
        assertEquals(CoachDirectoryCommand.Load(null), cleared.commands.single())
    }

    @Test
    fun directoryAddsNextPagesAndKeepsThemAfterAFailure() {
        val update = CoachDirectoryUpdate()
        val loading = update.update(CoachDirectoryState(), CoachDirectoryEvent.Ui.Load)
        assertEquals(CoachDirectoryCommand.Load(null), loading.commands.single())
        // Пока порция грузится, повторное нажатие ничего не запрашивает.
        assertTrue(update.update(requireNotNull(loading.state), CoachDirectoryEvent.Ui.LoadMore).commands.isEmpty())

        val first = requireNotNull(
            update.update(
                requireNotNull(loading.state),
                CoachDirectoryEvent.Internal.Loaded(null, listOf(anna), "next"),
            ).state,
        )
        val more = update.update(first, CoachDirectoryEvent.Ui.LoadMore)
        assertEquals(CoachDirectoryCommand.Load("next"), more.commands.single())
        val failed = requireNotNull(
            update.update(requireNotNull(more.state), CoachDirectoryEvent.Internal.LoadFailed()).state,
        )
        assertEquals(listOf(anna), failed.coaches)
        assertTrue(CoachDirectoryUiStateMapper().map(failed).canRetry)

        val retried = requireNotNull(update.update(failed, CoachDirectoryEvent.Ui.LoadMore).state)
        val all = requireNotNull(
            update.update(retried, CoachDirectoryEvent.Internal.Loaded("next", listOf(anna, boris), null)).state,
        )
        assertEquals(listOf(anna, boris), all.coaches)
        assertTrue(update.update(all, CoachDirectoryEvent.Ui.LoadMore).commands.isEmpty())
    }

    @Test
    fun offerShowsAboutPublicPlansAndExistingRequest() = runTest {
        val social = FakeSocialRepository(me)
        social.profiles[coachId] = PublicProfile(
            coachId,
            "Анна",
            isOpen = true,
            offersCoaching = true,
            coachingAbout = "Помогаю с рационом",
        )
        val plans = FakeMealPlanRepository()
        plans.plans.add(plan("paid", coachId, price = Money.fromMinor(150_000), mode = AccessMode.PAID))
        plans.plans.add(plan("other", UserId("someone")))
        val coaching = FakeCoachingRepository()
        coaching.links.add(CoachStudentLink(CoachLinkId("l"), coachId, me, CoachLinkStatus.PENDING))
        val handler = CoachOfferCommandsFlowHandler(social, plans, coaching)

        val loaded = handler.handle(flowOf(CoachOfferCommand.Load(coachId, me))).toList().single()
        val state = requireNotNull(
            CoachOfferUpdate().update(CoachOfferState(coachId = coachId, userId = me), loaded).state,
        )
        val ui = requireNotNull(CoachOfferUiStateMapper().map(state).offer)

        assertEquals("Помогаю с рационом", ui.about)
        assertEquals(listOf("paid"), ui.plans.map { it.title })
        assertTrue(ui.plans.single().priceLabel.startsWith("7 дн. · 1"), ui.plans.single().priceLabel)
        assertTrue(!ui.showRequest && requireNotNull(ui.statusLabel).startsWith("Заявка"))
    }

    @Test
    fun personWithoutCoachingHasNoOfferAndRequestIsSentOnce() = runTest {
        val social = FakeSocialRepository(me)
        social.profiles[coachId] = PublicProfile(coachId, "Анна", isOpen = true)
        val handler = CoachOfferCommandsFlowHandler(social, FakeMealPlanRepository(), FakeCoachingRepository())

        val loaded = handler.handle(flowOf(CoachOfferCommand.Load(coachId, me))).toList().single()
        assertEquals(CoachOfferEvent.Internal.Loaded(coachId, null), loaded)

        val update = CoachOfferUpdate()
        val offered = CoachOfferState(coachId, me, CoachOfferState.Offer("", emptyList()), canViewDiary = false)
        val sent = update.update(offered, CoachOfferEvent.Ui.RequestClicked)
        assertEquals(CoachOfferCommand.Request(coachId, canViewDiary = false), sent.commands.single())
        assertTrue(update.update(requireNotNull(sent.state), CoachOfferEvent.Ui.RequestClicked).commands.isEmpty())
        // На своей странице заявку отправить нельзя.
        val own = offered.copy(userId = coachId)
        assertTrue(update.update(own, CoachOfferEvent.Ui.RequestClicked).commands.isEmpty())
        assertTrue(!requireNotNull(CoachOfferUiStateMapper().map(own).offer).showRequest)
        assertNull(CoachOfferUiStateMapper().map(CoachOfferState()).offer)
    }

    @Test
    fun coachCardIsSavedOnlyAfterItWasReceivedAndChanged() {
        val update = CoachCardUpdate()
        val mapper = CoachCardUiStateMapper()
        val loading = requireNotNull(update.update(CoachCardState(), CoachCardEvent.Ui.Load(me)).state)
        assertTrue(update.update(loading, CoachCardEvent.Ui.SaveClicked).commands.isEmpty())
        val stored = PublicProfile(me, "Я", isOpen = false)
        val loaded = requireNotNull(update.update(loading, CoachCardEvent.Internal.Loaded(stored)).state)
        assertTrue(!mapper.map(loaded).canSave)

        var state = requireNotNull(update.update(loaded, CoachCardEvent.Ui.ListedChanged(true)).state)
        state = requireNotNull(update.update(state, CoachCardEvent.Ui.AboutChanged("О себе ")).state)
        state = requireNotNull(
            update.update(state, CoachCardEvent.Ui.WorkChanged(CoachWork(city = "Казань ", plansOnly = true))).state,
        )
        assertTrue(mapper.map(state).canSave)
        assertTrue(requireNotNull(mapper.map(state).notice).startsWith("Профиль закрыт"))
        val saving = update.update(state, CoachCardEvent.Ui.SaveClicked)

        assertEquals(
            CoachCardCommand.Save(offersCoaching = true, about = "О себе", work = CoachWork(city = "Казань", plansOnly = true)),
            saving.commands.single(),
        )
        val failed = requireNotNull(
            update.update(requireNotNull(saving.state), CoachCardEvent.Internal.SaveFailed).state,
        )
        assertEquals("О себе ", failed.about)
        // Повторное открытие вкладки не стирает набранное.
        assertNull(update.update(failed, CoachCardEvent.Ui.Load(me)).state)
    }

    @Test
    fun failedCardLoadCanBeRetried() {
        val update = CoachCardUpdate()
        val loading = requireNotNull(update.update(CoachCardState(), CoachCardEvent.Ui.Load(me)).state)
        val failed = requireNotNull(update.update(loading, CoachCardEvent.Internal.LoadFailed).state)

        assertTrue(CoachCardUiStateMapper().map(failed).canRetry)
        assertEquals(CoachCardCommand.Load(me), update.update(failed, CoachCardEvent.Ui.Retry).commands.single())
    }

    @Test
    fun directoryHandlerReportsFailure() = runTest {
        val social = FakeSocialRepository(me)
        social.coachPages = mapOf(null to PagedResult(listOf(anna), "next"))
        val handler = CoachDirectoryCommandsFlowHandler(social)
        val command = CoachDirectoryCommand.Load(null)

        assertEquals(
            CoachDirectoryEvent.Internal.Loaded(null, listOf(anna), "next"),
            handler.handle(flowOf(command)).toList().single(),
        )
        social.errorToThrow = DomainError.NetworkUnavailable("offline")
        assertEquals(CoachDirectoryEvent.Internal.LoadFailed(), handler.handle(flowOf(command)).toList().single())
    }

    private fun plan(
        title: String,
        author: UserId,
        price: Money = Money.ZERO,
        mode: AccessMode = AccessMode.FREE,
    ) = MealPlanTemplate(
        id = MealPlanTemplateId(title),
        authorId = author,
        title = title,
        durationDays = 7,
        visibility = ContentVisibility.PUBLIC,
        accessMode = mode,
        price = price,
    )
}
