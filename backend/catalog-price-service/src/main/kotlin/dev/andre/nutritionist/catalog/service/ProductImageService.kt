package dev.andre.nutritionist.catalog.service

import dev.andre.nutritionist.catalog.persistence.entity.ProductEntity
import dev.andre.nutritionist.catalog.persistence.entity.ProductImageEntity
import dev.andre.nutritionist.catalog.persistence.repository.ProductImageJpaRepository
import dev.andre.nutritionist.catalog.persistence.repository.ProductJpaRepository
import dev.andre.nutritionist.media.SanitizedImage
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class ProductImageService(
    private val products: ProductJpaRepository,
    private val images: ProductImageJpaRepository,
    private val catalogService: CatalogService,
) {
    /** @param image null удаляет фото. */
    @Transactional
    fun setImage(
        productId: UUID,
        image: SanitizedImage?,
        callerUserId: String,
        isAdmin: Boolean,
    ): ProductEntity {
        val product = catalogService.getProductWithPrices(productId)
        if (!isAdmin && product.authorId != callerUserId) {
            throw SecurityException("Only the product author or admin can change the photo of $productId")
        }
        // Новое или удалённое фото — тоже изменение карточки: она снимается с публикации.
        if (!isAdmin && product.visibility == "PUBLIC" && product.imageId != image?.id) {
            product.visibility = "PRIVATE"
        }
        if (image == null) {
            images.findById(productId).ifPresent { images.delete(it) }
            product.imageId = null
        } else if (product.imageId != image.id) {
            val stored = images.findById(productId).orElse(null)
            if (stored == null) {
                images.save(ProductImageEntity(productId = productId, content = image.content))
            } else {
                stored.content = image.content
                stored.updatedAt = Instant.now()
            }
            product.imageId = image.id
        }
        products.saveAndFlush(product)
        return product
    }

    /** Фото личного продукта отдаётся только его автору; иначе считается, что фото нет. */
    @Transactional(readOnly = true)
    fun getContent(
        imageId: UUID,
        callerUserId: String?,
        isAdmin: Boolean,
    ): ByteArray {
        val readable =
            products.findByImageId(imageId).firstOrNull { product ->
                isAdmin ||
                    product.visibility != "PRIVATE" ||
                    (callerUserId != null && product.authorId == callerUserId)
            } ?: throw NoSuchElementException("Image $imageId not found")
        return images
            .findById(readable.id)
            .orElseThrow { NoSuchElementException("Image $imageId not found") }
            .content
    }
}
