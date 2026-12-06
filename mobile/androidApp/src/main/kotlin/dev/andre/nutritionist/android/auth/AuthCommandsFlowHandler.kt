package dev.andre.nutritionist.android.auth

import android.util.Log

import dev.andre.nutritionist.android.navigation.resolvePostAuthDestination
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.repository.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthorizationException


class AuthCommandsFlowHandler(
    private val authRepository: AuthRepository,
    private val authIntentProvider: AuthIntentProvider,
    private val dispatchers: CoroutineDispatchers,
    private val profileRepository: ProfileRepository? = null,
) : CommandsFlowHandler<AuthCommand, AuthEvent> {

    override fun handle(commands: Flow<AuthCommand>): Flow<AuthEvent> = flow {
        commands.collect { command ->
            when (command) {
                is AuthCommand.LaunchAuthTab -> {
                    val event = withContext(dispatchers.io) {
                        runCatching {
                            authIntentProvider.createAuthIntent(
                                idpHint = command.idpHint,
                                prompt = command.prompt,
                            )
                        }
                            .fold(
                                onSuccess = { AuthEvent.Internal.AuthIntentPrepared(it) },
                                onFailure = { AuthEvent.Internal.AuthFailed(it) },
                            )
                    }
                    emit(event)
                }
                is AuthCommand.ProcessAuthResponse -> {
                    val event = withContext(dispatchers.io) {
                        authRepository.processAuthResponse(command.intent)
                            .fold(
                                onSuccess = { AuthEvent.Internal.AuthSuccess },
                                onFailure = { error ->
                                    val isUserCanceled = error is AuthorizationException &&
                                        error.type == AuthorizationException.TYPE_GENERAL_ERROR &&
                                        error.code == AuthorizationException.GeneralErrors.USER_CANCELED_AUTH_FLOW.code
                                    // Ответ от прежней попытки, когда её заменила новая, - не ошибка для человека.
                                    if (isUserCanceled || error is StaleAuthorizationResponse) {
                                        AuthEvent.Ui.AuthCancelled
                                    } else {
                                        AuthEvent.Internal.AuthFailed(error)
                                    }
                                },
                            )
                    }
                    emit(event)
                }
                AuthCommand.CheckProfile -> {
                    val event = withContext(dispatchers.io) {
                        runCatching {
                            resolvePostAuthDestination(
                                userId = authRepository.getUserId(),
                                role = authRepository.getUserRole(),
                                profiles = checkNotNull(profileRepository),
                            )
                        }.fold(
                            onSuccess = { AuthEvent.Internal.ProfileChecked(it) },
                            onFailure = { error ->
                                if (error is CancellationException) throw error
                                Log.w("FitAppPostAuth", "Profile check failed", error)
                                AuthEvent.Internal.AuthFailed(error)
                            },
                        )
                    }
                    emit(event)
                }
                is AuthCommand.Logout -> {
                    val event = withContext(dispatchers.io) {
                        authRepository.logout()
                            .fold(
                                onSuccess = { AuthEvent.Internal.LoggedOut },
                                onFailure = { AuthEvent.Internal.AuthFailed(it) },
                            )
                    }
                    emit(event)
                }
            }
        }
    }
}
