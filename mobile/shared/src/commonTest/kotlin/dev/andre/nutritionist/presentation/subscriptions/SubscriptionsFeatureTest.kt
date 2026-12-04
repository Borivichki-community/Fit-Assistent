package dev.andre.nutritionist.presentation.subscriptions

import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubscriptionsFeatureTest {

    private val update = SubscriptionsUpdate()
    private val mapper = SubscriptionsUiStateMapper()
    private val anna = PublicProfile(UserId("anna"), "Анна", isOpen = true, followersCount = 2, followedByMe = true)
    private val oleg = PublicProfile(UserId("oleg"), "Олег", isOpen = true, followedByMe = true)

    private fun SubscriptionsState.on(event: SubscriptionsEvent): SubscriptionsState = update.update(this, event).state ?: this

    @Test
    fun `pages are appended and reopening replaces the list without hiding it`() {
        val first = SubscriptionsState().on(SubscriptionsEvent.Ui.Opened)
            .on(SubscriptionsEvent.Internal.Loaded(null, listOf(anna), "20"))
        val both = first.on(SubscriptionsEvent.Ui.LoadMore)
            .on(SubscriptionsEvent.Internal.Loaded("20", listOf(anna, oleg), null))

        assertEquals(listOf("Анна", "Олег"), mapper.map(both).authors.map { it.name })

        val reopened = both.on(SubscriptionsEvent.Ui.Opened)
        assertEquals(2, mapper.map(reopened).authors.size)
        val failed = reopened.on(SubscriptionsEvent.Internal.LoadFailed)
        assertEquals(2, mapper.map(failed).authors.size)
        assertTrue(mapper.map(failed).canRetry)
    }

    @Test
    fun `unfollowing removes the author only after the server agrees`() {
        val shown = SubscriptionsState(authors = listOf(anna, oleg), isLoaded = true)

        val asked = update.update(shown, SubscriptionsEvent.Ui.UnfollowClicked(anna.userId))
        assertEquals(listOf<SubscriptionsCommand>(SubscriptionsCommand.Unfollow(anna.userId)), asked.commands)
        val busy = requireNotNull(asked.state)
        assertTrue(mapper.map(busy).authors.first().isBusy)

        val done = busy.on(SubscriptionsEvent.Internal.Unfollowed(anna.userId))
        assertEquals(listOf("Олег"), mapper.map(done).authors.map { it.name })
        assertNull(mapper.map(done).message)
    }
}
