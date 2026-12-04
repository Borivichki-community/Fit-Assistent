package dev.andre.nutritionist.fake

import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SafetyRepository

class FakeSafetyRepository : SafetyRepository {
    val accepted = mutableSetOf<String>()
    val blocked = mutableSetOf<UserId>()
    var isOffline = false

    override suspend fun isLegalAccepted(version: String): Result<Boolean> = online { version in accepted }

    override suspend fun acceptLegal(version: String): Result<Unit> = online {
        accepted.add(version)
        Unit
    }

    override fun savedBlockedUsers(): Set<UserId> = blocked.toSet()

    override suspend fun loadBlockedUsers(): Result<Set<UserId>> = online { blocked.toSet() }

    override suspend fun setUserBlocked(userId: UserId, blocked: Boolean): Result<Set<UserId>> = online {
        if (blocked) this.blocked.add(userId) else this.blocked.remove(userId)
        this.blocked.toSet()
    }

    private fun <T> online(block: () -> T): Result<T> =
        if (isOffline) Result.failure(IllegalStateException("Нет связи")) else Result.success(block())
}
