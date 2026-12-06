package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoachEndLinkTest {

    private val update = CoachStudentsUpdate()

    private fun link(id: String, status: CoachLinkStatus) = CoachStudentLink(
        id = CoachLinkId(id),
        coachId = UserId("coach"),
        studentId = UserId("client-$id"),
        status = status,
        canViewDiary = true,
    )

    private fun state(vararg links: CoachStudentLink) = CoachStudentsState(
        today = LocalDate(2026, 12, 7),
        links = links.toList(),
        content = CoachStudentsState.Content.Loaded(links.toList()),
    )

    @Test
    fun `ending an active link also releases the targets the coach set`() {
        val result = update.update(state(link("a", CoachLinkStatus.ACTIVE)), CoachStudentsEvent.Ui.EndLinkClicked(CoachLinkId("a")))

        val command = result.commands.single() as CoachStudentsCommand.EndLink
        assertEquals(CoachLinkId("a"), command.linkId)
        assertEquals(UserId("client-a"), command.releaseTargetsOf)
    }

    @Test
    fun `withdrawing an invitation that was never accepted has no targets to release`() {
        val result = update.update(state(link("p", CoachLinkStatus.PENDING)), CoachStudentsEvent.Ui.EndLinkClicked(CoachLinkId("p")))

        assertNull((result.commands.single() as CoachStudentsCommand.EndLink).releaseTargetsOf)
    }
}
