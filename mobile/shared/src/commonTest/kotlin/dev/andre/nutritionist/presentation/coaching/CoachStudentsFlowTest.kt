package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeCoachPlanRepository
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.fake.planAssignment
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CoachStudentsFlowTest {

    @Test
    fun searchAndFiltersSeparateClientsByWhatTheyNeed() {
        val today = LocalDate(2026, 12, 2)
        fun link(id: String, status: CoachLinkStatus = CoachLinkStatus.ACTIVE) = CoachStudentLink(
            id = CoachLinkId(id),
            coachId = UserId("coach"),
            studentId = UserId("client-$id"),
            status = status,
            canViewDiary = true,
            initiator = CoachLinkInitiator.STUDENT,
        )
        val waiting = link("waiting")
        val silent = link("silent")
        val applicant = link("applicant", CoachLinkStatus.PENDING)
        val menu = listOf(planAssignment(startDate = today))
        val state = CoachStudentsState(
            today = today,
            content = CoachStudentsState.Content.Loaded(
                listOf(silent, waiting, applicant, link("gone", CoachLinkStatus.REVOKED)),
            ),
            overview = mapOf(
                waiting.studentId to CoachClientOverview("Мария Петрова", meals = emptyList(), assignments = emptyList()),
                silent.studentId to CoachClientOverview("Марина Соколова", meals = emptyList(), assignments = menu),
                applicant.studentId to CoachClientOverview("Пётр"),
            ),
        )

        val all = CoachStudentsUiStateMapper().map(state)
        val clients = assertIs<CoachStudentsUiState.Content.Success>(all.content).links
        assertEquals(
            listOf(CoachClientState.REQUEST, CoachClientState.AWAITING_MENU, CoachClientState.OFFLINE),
            clients.map { it.state },
        )
        // Все и требуют внимания.
        assertEquals(listOf("3", "2"), all.filters.map { it.countLabel })

        val searched = CoachStudentsUiStateMapper().map(
            state.copy(searchQuery = "мар", filter = CoachClientFilter.NEEDS_ATTENTION),
        )
        assertEquals(
            listOf("Мария Петрова"),
            assertIs<CoachStudentsUiState.Content.Success>(searched.content).links.map { it.studentLabel },
        )
    }

    @Test
    fun feedbackRetriesWithTheSameKeyAndAppearsForTheClient() {
        val link = CoachStudentLink(
            id = CoachLinkId("link"),
            coachId = UserId("coach"),
            studentId = UserId("student"),
            status = CoachLinkStatus.ACTIVE,
        )
        val update = CoachStudentsUpdate()
        val initial = CoachStudentsState(links = listOf(link), content = CoachStudentsState.Content.Loaded(listOf(link)))
        val opened = requireNotNull(update.update(initial, CoachStudentsEvent.Ui.OpenFeedback(link.id)).state)
        val typed = requireNotNull(update.update(opened, CoachStudentsEvent.Ui.FeedbackChanged(" Good work ")).state)
        val submission = update.update(typed, CoachStudentsEvent.Ui.SendFeedback)
        assertEquals(CoachStudentsCommand.PublishFeedback(link.id, "Good work", null), submission.commands.single())

        val key = IdempotencyKey("request")
        val failed = requireNotNull(
            update.update(requireNotNull(submission.state), CoachStudentsEvent.Internal.FeedbackFailed(key)).state,
        )
        val retry = update.update(failed, CoachStudentsEvent.Ui.SendFeedback)
        assertEquals(CoachStudentsCommand.PublishFeedback(link.id, "Good work", key), retry.commands.single())
        val published = requireNotNull(
            update.update(
                requireNotNull(retry.state),
                CoachStudentsEvent.Internal.FeedbackPublished(link.id, "Good work"),
            ).state,
        )
        val student = StudentCoachingState(links = published.links, content = StudentCoachingState.Content.Loaded)
        val content = assertIs<StudentCoachingUiState.Content.Success>(StudentCoachingUiStateMapper().map(student).content)
        assertEquals("Good work", content.activeCoaches.single().feedback)
    }

    @Test
    fun `update validates blank student id and emits InviteStudent command when valid`() {
        val update = CoachStudentsUpdate()
        val initial = CoachStudentsState(currentUserId = UserId("coach-1"))

        val blankResult = update.update(initial, CoachStudentsEvent.Ui.InviteClicked)
        assertTrue(blankResult.commands.isEmpty())
        assertTrue(blankResult.news.firstOrNull() is CoachStudentsNews.ShowSnackbar)

        val typed = requireNotNull(update.update(initial, CoachStudentsEvent.Ui.StudentIdChanged("2f1b7c9a-1111-2222-3333-444455556666")).state)
        val validResult = update.update(typed, CoachStudentsEvent.Ui.InviteClicked)
        assertEquals(
            listOf(
                CoachStudentsCommand.InviteStudent(
                    coachUserId = UserId("coach-1"),
                    studentId = UserId("2f1b7c9a-1111-2222-3333-444455556666"),
                    canViewDiary = true,
                ),
            ),
            validResult.commands,
        )
    }

    @Test
    fun `handler loads coach links and invites student`() = runTest {
        val repo = FakeCoachingRepository().apply {
            lastInvitedCoachId = UserId("coach-1")
            links.add(
                CoachStudentLink(
                    id = CoachLinkId("link-existing"),
                    coachId = UserId("coach-1"),
                    studentId = UserId("student-1"),
                    status = CoachLinkStatus.ACTIVE,
                    canViewDiary = true,
                ),
            )
            links.add(
                CoachStudentLink(
                    id = CoachLinkId("link-other"),
                    coachId = UserId("coach-2"),
                    studentId = UserId("coach-1"),
                    status = CoachLinkStatus.PENDING,
                    canViewDiary = false,
                ),
            )
        }
        val handler = CoachStudentsCommandsFlowHandler(
            coachingRepository = repo,
            dispatchers = TestCoroutineDispatchers(),
            diaryRepository = FakeDiaryRepository(),
            socialRepository = FakeSocialRepository(),
            coachPlans = FakeCoachPlanRepository(),
        )

        val loadEvents = handler.handle(flowOf(CoachStudentsCommand.LoadLinks(UserId("coach-1")))).toList()
        val loaded = assertIs<CoachStudentsEvent.Internal.LinksLoaded>(loadEvents.single())
        assertEquals(listOf(UserId("student-1")), loaded.links.map { it.studentId })

        val inviteEvents = handler.handle(
            flowOf(
                CoachStudentsCommand.InviteStudent(
                    coachUserId = UserId("coach-1"),
                    studentId = UserId("student-2"),
                    canViewDiary = true,
                ),
            ),
        ).toList()
        val invited = assertIs<CoachStudentsEvent.Internal.StudentInvited>(inviteEvents.single())
        assertEquals(UserId("student-2"), invited.link.studentId)
        assertEquals(CoachLinkStatus.PENDING, invited.link.status)
    }
}
