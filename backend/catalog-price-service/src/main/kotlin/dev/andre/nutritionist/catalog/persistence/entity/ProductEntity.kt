package dev.andre.nutritionist.catalog.persistence.entity

import jakarta.persistence.CascadeType
import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.NamedAttributeNode
import jakarta.persistence.NamedEntityGraph
import jakarta.persistence.NamedSubgraph
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import jakarta.persistence.Version
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "products")
@NamedEntityGraph(
    name = "Product.withPricesAndRegions",
    attributeNodes = [
        NamedAttributeNode(value = "prices", subgraph = "prices-subgraph"),
    ],
    subgraphs = [
        NamedSubgraph(name = "prices-subgraph", attributeNodes = [NamedAttributeNode("region")]),
    ],
)
class ProductEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID = UUID.randomUUID(),
    @Column(name = "name", nullable = false, length = 255)
    var name: String, // mutable by design: JPA managed entity
    @Column(name = "barcode", length = 64, unique = true)
    var barcode: String? = null, // mutable by design: JPA managed entity
    @Column(name = "category", nullable = false, length = 64)
    var category: String = "OTHER", // mutable by design: JPA managed entity
    @Column(name = "calories_per_100g", nullable = false, precision = 6, scale = 2)
    var caloriesPer100g: BigDecimal, // mutable by design: JPA managed entity
    @Column(name = "proteins_per_100g", nullable = false, precision = 6, scale = 2)
    var proteinsPer100g: BigDecimal, // mutable by design: JPA managed entity
    @Column(name = "fats_per_100g", nullable = false, precision = 6, scale = 2)
    var fatsPer100g: BigDecimal, // mutable by design: JPA managed entity
    @Column(name = "carbs_per_100g", nullable = false, precision = 6, scale = 2)
    var carbsPer100g: BigDecimal, // mutable by design: JPA managed entity
    @Version
    @Column(name = "version", nullable = false)
    var version: Long = 0L, // mutable by design: JPA managed entity
    @Column(name = "author_id", length = 64)
    var authorId: String? = null, // mutable by design: JPA managed entity
    @Column(name = "visibility", nullable = false, length = 32)
    var visibility: String = "PUBLIC", // mutable by design: JPA managed entity
    @Column(name = "description", columnDefinition = "TEXT")
    var description: String? = null, // mutable by design: JPA managed entity
    @Column(name = "manufacturer", length = 255)
    var manufacturer: String? = null, // mutable by design: JPA managed entity
    @Column(name = "country", length = 128)
    var country: String? = null, // mutable by design: JPA managed entity
    @Column(name = "shelf_life", length = 128)
    var shelfLife: String? = null, // mutable by design: JPA managed entity
    @Column(name = "storage_conditions", length = 255)
    var storageConditions: String? = null, // mutable by design: JPA managed entity
    @Column(name = "piece_weight_grams", precision = 7, scale = 2)
    var pieceWeightGrams: BigDecimal? = null, // mutable by design: JPA managed entity
    @Column(name = "is_verified", nullable = false)
    var isVerified: Boolean = false, // mutable by design: JPA managed entity
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "image_id")
    var imageId: UUID? = null, // mutable by design: JPA managed entity
    @Column(name = "published_at")
    var publishedAt: Instant? = null, // mutable by design: JPA managed entity
    @Column(name = "origin_product_id", updatable = false)
    val originProductId: UUID? = null,
    // Счётчики меняет только CardMarkService: сохранение карточки не должно затирать их старым значением.
    @Column(name = "likes_count", nullable = false, insertable = false, updatable = false)
    val likesCount: Int = 0,
    @Column(name = "copies_count", nullable = false, insertable = false, updatable = false)
    val copiesCount: Int = 0,
    @org.hibernate.annotations.BatchSize(size = 50)
    @OneToMany(
        mappedBy = "product",
        fetch = FetchType.LAZY,
        cascade = [CascadeType.ALL],
        orphanRemoval = true,
    )
    val prices: MutableList<RegionalPriceEntity> = mutableListOf(),
    // Вставка коллекции при merge новой карточки не должна повышать её версию.
    @org.hibernate.annotations.OptimisticLock(excluded = true)
    @org.hibernate.annotations.BatchSize(size = 100)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "product_tags", joinColumns = [JoinColumn(name = "product_id")])
    @Column(name = "tag", nullable = false, length = 32)
    val tags: MutableSet<String> = mutableSetOf(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProductEntity) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
