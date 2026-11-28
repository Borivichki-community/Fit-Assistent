package dev.andre.nutritionist.diary.persistence.entity

import dev.andre.nutritionist.diary.domain.model.DiaryEntryId
import dev.andre.nutritionist.diary.domain.model.EntrySourceType
import dev.andre.nutritionist.diary.domain.model.FoodItemId
import dev.andre.nutritionist.diary.domain.model.IdempotencyKey
import dev.andre.nutritionist.diary.domain.model.MealType
import dev.andre.nutritionist.diary.domain.model.UserId
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Entity
@Table(
    name = "diary_entries",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uq_diary_request",
            columnNames = ["user_id", "idempotency_key"],
        ),
    ],
)
class DiaryEntryEntity(
    @field:Id
    @field:Column(name = "id", nullable = false)
    val id: DiaryEntryId,
    @field:Column(name = "user_id", nullable = false, length = 64)
    val userId: UserId,
    @field:Column(name = "idempotency_key", nullable = false, length = 64)
    val idempotencyKey: IdempotencyKey,
    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "source_type", nullable = false, length = 32)
    var sourceType: EntrySourceType = EntrySourceType.PRODUCT, // mutable by design: JPA managed entity
    @field:Column(name = "source_id")
    var sourceId: UUID? = null, // mutable by design: JPA managed entity
    @field:Column(name = "name_snapshot", nullable = false, length = 255)
    var nameSnapshot: String, // mutable by design: JPA managed entity
    @field:Column(name = "weight_grams", nullable = false, precision = 10, scale = 3)
    var weightGrams: BigDecimal, // mutable by design: JPA managed entity
    @field:Column(name = "calories", nullable = false, precision = 7, scale = 2)
    var calories: BigDecimal, // mutable by design: JPA managed entity
    @field:Column(name = "proteins", nullable = false, precision = 6, scale = 2)
    var proteins: BigDecimal, // mutable by design: JPA managed entity
    @field:Column(name = "fats", nullable = false, precision = 6, scale = 2)
    var fats: BigDecimal, // mutable by design: JPA managed entity
    @field:Column(name = "carbs", nullable = false, precision = 6, scale = 2)
    var carbs: BigDecimal, // mutable by design: JPA managed entity
    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "meal_type", nullable = false, length = 20)
    var mealType: MealType, // mutable by design: JPA managed entity
    @field:Column(name = "recorded_at", nullable = false)
    var recordedAt: Instant, // mutable by design: JPA managed entity
    @field:Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    val createdAt: Instant? = null,
    @field:Column(name = "price", precision = 10, scale = 2)
    var price: BigDecimal? = null, // mutable by design: JPA managed entity
    @field:Column(name = "unit_price_minor")
    var unitPriceMinor: Long? = null, // mutable by design: JPA managed entity
    @field:Column(name = "price_basis_milligrams")
    var priceBasisMilligrams: Long? = null, // mutable by design: JPA managed entity
    @field:Column(name = "food_item_id")
    var foodItemId: UUID? = null, // mutable by design: JPA managed entity
    @field:Column(name = "food_name")
    var foodName: String? = null, // mutable by design: JPA managed entity
    @field:Column(name = "quantity_grams", precision = 10, scale = 3)
    var quantityGrams: BigDecimal? = null, // mutable by design: JPA managed entity
) {
    constructor(
        id: DiaryEntryId,
        userId: UserId,
        idempotencyKey: IdempotencyKey,
        foodItemId: FoodItemId,
        foodName: String,
        quantityGrams: BigDecimal,
        calories: BigDecimal,
        proteins: BigDecimal,
        fats: BigDecimal,
        carbs: BigDecimal,
        mealType: MealType,
        recordedAt: Instant,
        createdAt: Instant? = null,
        price: BigDecimal? = null,
        unitPriceMinor: Long? = null,
        priceBasisMilligrams: Long? = null,
    ) : this(
        id = id,
        userId = userId,
        idempotencyKey = idempotencyKey,
        sourceType = EntrySourceType.PRODUCT,
        sourceId = foodItemId.raw,
        nameSnapshot = foodName,
        weightGrams = quantityGrams,
        calories = calories,
        proteins = proteins,
        fats = fats,
        carbs = carbs,
        mealType = mealType,
        recordedAt = recordedAt,
        createdAt = createdAt,
        price = price,
        unitPriceMinor = unitPriceMinor,
        priceBasisMilligrams = priceBasisMilligrams,
        foodItemId = foodItemId.raw,
        foodName = foodName,
        quantityGrams = quantityGrams,
    )
}
