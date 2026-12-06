package dev.andre.nutritionist.presentation.legal

import dev.andre.nutritionist.domain.model.LegalDocuments
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeAppSettingsRepository
import dev.andre.nutritionist.fake.FakeSafetyRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LegalFeatureTest {

    private val user = UserId("andre")
    private val update = LegalUpdate()
    private val safety = FakeSafetyRepository()
    private val settings = FakeAppSettingsRepository()
    private var now = 1_000_000L
    private val handler = LegalCommandsFlowHandler(safety, settings, nowMillis = { now })

    private fun LegalState.on(event: LegalEvent): LegalState = update.update(this, event).state ?: this

    private suspend fun run(command: LegalCommand): List<LegalEvent> = handler.handle(flowOf(command)).toList()

    @Test
    fun `the gate lets through only after all three confirmations`() {
        val required = LegalState().on(LegalEvent.Ui.SessionOpened(user))
            .on(LegalEvent.Internal.Checked(user, isRequired = true))
        val partly = required.on(LegalEvent.Ui.AdultChanged(true)).on(LegalEvent.Ui.TermsChanged(true))

        assertTrue(update.update(partly, LegalEvent.Ui.AcceptClicked).commands.isEmpty())

        val complete = partly.on(LegalEvent.Ui.ConsentChanged(true))
        val accepted = update.update(complete, LegalEvent.Ui.AcceptClicked)
        assertEquals(listOf<LegalCommand>(LegalCommand.Accept(user)), accepted.commands)
        assertFalse(requireNotNull(accepted.state).isRequired)
        // Повторный показ того же экрана заново не спрашивает.
        assertTrue(update.update(complete, LegalEvent.Ui.SessionOpened(user)).commands.isEmpty())
    }

    @Test
    fun `consent given at sign up without connection is kept and sent later`() = runTest {
        safety.isOffline = true
        run(LegalCommand.RememberSignUp)

        assertEquals(listOf<LegalEvent>(LegalEvent.Internal.Checked(user, isRequired = false)), run(LegalCommand.Check(user)))
        assertEquals(LegalDocuments.VERSION, settings.settings.value.pendingLegal[user.raw])
        assertNull(settings.settings.value.signUpLegal)

        safety.isOffline = false
        run(LegalCommand.Check(user))
        assertEquals(setOf(LegalDocuments.VERSION), safety.accepted.toSet())
        assertTrue(settings.settings.value.pendingLegal.isEmpty())
        assertEquals(LegalDocuments.VERSION, settings.settings.value.acceptedLegal[user.raw])
    }

    @Test
    fun `signing in right after sign up keeps the consent just given`() = runTest {
        run(LegalCommand.RememberSignUp)
        run(LegalCommand.ForgetSignUp)

        assertEquals(listOf<LegalEvent>(LegalEvent.Internal.Checked(user, isRequired = false)), run(LegalCommand.Check(user)))
    }

    @Test
    fun `signing in asks unless the server already knows the consent`() = runTest {
        run(LegalCommand.RememberSignUp)
        now += 13 * 60 * 60 * 1000L
        run(LegalCommand.ForgetSignUp)
        assertEquals(listOf<LegalEvent>(LegalEvent.Internal.Checked(user, isRequired = true)), run(LegalCommand.Check(user)))

        safety.accepted.add(LegalDocuments.VERSION)
        assertEquals(listOf<LegalEvent>(LegalEvent.Internal.Checked(user, isRequired = false)), run(LegalCommand.Check(user)))
    }
}
