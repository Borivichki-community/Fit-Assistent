package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.profile.v1.LegalRequest
import com.budgetntr.proto.recipe.v1.SetUserBlockedRequest
import dev.andre.nutritionist.data.remote.grpc.SafetyGrpcServiceClient
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SafetyRepository
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

private const val SEPARATOR = '|'

class SafetyRepositoryImpl(
    private val client: SafetyGrpcServiceClient,
    private val settings: AppSettingsRepository,
    private val userIdProvider: UserIdProvider,
    private val dispatchers: CoroutineDispatchers,
) : SafetyRepository {

    override suspend fun isLegalAccepted(version: String): Result<Boolean> =
        call { client.getLegalStatus(LegalRequest(version)).accepted }

    override suspend fun acceptLegal(version: String): Result<Unit> = call { client.acceptLegal(LegalRequest(version)) }
        .map { }

    override fun savedBlockedUsers(): Set<UserId> {
        val owner = userIdProvider.getUserId() ?: return emptySet()
        val prefix = "${owner.raw}$SEPARATOR"
        return settings.settings.value.blockedUsers
            .filter { it.startsWith(prefix) }
            .map { UserId(it.removePrefix(prefix)) }
            .toSet()
    }

    override suspend fun loadBlockedUsers(): Result<Set<UserId>> = remember { client.listBlockedUsers().userIds }

    override suspend fun setUserBlocked(userId: UserId, blocked: Boolean): Result<Set<UserId>> =
        remember { client.setUserBlocked(SetUserBlockedRequest(userId.raw, blocked)).userIds }

    /** Ответ сервера — весь список: он и заменяет сохранённый для вошедшего пользователя. */
    private suspend fun remember(request: suspend () -> List<String>): Result<Set<UserId>> {
        val owner = userIdProvider.getUserId() ?: return Result.failure(IllegalStateException("Нужен вход в аккаунт"))
        return call(request).map { ids ->
            val prefix = "${owner.raw}$SEPARATOR"
            settings.update { current ->
                current.copy(
                    blockedUsers = current.blockedUsers.filterNot { it.startsWith(prefix) }.toSet() +
                        ids.map { prefix + it },
                )
            }
            ids.map(::UserId).toSet()
        }
    }

    private suspend fun <T> call(block: suspend () -> T): Result<T> = withContext(dispatchers.io) {
        runCatching { block() }.onFailure { if (it is CancellationException) throw it }
    }
}
