package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.remote.PaymentRemoteDataSource
import dev.andre.nutritionist.domain.model.CoachSubscription
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PaymentReceipt
import dev.andre.nutritionist.domain.model.PaymentSettings
import dev.andre.nutritionist.domain.model.PlanPurchase
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.PaymentRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Оплата идёт только через сервер. Последние известные настройки и подписки запоминаются, чтобы без сети
 * экран показывал прежний статус, а не ошибку вместо содержимого.
 */
class PaymentRepositoryImpl(
    private val remote: PaymentRemoteDataSource,
) : PaymentRepository {
    private val lock = Mutex()

    // mutable by design: кэш в памяти на время жизни процесса, доступ под [lock]
    private var lastSettings: PaymentSettings? = null
    private val lastSubscriptions = mutableMapOf<UserId, CoachSubscription>()

    override suspend fun settings(): Result<PaymentSettings> =
        remote.settings()
            .onSuccess { lock.withLock { lastSettings = it } }
            .recoverCatching { failure -> lock.withLock { lastSettings } ?: throw failure }

    override suspend fun buyPlan(
        planId: MealPlanTemplateId,
        receipt: PaymentReceipt,
        key: IdempotencyKey,
    ): Result<PlanPurchase> = remote.buyPlan(planId, receipt, key)

    override suspend fun subscription(coachId: UserId): Result<CoachSubscription> =
        remember(coachId, remote.subscription(coachId))
            .recoverCatching { failure -> lock.withLock { lastSubscriptions[coachId] } ?: throw failure }

    override suspend fun subscribe(
        coachId: UserId,
        receipt: PaymentReceipt,
        key: IdempotencyKey,
    ): Result<CoachSubscription> = remember(coachId, remote.subscribe(coachId, receipt, key))

    override suspend fun setAutoRenew(coachId: UserId, autoRenew: Boolean): Result<CoachSubscription> =
        remember(coachId, remote.setAutoRenew(coachId, autoRenew))

    private suspend fun remember(coachId: UserId, result: Result<CoachSubscription>): Result<CoachSubscription> {
        result.getOrNull()?.let { subscription -> lock.withLock { lastSubscriptions[coachId] = subscription } }
        return result
    }
}
