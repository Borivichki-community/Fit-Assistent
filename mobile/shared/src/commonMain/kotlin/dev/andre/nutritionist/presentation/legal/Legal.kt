package dev.andre.nutritionist.presentation.legal

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.LegalDocuments
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SafetyRepository
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Отметки согласия: на экране регистрации и в окне после входа, если согласия ещё нет. */
data class LegalState(
    val userId: UserId? = null,
    /** Вошедший пользователь ещё не принял действующую редакцию: приложение дальше не пускает. */
    val isRequired: Boolean = false,
    val isAdult: Boolean = false,
    val acceptsTerms: Boolean = false,
    val givesConsent: Boolean = false,
) {
    val isComplete: Boolean get() = isAdult && acceptsTerms && givesConsent
}

sealed interface LegalEvent {
    sealed interface Ui : LegalEvent {
        data class SessionOpened(val userId: UserId) : Ui
        data object SessionClosed : Ui
        data class AdultChanged(val checked: Boolean) : Ui
        data class TermsChanged(val checked: Boolean) : Ui
        data class ConsentChanged(val checked: Boolean) : Ui

        /** Кнопка окна после входа. */
        data object AcceptClicked : Ui

        /** Отметки поставлены на экране регистрации, аккаунта ещё нет. */
        data object SignUpAccepted : Ui

        /** Входят в существующий аккаунт: отметки прошлой регистрации к нему не относятся. */
        data object SignInStarted : Ui
    }

    sealed interface Internal : LegalEvent {
        data class Checked(val userId: UserId, val isRequired: Boolean) : Internal
    }
}

sealed interface LegalCommand {
    data class Check(val userId: UserId) : LegalCommand
    data class Accept(val userId: UserId) : LegalCommand
    data object RememberSignUp : LegalCommand
    data object ForgetSignUp : LegalCommand
}

class LegalUpdate : DslUpdate<LegalState, LegalEvent, LegalCommand, Nothing>() {

    override fun NextBuilder<LegalState, LegalCommand, Nothing>.update(event: LegalEvent) {
        when (event) {
            is LegalEvent.Ui.SessionOpened -> if (event.userId != state.userId) {
                state { LegalState(userId = event.userId) }
                commands(LegalCommand.Check(event.userId))
            }
            LegalEvent.Ui.SessionClosed -> if (state.userId != null) state { LegalState() }
            is LegalEvent.Ui.AdultChanged -> state { copy(isAdult = event.checked) }
            is LegalEvent.Ui.TermsChanged -> state { copy(acceptsTerms = event.checked) }
            is LegalEvent.Ui.ConsentChanged -> state { copy(givesConsent = event.checked) }
            LegalEvent.Ui.AcceptClicked -> {
                val userId = state.userId ?: return
                if (!state.isRequired || !state.isComplete) return
                state { copy(isRequired = false) }
                commands(LegalCommand.Accept(userId))
            }
            LegalEvent.Ui.SignUpAccepted -> if (state.isComplete) commands(LegalCommand.RememberSignUp)
            LegalEvent.Ui.SignInStarted -> commands(LegalCommand.ForgetSignUp)
            is LegalEvent.Internal.Checked -> if (event.userId == state.userId) {
                state { copy(isRequired = event.isRequired) }
            }
        }
    }
}

/** Согласие, данное без связи, отправляется при следующем входе в приложение. */
class LegalCommandsFlowHandler(
    private val safety: SafetyRepository,
    private val settings: AppSettingsRepository,
) : CommandsFlowHandler<LegalCommand, LegalEvent> {

    override fun handle(commands: Flow<LegalCommand>): Flow<LegalEvent> = flow {
        commands.collect { command ->
            when (command) {
                is LegalCommand.Check -> emit(LegalEvent.Internal.Checked(command.userId, !isAccepted(command.userId)))
                is LegalCommand.Accept -> accept(command.userId)
                LegalCommand.RememberSignUp -> settings.update { it.copy(signUpLegal = LegalDocuments.VERSION) }
                LegalCommand.ForgetSignUp -> settings.update { it.copy(signUpLegal = null) }
            }
        }
    }

    private suspend fun isAccepted(userId: UserId): Boolean {
        val saved = settings.settings.value
        val version = LegalDocuments.VERSION
        return when {
            saved.acceptedLegal[userId.raw] == version -> true
            saved.pendingLegal[userId.raw] == version || saved.signUpLegal == version -> {
                accept(userId)
                true
            }
            safety.isLegalAccepted(version).getOrDefault(false) -> {
                markSent(userId)
                true
            }
            else -> false
        }
    }

    private suspend fun accept(userId: UserId) {
        settings.update {
            it.copy(pendingLegal = it.pendingLegal + (userId.raw to LegalDocuments.VERSION), signUpLegal = null)
        }
        if (safety.acceptLegal(LegalDocuments.VERSION).isSuccess) markSent(userId)
    }

    private suspend fun markSent(userId: UserId) {
        settings.update {
            it.copy(
                acceptedLegal = it.acceptedLegal + (userId.raw to LegalDocuments.VERSION),
                pendingLegal = it.pendingLegal - userId.raw,
            )
        }
    }
}

data class LegalUiState(
    val isRequired: Boolean = false,
    val isAdult: Boolean = false,
    val acceptsTerms: Boolean = false,
    val givesConsent: Boolean = false,
    val canAccept: Boolean = false,
) {
    /** Все три ответа даны: единая отметка в блоке согласия стоит. */
    val isComplete: Boolean get() = isAdult && acceptsTerms && givesConsent
}

class LegalUiStateMapper : UiStateMapper<LegalState, LegalUiState> {
    override fun map(state: LegalState): LegalUiState = LegalUiState(
        isRequired = state.isRequired,
        isAdult = state.isAdult,
        acceptsTerms = state.acceptsTerms,
        givesConsent = state.givesConsent,
        canAccept = state.isComplete,
    )
}
