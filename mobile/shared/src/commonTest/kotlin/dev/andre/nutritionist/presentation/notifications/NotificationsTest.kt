package dev.andre.nutritionist.presentation.notifications

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.notification.AnnouncementPlan
import dev.andre.nutritionist.domain.notification.AppNotification
import dev.andre.nutritionist.domain.notification.ReminderScheduler
import dev.andre.nutritionist.domain.usecase.GetNotificationsUseCase
import dev.andre.nutritionist.domain.usecase.NotificationFeed
import dev.andre.nutritionist.fake.FakeAppSettingsRepository
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NotificationsTest {

    private val me = UserId("student")
    private val coach = UserId("coach")
    private val coaching = FakeCoachingRepository().apply {
        links.add(CoachStudentLink(CoachLinkId("mine"), coach, me, CoachLinkStatus.PENDING, canViewDiary = true))
        // Приглашение, которое отправил сам пользователь, и уже принятое не требуют ответа.
        links.add(CoachStudentLink(CoachLinkId("sent"), me, UserId("other"), CoachLinkStatus.PENDING))
        links.add(CoachStudentLink(CoachLinkId("active"), coach, me, CoachLinkStatus.ACTIVE))
    }
    private val social = FakeSocialRepository(me).apply {
        profiles[coach] = PublicProfile(coach, "Анна", isOpen = true)
    }
    private val useCase = GetNotificationsUseCase(coaching, FakeDiaryRepository(), social, TestCoroutineDispatchers())

    @Test
    fun feedContainsOnlyPendingInvitesAddressedToMe() = runTest {
        val feed = useCase(me).getOrThrow()

        val invite = assertIs<AppNotification.CoachInvite>(feed.items.single())
        assertEquals(CoachLinkId("mine"), invite.linkId)
        assertEquals(
            "Анна приглашает вас в ученики и просит доступ к дневнику",
            NotificationTextFormatter.description(invite),
        )
    }

    @Test
    fun unavailableServerKeepsTheFeedAndMarksItIncomplete() = runTest {
        coaching.errorToThrow = IllegalStateException("offline")

        val feed = useCase(me).getOrThrow()

        assertTrue(feed.invitesUnavailable)
        assertTrue(feed.items.isEmpty())
    }

    @Test
    fun eachInviteIsAnnouncedOnceAndPendingQueueIsSilent() {
        val invite = AppNotification.CoachInvite(CoachLinkId("mine"), coach, "Анна", false)
        val queue = AppNotification.SyncProblem(failedCount = 0, pendingCount = 2)
        val first = AnnouncementPlan.of(NotificationFeed(listOf(invite, queue)), announced = emptySet())

        assertEquals(listOf<AppNotification>(invite), first.toAnnounce)

        val second = AnnouncementPlan.of(NotificationFeed(listOf(invite)), announced = setOf(invite.key))
        assertTrue(second.toAnnounce.isEmpty())
        assertEquals(setOf(invite.key), second.stillAnnounced)

        val offline = AnnouncementPlan.of(
            NotificationFeed(emptyList(), invitesUnavailable = true),
            announced = setOf(invite.key),
        )
        assertEquals(setOf(invite.key), offline.stillAnnounced)
    }

    @Test
    fun acceptingInviteRefreshesTheFeed() = runTest {
        val handler = handler()

        val events = handler.handle(
            flowOf(NotificationsCommand.AnswerInvite(me, CoachLinkId("mine"), accept = true)),
        ).toList()

        assertEquals(NotificationsEvent.Internal.InviteResolved(true), events.first())
        assertTrue(assertIs<NotificationsEvent.Internal.FeedLoaded>(events.last()).feed.items.isEmpty())
    }

    @Test
    fun enablingReminderPersistsSchedulesAndAsksForPermission() = runTest {
        val scheduled = mutableListOf<Set<MealType>>()
        val handler = handler(scheduler = object : ReminderScheduler {
            override fun apply(meals: Set<MealType>) {
                scheduled.add(meals)
            }
        })
        val next = NotificationsUpdate().update(
            NotificationsState(userId = me),
            NotificationsEvent.Ui.ReminderToggled(MealType.LUNCH, enabled = true),
        )

        val events = handler.handle(flowOf(next.commands.single())).toList()

        assertEquals(listOf(NotificationsNews.RequestPermission), next.news)
        assertEquals(listOf(setOf(MealType.LUNCH)), scheduled)
        val changed = assertIs<NotificationsEvent.Internal.SettingsChanged>(events.single())
        assertEquals(setOf(MealType.LUNCH), changed.settings.mealReminders)
    }

    private fun handler(
        scheduler: ReminderScheduler = object : ReminderScheduler {
            override fun apply(meals: Set<MealType>) = Unit
        },
    ) = NotificationsCommandsFlowHandler(
        getNotifications = useCase,
        coachingRepository = coaching,
        diaryRepository = FakeDiaryRepository(),
        settingsRepository = FakeAppSettingsRepository(),
        reminderScheduler = scheduler,
    )
}
