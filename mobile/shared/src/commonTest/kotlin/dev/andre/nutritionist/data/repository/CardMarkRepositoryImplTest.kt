package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.CardMarkOutbox
import dev.andre.nutritionist.data.local.MarkedCardType
import dev.andre.nutritionist.data.local.PendingCardMark
import dev.andre.nutritionist.data.remote.grpc.CardMarkGrpcServiceClient
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.repository.CardMarkKind
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import dev.andre.nutritionist.presentation.formatters.PopularityFormatter
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CardMarkRepositoryImplTest {

    private val outbox = FakeOutbox()
    private val client = FakeClient()
    private val repository = CardMarkRepositoryImpl(outbox, client, TestCoroutineDispatchers())

    @Test
    fun `marks wait without network and the latest choice is sent`() = runTest {
        client.failure = DomainError.NetworkUnavailable("offline")
        val card = CardLink.OfRecipe(RecipeId("r1"))
        repository.mark(card, CardMarkKind.LIKE, active = true)
        repository.mark(card, CardMarkKind.LIKE, active = false)

        assertTrue(repository.syncPending().isFailure)
        assertEquals(1, outbox.list().size)

        client.failure = null
        assertTrue(repository.syncPending().isSuccess)
        assertEquals(
            listOf(PendingCardMark(MarkedCardType.RECIPE, "r1", CardMarkKind.LIKE, active = false)),
            client.sent,
        )
        assertTrue(outbox.list().isEmpty())
    }

    @Test
    fun `a card that is gone is forgotten and cards without a server are skipped`() = runTest {
        repository.mark(CardLink.OfPlan(MealPlanTemplateId("local-1")), CardMarkKind.COPY, active = true)
        assertTrue(outbox.list().isEmpty())

        repository.mark(CardLink.OfProduct(ProductId("p1")), CardMarkKind.COPY, active = true)
        client.failure = DomainError.NotFound(entity = "Product", id = "p1")

        assertTrue(repository.syncPending().isSuccess)
        assertTrue(outbox.list().isEmpty())
    }

    @Test
    fun `counts are shown only on published cards`() {
        assertEquals(listOf("♥ 3", "Копий: 1"), PopularityFormatter.labels(ContentVisibility.PUBLIC, 3, 1))
        assertEquals(emptyList(), PopularityFormatter.labels(ContentVisibility.PUBLIC, 0, 0))
        assertEquals(emptyList(), PopularityFormatter.labels(ContentVisibility.PRIVATE, 3, 1))
    }

    private class FakeOutbox : CardMarkOutbox {
        private val stored = mutableMapOf<Triple<MarkedCardType, String, CardMarkKind>, PendingCardMark>()
        override fun save(mark: PendingCardMark) {
            stored[Triple(mark.type, mark.cardId, mark.kind)] = mark
        }

        override fun list(): List<PendingCardMark> = stored.values.toList()

        override fun remove(mark: PendingCardMark) {
            val key = Triple(mark.type, mark.cardId, mark.kind)
            if (stored[key] == mark) stored.remove(key)
        }
    }

    private class FakeClient : CardMarkGrpcServiceClient {
        var failure: DomainError? = null
        val sent = mutableListOf<PendingCardMark>()
        override suspend fun send(mark: PendingCardMark) {
            failure?.let { throw it }
            sent.add(mark)
        }
    }
}
