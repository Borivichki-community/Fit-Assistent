package dev.andre.nutritionist.catalog.service

import dev.andre.nutritionist.catalog.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.catalog.persistence.entity.ProductEntity
import dev.andre.nutritionist.media.ImageSanitizer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.util.UUID
import javax.imageio.ImageIO

class ProductOwnershipIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var catalog: CatalogService

    @Autowired
    private lateinit var images: ProductImageService

    private fun save(
        id: UUID?,
        author: String,
        name: String = "Йогурт",
        calories: String = "65.00",
        visibility: String = "PRIVATE",
        originId: UUID? = null,
        price: String? = null,
    ): ProductEntity =
        catalog.createUserProduct(
            authorId = author,
            name = name,
            barcode = null,
            category = "DAIRY",
            caloriesPer100g = BigDecimal(calories),
            proteinsPer100g = BigDecimal("4.00"),
            fatsPer100g = BigDecimal("1.00"),
            carbsPer100g = BigDecimal("10.00"),
            visibility = visibility,
            description = null,
            manufacturer = null,
            country = null,
            shelfLife = null,
            storageConditions = null,
            price = price?.let(::BigDecimal),
            currency = "RUB",
            unit = "100G",
            regionId = null,
            productId = id,
            originId = originId,
        )

    @Test
    fun `identifier chosen by the device is kept and a repeat does not create a second card`() {
        val id = UUID.randomUUID()

        val created = save(id, "owner")
        val repeated = save(id, "owner", name = "Йогурт греческий")

        assertEquals(id, created.id)
        assertEquals(id, repeated.id)
        assertEquals("Йогурт греческий", catalog.getProductWithPrices(id).name)
        assertThrows(SecurityException::class.java) { save(id, "stranger") }
    }

    @Test
    fun `copy keeps the link to the original and its photo`() {
        val original = save(UUID.randomUUID(), "author", visibility = "PUBLIC")
        val photo = ImageSanitizer.sanitize(picture())
        images.setImage(original.id, photo, "author", isAdmin = true)

        val copy = save(UUID.randomUUID(), "reader", originId = original.id)

        assertEquals(original.id, copy.originProductId)
        assertEquals(photo.id, copy.imageId)
        assertArrayEquals(photo.content, images.getContent(photo.id, "reader", isAdmin = false))
        // Закрытый чужой оригинал ссылки не получает.
        val hidden = save(UUID.randomUUID(), "author")
        assertNull(save(UUID.randomUUID(), "reader", originId = hidden.id).originProductId)
    }

    @Test
    fun `author's change takes a published card back and an unchanged save does not`() {
        val id = UUID.randomUUID()
        val author = "publisher-${id.toString().take(8)}"
        save(id, author, price = "50.00")
        catalog.publishUserProduct(id, author, isAdmin = false, visibility = "PUBLIC")

        assertEquals("PUBLIC", save(id, author, price = "50.00").visibility)
        assertEquals("PRIVATE", save(id, author, calories = "70.00", price = "50.00").visibility)

        catalog.publishUserProduct(id, author, isAdmin = false, visibility = "PUBLIC")
        assertEquals("PRIVATE", save(id, author, calories = "70.00", price = "55.00").visibility)

        catalog.publishUserProduct(id, author, isAdmin = false, visibility = "PUBLIC")
        images.setImage(id, ImageSanitizer.sanitize(picture()), author, isAdmin = false)
        assertEquals("PRIVATE", catalog.getProductWithPrices(id).visibility)
    }

    private fun picture(): ByteArray {
        val bytes = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", bytes)
        return bytes.toByteArray()
    }
}
