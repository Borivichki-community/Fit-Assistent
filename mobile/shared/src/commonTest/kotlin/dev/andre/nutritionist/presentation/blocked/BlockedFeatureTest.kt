package dev.andre.nutritionist.presentation.blocked

import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.Publications
import dev.andre.nutritionist.fake.FakeSafetyRepository
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.presentation.publications.AuthorPageCommand
import dev.andre.nutritionist.presentation.publications.AuthorPageEvent
import dev.andre.nutritionist.presentation.publications.AuthorPageState
import dev.andre.nutritionist.presentation.publications.AuthorPageUiState
import dev.andre.nutritionist.presentation.publications.AuthorPageUiStateMapper
import dev.andre.nutritionist.presentation.publications.AuthorPageUpdate
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlockedFeatureTest {

    private val anna = UserId("anna")

    @Test
    fun `a blocked author keeps the page but loses publications and follow`() {
        val update = AuthorPageUpdate()
        val shown = AuthorPageState(
            authorId = anna,
            content = AuthorPageState.Content.Success(
                PublicProfile(anna, "Анна", isOpen = true),
                Publications(emptyList(), emptyList()),
            ),
        )

        val asked = update.update(shown, AuthorPageEvent.Ui.BlockClicked)
        assertEquals(listOf<AuthorPageCommand>(AuthorPageCommand.SetBlocked(anna, true)), asked.commands)

        val blocked = requireNotNull(update.update(requireNotNull(asked.state), AuthorPageEvent.Internal.BlockChanged(true)).state)
        val ui = assertIs<AuthorPageUiState.Content.Success>(AuthorPageUiStateMapper().map(blocked).content)
        assertEquals("Разблокировать", ui.blockLabel)
        assertNull(ui.followLabel)
        assertTrue(!ui.canCopy)
    }

    @Test
    fun `without connection the saved list is shown and unblocking waits for the server`() = runTest {
        val safety = FakeSafetyRepository().apply {
            blocked.add(anna)
            isOffline = true
        }
        val handler = BlockedCommandsFlowHandler(safety, FakeSocialRepository())

        val loaded = assertIs<BlockedEvent.Internal.Loaded>(handler.handle(flowOf<BlockedCommand>(BlockedCommand.Load)).toList().single())
        assertEquals(listOf(anna), loaded.users.map { it.userId })
        assertTrue(!loaded.isComplete)

        val refused = handler.handle(flowOf<BlockedCommand>(BlockedCommand.Unblock(anna))).toList().single()
        assertIs<BlockedEvent.Internal.UnblockFailed>(refused)

        safety.isOffline = false
        val done = handler.handle(flowOf<BlockedCommand>(BlockedCommand.Unblock(anna))).toList().single()
        assertEquals(BlockedEvent.Internal.Unblocked(anna), done)
        assertTrue(safety.blocked.isEmpty())
    }
}
