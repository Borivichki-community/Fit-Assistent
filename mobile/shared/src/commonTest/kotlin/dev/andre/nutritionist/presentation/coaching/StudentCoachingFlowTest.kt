package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeCoachingRepository
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class StudentCoachingFlowTest {

    private val update = StudentCoachingUpdate()
    private val student = UserId("student-1")

    @Test
    fun `accepting an invitation sends the permission the client chose`() {
        val invite = link("invite", CoachLinkStatus.PENDING, CoachLinkInitiator.COACH)
        val loaded = StudentCoachingState(currentUserId = student, links = listOf(invite))

        val chosen = update.update(loaded, StudentCoachingEvent.Ui.DiaryConsentChanged(invite.id, false))
        assertTrue(chosen.commands.isEmpty())
        val withChoice = requireNotNull(chosen.state)
        val accepted = update.update(withChoice, StudentCoachingEvent.Ui.AcceptInviteClicked(invite.id))

        assertEquals(
            listOf(StudentCoachingCommand.RespondInvite(invite.id, accept = true, canViewDiary = false)),
            accepted.commands,
        )
    }

    @Test
    fun `diary access of an active coach changes on the server at once and ending the link is explicit`() {
        val active = link("active", CoachLinkStatus.ACTIVE, CoachLinkInitiator.COACH)
        val loaded = StudentCoachingState(currentUserId = student, links = listOf(active))

        val changed = update.update(loaded, StudentCoachingEvent.Ui.DiaryConsentChanged(active.id, false))
        assertEquals(listOf(StudentCoachingCommand.UpdateDiaryAccess(active.id, false)), changed.commands)
        val ended = update.update(loaded, StudentCoachingEvent.Ui.RevokeCoachClicked(active.id))
        assertEquals(listOf(StudentCoachingCommand.EndLink(active.id)), ended.commands)
    }

    @Test
    fun `changing the diary access keeps the coach's note on screen`() {
        val noted = link("active", CoachLinkStatus.ACTIVE, CoachLinkInitiator.COACH).copy(feedback = "Больше белка")
        val loaded = StudentCoachingState(currentUserId = student, links = listOf(noted))

        val changed = update.update(
            loaded,
            StudentCoachingEvent.Internal.LinkChanged(noted.copy(canViewDiary = false, feedback = null)),
        )

        assertEquals("Больше белка", requireNotNull(changed.state).links.single().feedback)
    }

    @Test
    fun `a request needs another user's id and is listed apart from invitations`() {
        val empty = StudentCoachingState(currentUserId = student, coachIdInput = " student-1 ")
        assertTrue(update.update(empty, StudentCoachingEvent.Ui.SendRequestClicked).commands.isEmpty())

        val ready = empty.copy(coachIdInput = " 2f1b7c9a-1111-2222-3333-444455556666 ", requestCanViewDiary = false)
        assertEquals(
            listOf(StudentCoachingCommand.RequestCoach(UserId("2f1b7c9a-1111-2222-3333-444455556666"), false)),
            update.update(ready, StudentCoachingEvent.Ui.SendRequestClicked).commands,
        )

        val mapped = StudentCoachingUiStateMapper().map(
            ready.copy(
                content = StudentCoachingState.Content.Loaded,
                coachNames = mapOf(UserId("coach-1") to "Анна"),
                links = listOf(
                    link("mine", CoachLinkStatus.PENDING, CoachLinkInitiator.STUDENT),
                    link("theirs", CoachLinkStatus.PENDING, CoachLinkInitiator.COACH),
                ),
            ),
        )
        val content = assertIs<StudentCoachingUiState.Content.Success>(mapped.content)
        assertEquals(listOf("mine"), content.sentRequests.map { it.linkId.raw })
        assertEquals(listOf("theirs"), content.pendingInvites.map { it.linkId.raw })
        assertEquals("Тренер: Анна", content.pendingInvites.single().coachLabel)
    }

    @Test
    fun `handler loads own links and answers an invitation`() = runTest {
        val coachingRepo = FakeCoachingRepository().apply {
            links.add(link("link-pending", CoachLinkStatus.PENDING, CoachLinkInitiator.COACH))
            links.add(link("coached", CoachLinkStatus.ACTIVE, CoachLinkInitiator.COACH).copy(studentId = UserId("x")))
        }
        val handler = StudentCoachingCommandsFlowHandler(
            coachingRepository = coachingRepo,
            socialRepository = FakeSocialRepository(),
            dispatchers = TestCoroutineDispatchers(),
        )

        val loaded = assertIs<StudentCoachingEvent.Internal.DataLoaded>(
            handler.handle(flowOf(StudentCoachingCommand.LoadData(student))).toList().single(),
        )
        assertEquals(listOf("link-pending"), loaded.links.map { it.id.raw })

        val answered = assertIs<StudentCoachingEvent.Internal.LinkChanged>(
            handler.handle(
                flowOf(StudentCoachingCommand.RespondInvite(CoachLinkId("link-pending"), true, canViewDiary = true)),
            ).toList().single(),
        )
        assertEquals(CoachLinkStatus.ACTIVE, answered.updatedLink.status)
        assertTrue(answered.updatedLink.canViewDiary)
    }

    @Test
    fun `a sent request shows to whom with photo, status and date`() {
        val mapped = StudentCoachingUiStateMapper(timeZone = { kotlinx.datetime.TimeZone.UTC }).map(
            StudentCoachingState(
                currentUserId = student,
                content = StudentCoachingState.Content.Loaded,
                coachNames = mapOf(UserId("coach-1") to "Анна Ковалёва"),
                coachAvatars = mapOf(UserId("coach-1") to dev.andre.nutritionist.domain.model.ImageId("img-1")),
                links = listOf(
                    link("mine", CoachLinkStatus.PENDING, CoachLinkInitiator.STUDENT)
                        .copy(createdAt = kotlinx.datetime.Instant.parse("2026-12-09T10:00:00Z")),
                ),
            ),
        )
        val request = assertIs<StudentCoachingUiState.Content.Success>(mapped.content).sentRequests.single()
        assertEquals(UserId("coach-1"), request.coachId)
        assertEquals("Анна Ковалёва", request.coachName)
        assertEquals("img-1", request.avatar?.id?.raw)
        assertEquals("Ждёт ответа тренера", request.statusLabel)
        assertEquals("Отправлена 9 декабря", request.dateLabel)
    }

    @Test
    fun `handler brings coach photos with the links`() = runTest {
        val social = FakeSocialRepository().apply {
            profiles[UserId("coach-1")] = dev.andre.nutritionist.domain.model.PublicProfile(
                UserId("coach-1"),
                "Анна",
                isOpen = true,
                avatarImageId = dev.andre.nutritionist.domain.model.ImageId("img-1"),
            )
        }
        val handler = StudentCoachingCommandsFlowHandler(
            coachingRepository = FakeCoachingRepository().apply {
                links.add(link("mine", CoachLinkStatus.PENDING, CoachLinkInitiator.STUDENT))
            },
            socialRepository = social,
            dispatchers = TestCoroutineDispatchers(),
        )
        val loaded = assertIs<StudentCoachingEvent.Internal.DataLoaded>(
            handler.handle(flowOf(StudentCoachingCommand.LoadData(student))).toList().single(),
        )
        assertEquals("img-1", loaded.coachAvatars[UserId("coach-1")]?.raw)
    }

    private fun link(id: String, status: CoachLinkStatus, initiator: CoachLinkInitiator) = CoachStudentLink(
        id = CoachLinkId(id),
        coachId = UserId("coach-1"),
        studentId = student,
        status = status,
        canViewDiary = true,
        initiator = initiator,
    )
}
