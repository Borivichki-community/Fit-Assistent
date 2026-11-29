package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CoachStudentsFlowTest {

    @Test
    fun searchAndAttentionFilterUseClientNamesAndKnownDiaryState() {
        val first = CoachStudentLink(CoachLinkId("first"), UserId("coach"), UserId("client-1"), CoachLinkStatus.ACTIVE)
        val second = CoachStudentLink(CoachLinkId("second"), UserId("coach"), UserId("client-2"), CoachLinkStatus.ACTIVE)
        val state = CoachStudentsState(
            content = CoachStudentsState.Content.Loaded(listOf(first, second)),
            overview = mapOf(
                first.studentId to CoachClientOverview("Мария Петрова", meals = emptyList()),
                second.studentId to CoachClientOverview("Марина Соколова"),
            ),
            searchQuery = "мар",
            filter = CoachClientFilter.NEEDS_ATTENTION,
        )

        val mapped = CoachStudentsUiStateMapper().map(state)
        val clients = assertIs<CoachStudentsUiState.Content.Success>(mapped.content).links
        assertEquals(listOf("Мария Петрова"), clients.map { it.studentLabel })
        assertEquals(listOf("2", "1", "2"), mapped.filters.map { it.countLabel })
        assertEquals(false, clients.single().nutrition?.hasEntries)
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

        val typed = requireNotNull(update.update(initial, CoachStudentsEvent.Ui.StudentIdChanged("student-7")).state)
        val validResult = update.update(typed, CoachStudentsEvent.Ui.InviteClicked)
        assertEquals(
            listOf(
                CoachStudentsCommand.InviteStudent(
                    coachUserId = UserId("coach-1"),
                    studentId = UserId("student-7"),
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
        val handler = CoachStudentsCommandsFlowHandler(repo, TestCoroutineDispatchers())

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
