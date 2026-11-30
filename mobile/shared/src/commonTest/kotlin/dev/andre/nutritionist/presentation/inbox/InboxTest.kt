package dev.andre.nutritionist.presentation.inbox

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.domain.model.CoachingEventId
import dev.andre.nutritionist.domain.model.CoachingEventType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.notification.AnnouncementPlan
import dev.andre.nutritionist.domain.notification.AppNotification
import dev.andre.nutritionist.domain.notification.InboxIndicator
import dev.andre.nutritionist.domain.usecase.GetInboxUseCase
import dev.andre.nutritionist.domain.usecase.Inbox
import dev.andre.nutritionist.domain.usecase.InboxEntry
import dev.andre.nutritionist.domain.usecase.NotificationFeed
import dev.andre.nutritionist.fake.FakeAppSettingsRepository
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.FakeInboxCache
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class InboxTest {

    private val client = UserId("student-1")
    private val coach = UserId("coach-1")
    private val coaching = FakeCoachingRepository()
    private val settings = FakeAppSettingsRepository()
    private val cache = FakeInboxCache()
    private val getInbox =
        GetInboxUseCase(coaching, FakeSocialRepository(), settings, cache, TestCoroutineDispatchers())
    private val indicator = InboxIndicator(coaching, settings)

    @Test
    fun `a request is unread for the other side and only its newest event offers an answer`() = runTest {
        coaching.links.add(pending(CoachLinkInitiator.STUDENT))
        coaching.events.add(event("earlier", CoachingEventType.LINK_REQUESTED, client, 1_000))
        coaching.events.add(event("latest", CoachingEventType.LINK_REQUESTED, client, 2_000))

        val forCoach = getInbox(coach).getOrThrow().entries
        assertEquals(listOf("latest", "earlier"), forCoach.map { it.event.id.raw })
        assertEquals(listOf(true, false), forCoach.map { it.awaitsAnswer })
        assertTrue(forCoach.all { it.isUnread && it.viewerIsCoach })
        assertEquals("Пришла заявка", InboxTextFormatter.title(forCoach.first()))

        val forClient = getInbox(client).getOrThrow().entries
        assertTrue(forClient.none { it.isUnread || it.awaitsAnswer })
        assertEquals("Заявка отправлена", InboxTextFormatter.title(forClient.first()))
    }

    @Test
    fun `an invitation sent before the feed existed is still listed with its answer`() = runTest {
        coaching.links.add(pending(CoachLinkInitiator.COACH))

        val entry = getInbox(client).getOrThrow().entries.single()

        assertEquals(CoachingEventType.LINK_INVITED, entry.event.type)
        assertTrue(entry.awaitsAnswer)
        assertEquals("Приглашение от тренера", InboxTextFormatter.title(entry))
    }

    @Test
    fun `opening the inbox reads it and puts out the indicator while own actions never light it`() = runTest {
        coaching.events.add(event("accepted", CoachingEventType.LINK_ACCEPTED, coach, 5_000))
        indicator.refresh(client)
        assertTrue(indicator.hasUnread(client).first())
        assertFalse(indicator.hasUnread(coach).first())
        val handler = InboxCommandsFlowHandler(getInbox, coaching, indicator, cache)

        val loaded = assertIs<InboxEvent.Internal.Loaded>(
            handler.handle(flowOf(InboxCommand.Load(client))).toList().single(),
        )

        val entry = loaded.inbox.entries.single()
        assertTrue(entry.isUnread)
        assertEquals("Тренер принял заявку", InboxTextFormatter.title(entry))
        assertFalse(indicator.hasUnread(client).first())
        coaching.events.add(event("mine", CoachingEventType.DIARY_ACCESS_REVOKED, client, 9_000))
        indicator.refresh(client)
        assertFalse(indicator.hasUnread(client).first())
    }

    @Test
    fun `answers are sent once and an item opens the screen of its subject`() {
        val update = InboxUpdate()
        val plan = entry(event("plan", CoachingEventType.PLAN_PROPOSED, coach, 1_000), viewerIsCoach = false)
        val loaded = InboxState(userId = client, content = InboxState.Content.Success(Inbox(listOf(plan))))

        val answered = update.update(loaded, InboxEvent.Ui.AnswerClicked(CoachLinkId("link-1"), accept = true))
        assertEquals(listOf(InboxCommand.Answer(CoachLinkId("link-1"), true)), answered.commands)
        val busy = requireNotNull(answered.state)
        assertTrue(update.update(busy, InboxEvent.Ui.AnswerClicked(CoachLinkId("link-1"), true)).commands.isEmpty())
        assertEquals(
            listOf(InboxCommand.Load(client)),
            update.update(busy, InboxEvent.Internal.Answered(accepted = true)).commands,
        )

        assertEquals(
            listOf(InboxNews.Open(InboxTarget.CLIENT_PLANS)),
            update.update(loaded, InboxEvent.Ui.ItemClicked("plan")).news,
        )
        val coachState = loaded.copy(
            content = InboxState.Content.Success(Inbox(listOf(plan.copy(viewerIsCoach = true)))),
        )
        assertEquals(
            listOf(InboxNews.Open(InboxTarget.COACH_CLIENTS)),
            update.update(coachState, InboxEvent.Ui.ItemClicked("plan")).news,
        )
        // Неудачное обновление не стирает уже показанное.
        assertEquals(null, update.update(loaded, InboxEvent.Internal.LoadFailed).state?.content?.takeIf { it != loaded.content })
    }

    @Test
    fun `items show the day and time of the event`() {
        val mapper = InboxUiStateMapper(
            now = { Instant.parse("2026-12-02T10:00:00Z") },
            timeZone = { TimeZone.UTC },
        )
        val entries = listOf("2026-12-02T08:05:00Z", "2026-12-01T21:30:00Z", "2026-11-26T12:00:00Z").map { at ->
            entry(
                event(at, CoachingEventType.PLAN_ACCEPTED, client, Instant.parse(at).toEpochMilliseconds(), "План"),
                viewerIsCoach = true,
            )
        }

        val ui = mapper.map(InboxState(content = InboxState.Content.Success(Inbox(entries))))

        val days = assertIs<InboxUiState.Content.Success>(ui.content).days
        assertEquals(listOf("Сегодня", "Вчера", "26 ноя"), days.map { it.label })
        val items = days.flatMap { it.items }
        assertEquals(listOf("08:05", "21:30", "12:00"), items.map { it.timeLabel })
        assertEquals("Клиент принял рацион", items.first().title)
        assertEquals("«План» · Клиент Анна", items.first().description)
    }

    @Test
    fun `without the server the saved notifications are shown with a notice`() = runTest {
        coaching.links.add(pending(CoachLinkInitiator.COACH))
        coaching.events.add(event("invited", CoachingEventType.LINK_INVITED, coach, 1_000))
        assertFalse(getInbox(client).getOrThrow().isOffline)

        coaching.errorToThrow = DomainError.NetworkUnavailable("offline")
        val offline = getInbox(client).getOrThrow()

        assertTrue(offline.isOffline)
        assertEquals(listOf("invited"), offline.entries.map { it.event.id.raw })
        // Из копии нельзя ответить, и она не считается новой.
        assertTrue(offline.entries.none { it.awaitsAnswer || it.isUnread })
        val ui = InboxUiStateMapper().map(InboxState(content = InboxState.Content.Success(offline)))
        assertContains(requireNotNull(assertIs<InboxUiState.Content.Success>(ui.content).offlineNotice), "Нет связи")
    }

    @Test
    fun `deleted notifications disappear at once and do not come back`() = runTest {
        coaching.events.add(event("first", CoachingEventType.LINK_ACCEPTED, coach, 1_000))
        coaching.events.add(event("second", CoachingEventType.PLAN_PROPOSED, coach, 2_000))
        val update = InboxUpdate()
        val handler = InboxCommandsFlowHandler(getInbox, coaching, indicator, cache)
        val loaded = InboxState(userId = client, content = InboxState.Content.Success(getInbox(client).getOrThrow()))

        val deleted = update.update(loaded, InboxEvent.Ui.DeleteClicked("first"))
        val afterOne = assertIs<InboxState.Content.Success>(requireNotNull(deleted.state).content)
        assertEquals(listOf("second"), afterOne.inbox.entries.map { it.event.id.raw })
        handler.handle(flowOf(deleted.commands.single())).toList()
        assertEquals(listOf("second"), getInbox(client).getOrThrow().entries.map { it.event.id.raw })

        val cleared = update.update(requireNotNull(deleted.state), InboxEvent.Ui.ClearAllClicked)
        handler.handle(flowOf(cleared.commands.single())).toList()
        assertTrue(getInbox(client).getOrThrow().entries.isEmpty())
        coaching.errorToThrow = DomainError.NetworkUnavailable("offline")
        assertTrue(getInbox(client).getOrThrow().entries.isEmpty())
    }

    @Test
    fun `system notifications announce an unread event once and never repeat the invitation`() {
        val invite = AppNotification.CoachInvite(CoachLinkId("link-1"), coach, "Анна", canViewDiary = true)
        val update = AppNotification.CoachingUpdate(
            client,
            entry(event("invited", CoachingEventType.LINK_INVITED, coach, 1_000), viewerIsCoach = false),
        )
        val feed = NotificationFeed(listOf(invite))

        val first = AnnouncementPlan.of(feed, emptySet(), client, listOf(update))
        assertEquals(listOf(update.key), first.toAnnounce.map { it.key })
        val announced = first.stillAnnounced + first.toAnnounce.map { it.key }

        val second = AnnouncementPlan.of(feed, announced, client, listOf(update))
        assertTrue(second.toAnnounce.isEmpty())
        assertTrue(update.key in second.stillAnnounced)
        // Без ответа сервера и при проверке другого аккаунта отметки о показе сохраняются.
        val offline = AnnouncementPlan.of(NotificationFeed(emptyList()), announced, client, updates = null)
        assertTrue(update.key in offline.stillAnnounced)
        val otherAccount = AnnouncementPlan.of(NotificationFeed(emptyList()), announced, coach, emptyList())
        assertTrue(update.key in otherAccount.stillAnnounced)
    }

    private fun pending(initiator: CoachLinkInitiator) = CoachStudentLink(
        id = CoachLinkId("link-1"),
        coachId = coach,
        studentId = client,
        status = CoachLinkStatus.PENDING,
        canViewDiary = true,
        initiator = initiator,
    )

    private fun event(id: String, type: CoachingEventType, actor: UserId, atMs: Long, plan: String = "") =
        CoachingEvent(
            id = CoachingEventId(id),
            type = type,
            linkId = CoachLinkId("link-1"),
            coachId = coach,
            studentId = client,
            actorId = actor,
            planTitle = plan,
            createdAt = Instant.fromEpochMilliseconds(atMs),
        )

    private fun entry(event: CoachingEvent, viewerIsCoach: Boolean) = InboxEntry(
        event = event,
        counterpartName = "Анна",
        viewerIsCoach = viewerIsCoach,
        isOwnAction = false,
        isUnread = true,
        awaitsAnswer = false,
    )
}
