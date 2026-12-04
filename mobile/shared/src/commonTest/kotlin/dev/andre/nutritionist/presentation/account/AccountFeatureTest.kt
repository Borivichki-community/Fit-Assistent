package dev.andre.nutritionist.presentation.account

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.repository.AccountInfo
import dev.andre.nutritionist.domain.repository.AccountRepository
import dev.andre.nutritionist.fake.FakeSocialRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AccountFeatureTest {

    private val update = AccountUpdate()
    private val mapper = AccountUiStateMapper()
    private val account = AccountInfo("andre", "a@example.com", "Андрей", "Петров")

    private fun AccountState.on(event: AccountEvent): AccountState = update.update(this, event).state ?: this

    private val loaded = AccountState().on(AccountEvent.Internal.Loaded(account))

    @Test
    fun `a changed name is saved on leaving and an unchanged one just leaves`() {
        assertEquals(listOf<AccountNews>(AccountNews.Leave), update.update(loaded, AccountEvent.Ui.BackRequested).news)

        val edited = loaded.on(AccountEvent.Ui.FirstNameChanged(" Андрей "))
            .on(AccountEvent.Ui.LastNameChanged("Иванов"))
        val leaving = update.update(edited, AccountEvent.Ui.BackRequested)

        assertEquals(listOf<AccountCommand>(AccountCommand.Rename("Андрей", "Иванов")), leaving.commands)
        assertTrue(leaving.news.isEmpty())
        val shown = mapper.map(edited)
        assertEquals("andre", shown.username)
        assertEquals("a@example.com", shown.email)
    }

    @Test
    fun `a failed save keeps the typed name and the next leave is not blocked`() {
        val saving = update.update(loaded.on(AccountEvent.Ui.FirstNameChanged("Андрюша")), AccountEvent.Ui.BackRequested)
        val failed = requireNotNull(saving.state)
            .on(AccountEvent.Internal.SaveFailed(DomainError.NetworkUnavailable("нет связи")))

        assertEquals("Андрюша", failed.firstName)
        assertEquals(listOf<AccountNews>(AccountNews.Leave), update.update(failed, AccountEvent.Ui.BackRequested).news)
    }

    @Test
    fun `a fresh answer does not overwrite what is being typed`() {
        val typing = loaded.on(AccountEvent.Ui.FirstNameChanged("Андрю"))

        val refreshed = typing.on(AccountEvent.Internal.Loaded(account.copy(lastName = "Сидоров")))

        assertEquals("Андрю", refreshed.firstName)
        assertEquals("Петров", refreshed.lastName)
        val unavailable = refreshed.on(AccountEvent.Internal.LoadFailed(RuntimeException()))
        assertIs<AccountState.Content.Ready>(unavailable.content)
    }

    @Test
    fun `the saved sign-in is shown first and a rename updates the public name`() = runTest {
        val social = FakeSocialRepository()
        val handler = AccountCommandsFlowHandler(
            object : AccountRepository {
                override fun saved(): AccountInfo = account
                override suspend fun load(): Result<AccountInfo> = Result.failure(RuntimeException("offline"))
                override suspend fun rename(firstName: String, lastName: String): Result<AccountInfo> =
                    Result.success(account.copy(firstName = firstName, lastName = lastName))
            },
            social,
        )

        val opened = handler.handle(flowOf<AccountCommand>(AccountCommand.Load)).toList()
        assertEquals(AccountEvent.Internal.Loaded(account), opened.first())
        assertIs<AccountEvent.Internal.LoadFailed>(opened.last())

        val renamed = handler.handle(flowOf<AccountCommand>(AccountCommand.Rename("Пётр", "Первый"))).toList().single()
        assertEquals("Пётр Первый", assertIs<AccountEvent.Internal.Saved>(renamed).account.fullName)
    }
}
