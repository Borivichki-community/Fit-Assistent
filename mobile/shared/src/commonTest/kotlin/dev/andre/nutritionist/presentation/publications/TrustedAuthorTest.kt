package dev.andre.nutritionist.presentation.publications

import dev.andre.nutritionist.domain.model.AuthorStatus
import dev.andre.nutritionist.domain.model.TrustedRequestState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrustedAuthorTest {

    private val update = MyPublicationsUpdate()
    private val mapper = MyPublicationsUiStateMapper()
    private val ordinary = AuthorStatus(20, 20, TrustedRequestState.NONE)

    private fun MyPublicationsState.on(event: MyPublicationsEvent) = update.update(this, event).state ?: this

    @Test
    fun `request is typed sent once and then waits for the administrator`() {
        val loaded = MyPublicationsState().on(MyPublicationsEvent.Internal.AuthorStatusLoaded(ordinary))
        val shown = requireNotNull(mapper.map(loaded).allowance)
        assertEquals("Опубликовано рецептов: 20 из 20", shown.title)
        assertTrue(shown.canRequest)

        val typed = loaded
            .on(MyPublicationsEvent.Ui.TrustRequestClicked)
            .on(MyPublicationsEvent.Ui.TrustMessageChanged("Я повар"))
        val sent = update.update(typed, MyPublicationsEvent.Ui.TrustRequestConfirmed)
        assertEquals(listOf<MyPublicationsCommand>(MyPublicationsCommand.RequestTrusted("Я повар")), sent.commands)

        val waiting = requireNotNull(sent.state).on(
            MyPublicationsEvent.Internal.TrustRequestSent(ordinary.copy(request = TrustedRequestState.PENDING)),
        )
        assertFalse(requireNotNull(mapper.map(waiting).allowance).canRequest)
        assertNull(update.update(waiting, MyPublicationsEvent.Ui.TrustRequestClicked).state)
    }

    @Test
    fun `trusted profile has no limit and nothing to ask for`() {
        val trusted = MyPublicationsState().on(
            MyPublicationsEvent.Internal.AuthorStatusLoaded(AuthorStatus(42, null, TrustedRequestState.APPROVED)),
        )

        val shown = requireNotNull(mapper.map(trusted).allowance)

        assertEquals("Доверенный профиль", shown.title)
        assertFalse(shown.canRequest)
        assertNull(mapper.map(MyPublicationsState()).allowance)
    }
}
