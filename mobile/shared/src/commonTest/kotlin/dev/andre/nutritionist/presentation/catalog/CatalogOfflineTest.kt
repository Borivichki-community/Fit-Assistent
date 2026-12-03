package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Приложение работает прежде всего без сети: вместо ошибки поиска показано сохранённое. */
class CatalogOfflineTest {

    private val update = CatalogUpdate()
    private val mapper = CatalogUiStateMapper()
    private val saved = Product(
        id = ProductId("saved"),
        name = "Творог с устройства",
        category = "DAIRY",
        nutritionPer100g = NutritionFacts(120.0, 18.0, 5.0, 3.0),
    )

    private fun reduce(state: CatalogState, event: CatalogEvent): CatalogState =
        update.update(state, event).state ?: state

    @Test
    fun `without network saved items replace the search error and open for viewing only`() {
        val loaded = reduce(CatalogState(), CatalogEvent.Internal.DeviceItemsUpdated(listOf(saved), emptyList()))

        val offline = reduce(loaded, CatalogEvent.Internal.OnlineLoadFailed(DomainError.NetworkUnavailable("offline")))
        val ui = mapper.map(offline)

        assertEquals(CatalogUiState.Content.Success, ui.content)
        assertEquals(listOf("saved"), ui.items.map { it.id })
        assertNotNull(ui.offlineNotice)
        val click = update.update(offline, CatalogEvent.Ui.ItemClicked("saved", CatalogItemKind.PRODUCT))
        val opened = click.news.single() as CatalogNews.NavigateToProductDetail
        // Правка из поиска без связи не предлагается: изменять свои карточки можно из «Избранного».
        assertFalse(opened.isEditable)
    }

    @Test
    fun `with nothing saved the offline hint stays`() {
        val offline = reduce(
            CatalogState(),
            CatalogEvent.Internal.OnlineLoadFailed(DomainError.NetworkUnavailable("offline")),
        )
        val ui = mapper.map(offline)

        assertEquals(CatalogUiState.Content.Offline, ui.content)
        assertNull(ui.offlineNotice)
    }
}
