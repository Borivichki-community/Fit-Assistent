package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.presentation.catalog.CatalogEvent
import dev.andre.nutritionist.presentation.catalog.CatalogState
import dev.andre.nutritionist.presentation.catalog.CatalogUpdate
import kotlin.test.Test
import kotlin.test.assertEquals

class ErrorMessageFormatterTest {

    @Test
    fun `own Russian messages are kept and library ones are replaced`() {
        fun text(error: Throwable) = ErrorMessageFormatter.format(error, "Не вышло")

        assertEquals("Продукт не найден", text(NoSuchElementException(" Продукт не найден ")))
        assertEquals("«Каша» уже в плане", text(IllegalStateException("«Каша» уже в плане")))
        assertEquals("Не вышло", text(RuntimeException("UNAVAILABLE: End of stream or IOException")))
        assertEquals("Слишком длинное", text(DomainError.ValidationError("name", "Слишком длинное")))
        assertEquals("Не вышло", text(DomainError.ValidationError("name", "must not be blank")))
        assertEquals("За сутки не больше 20", text(RuntimeException("RESOURCE_EXHAUSTED: За сутки не больше 20")))
        assertEquals("Не вышло", text(RuntimeException()))
        assertEquals(ErrorMessageFormatter.OFFLINE, text(DomainError.NetworkUnavailable("timeout")))
    }

    @Test
    fun `catalog hides the transport error when the server does not answer`() {
        val failed = CatalogUpdate().update(
            CatalogState(),
            CatalogEvent.Internal.OnlineLoadFailed(RuntimeException("UNAVAILABLE: End of stream or IOException")),
        )

        assertEquals(
            CatalogState.Content.Error(
                "Не удалось загрузить каталог. Сохранённые блюда открываются во вкладке «Избранное»",
            ),
            failed.state?.content,
        )
    }
}
