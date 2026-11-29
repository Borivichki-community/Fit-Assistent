package dev.andre.nutritionist.catalog.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Фото хранится отдельно, чтобы поиск карточек не читал содержимое. */
@Entity
@Table(name = "product_images")
class ProductImageEntity(
    @Id
    @Column(name = "product_id", nullable = false)
    val productId: UUID,
    @Column(name = "content", nullable = false)
    var content: ByteArray, // mutable by design: JPA managed entity
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(), // mutable by design: JPA managed entity
)
