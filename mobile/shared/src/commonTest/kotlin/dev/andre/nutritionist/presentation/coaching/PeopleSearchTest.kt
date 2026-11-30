package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.PeopleQuery
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.settings.SettingsCommand
import dev.andre.nutritionist.presentation.settings.SettingsDialog
import dev.andre.nutritionist.presentation.settings.SettingsEvent
import dev.andre.nutritionist.presentation.settings.SettingsNews
import dev.andre.nutritionist.presentation.settings.SettingsState
import dev.andre.nutritionist.presentation.settings.SettingsUpdate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PeopleSearchTest {

    private val me = UserId("me")

    @Test
    fun `names and addresses are searched while identifiers are used at once`() {
        listOf("anna", "@anna.fit", "anna@example.ru").forEach { assertTrue(PeopleQuery.isSearch(it), it) }
        listOf("2f1b7c9a-1111-2222-3333-444455556666", "coach-9", "a1").forEach { assertFalse(PeopleQuery.isSearch(it), it) }
        assertEquals("anna_fit", PeopleQuery.username(" @Anna_Fit "))
        assertNull(PeopleQuery.username("анна"))
    }

    @Test
    fun `coach finds a client and invites the picked one`() {
        val update = CoachStudentsUpdate()
        val typed = CoachStudentsState(currentUserId = me, studentIdInput = "anna")

        val searching = update.update(typed, CoachStudentsEvent.Ui.InviteClicked)
        assertEquals(listOf<CoachStudentsCommand>(CoachStudentsCommand.SearchPeople("anna")), searching.commands)
        val person = PublicProfile(UserId("client-1"), "Анна", isOpen = true, username = "anna")
        val found = update.update(requireNotNull(searching.state), CoachStudentsEvent.Internal.PeopleFound(listOf(person)))
        assertEquals(listOf(person), found.state?.found)
        assertEquals("@anna", CoachStudentsUiStateMapper().map(requireNotNull(found.state)).found.single().subtitle)

        val picked = update.update(requireNotNull(found.state), CoachStudentsEvent.Ui.PersonPicked(person.userId))
        assertEquals(
            listOf<CoachStudentsCommand>(CoachStudentsCommand.InviteStudent(me, person.userId, true)),
            picked.commands,
        )
    }

    @Test
    fun `client searches a coach by address and hears when nobody is found`() {
        val update = StudentCoachingUpdate()
        val typed = StudentCoachingState(currentUserId = me, coachIdInput = "coach@example.ru")

        val searching = update.update(typed, StudentCoachingEvent.Ui.SendRequestClicked)
        assertEquals(
            listOf<StudentCoachingCommand>(StudentCoachingCommand.SearchPeople("coach@example.ru")),
            searching.commands,
        )
        val empty = update.update(requireNotNull(searching.state), StudentCoachingEvent.Internal.PeopleFound(emptyList()))
        assertTrue(empty.news.single() is StudentCoachingNews.ShowSnackbar)
        assertEquals(false, empty.state?.isRequesting)
    }

    @Test
    fun `username is checked before it is sent`() {
        val update = SettingsUpdate()
        val editing = SettingsState(userId = me, dialog = SettingsDialog.USERNAME, usernameInput = "я")

        assertTrue(update.update(editing, SettingsEvent.Ui.UsernameSaveClicked).news.single() is SettingsNews.ShowMessage)
        val saved = update.update(editing.copy(usernameInput = "@Anna"), SettingsEvent.Ui.UsernameSaveClicked)
        assertEquals(listOf<SettingsCommand>(SettingsCommand.SetUsername("anna")), saved.commands)
    }
}
