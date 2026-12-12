package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.CardMarkOutbox
import dev.andre.nutritionist.data.local.MarkedCardType
import dev.andre.nutritionist.data.local.PendingCardMark
import dev.andre.nutritionist.data.remote.grpc.CardMarkGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.repository.CardMarkKind
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

class CardMarkRepositoryImpl(
    private val outbox: CardMarkOutbox,
    private val client: CardMarkGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
    private val syncScheduler: SyncScheduler? = null,
) : CardMarkRepository {

    override suspend fun mark(card: CardLink, kind: CardMarkKind, active: Boolean) {
        if (!card.isOnServer) return
        val type = when (card) {
            is CardLink.OfProduct -> MarkedCardType.PRODUCT
            is CardLink.OfRecipe -> MarkedCardType.RECIPE
            is CardLink.OfPlan -> MarkedCardType.MEAL_PLAN
            is CardLink.OfProfile -> return
            // Отметки упражнений отправляет репозиторий карточек упражнений.
            is CardLink.OfExercise -> return
        }
        withContext(dispatchers.io) { outbox.save(PendingCardMark(type, card.rawId, kind, active)) }
        syncScheduler?.scheduleDiarySync()
    }

    override suspend fun syncPending(): Result<Unit> = withContext(dispatchers.io) {
        for (mark in outbox.list()) {
            try {
                client.send(mark)
                outbox.remove(mark)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Удалённая, скрытая или отвергнутая карточка не станет доступной при повторе.
                if (failure is DomainError.NotFound || failure is DomainError.Forbidden ||
                    failure is DomainError.ValidationError
                ) {
                    outbox.remove(mark)
                } else {
                    return@withContext Result.failure(failure)
                }
            }
        }
        Result.success(Unit)
    }
}
