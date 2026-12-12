package dev.andre.nutritionist.domain.model

import kotlin.jvm.JvmInline
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Реестр строго типизированных идентификаторов (Value Classes).
 * Запрещено использовать сырые String/Int в роли ID.
 */
@JvmInline
value class UserId(val raw: String)

@JvmInline
value class RecipeId(val raw: String) {
    companion object {
        /** Идентификатор выбирает устройство: рецепт создаётся без сети и не переименовывается сервером. */
        @OptIn(ExperimentalUuidApi::class)
        fun generate(): RecipeId = RecipeId(Uuid.random().toString())
    }
}

@JvmInline
value class DiaryEntryId(val raw: String)

@JvmInline
value class MealRecordId(val raw: String) {
    companion object {
        @OptIn(ExperimentalUuidApi::class)
        fun generate(): MealRecordId = MealRecordId(Uuid.random().toString())
    }
}

@JvmInline
value class ProductId(val raw: String) {
    companion object {
        /** Идентификатор выбирает устройство: карточка создаётся без сети и не переименовывается сервером. */
        @OptIn(ExperimentalUuidApi::class)
        fun generate(): ProductId = ProductId(Uuid.random().toString())
    }
}

@JvmInline
value class RegionId(val raw: String)

@JvmInline
value class PlanId(val raw: String)

@JvmInline
value class FoodItemId(val raw: String)

@JvmInline
value class ProfileId(val raw: String)

@JvmInline
value class ImageId(val raw: String)

@JvmInline
value class RecipeIngredientId(val raw: String)

@JvmInline
value class MealPlanTemplateId(val raw: String)

@JvmInline
value class MealPlanItemId(val raw: String)

@JvmInline
value class CoachLinkId(val raw: String)

@JvmInline
value class AccessGrantId(val raw: String)

@JvmInline
value class PlanAssignmentId(val raw: String)

@JvmInline
value class IdempotencyKey(val raw: String) {
    companion object {
        @OptIn(ExperimentalUuidApi::class)
        fun generate(): IdempotencyKey = IdempotencyKey(Uuid.random().toString())
    }
}

@JvmInline
value class AccessToken(val raw: String)

@JvmInline
value class RefreshToken(val raw: String)

@JvmInline
value class IdToken(val raw: String)

@JvmInline
value class CoachingEventId(val raw: String)

@JvmInline
value class ExerciseRecordId(val raw: String) {
    companion object {
        @OptIn(ExperimentalUuidApi::class)
        fun generate(): ExerciseRecordId = ExerciseRecordId(Uuid.random().toString())
    }
}

@JvmInline
value class ExerciseCardId(val raw: String) {
    companion object {
        @OptIn(ExperimentalUuidApi::class)
        fun generate(): ExerciseCardId = ExerciseCardId(Uuid.random().toString())
    }
}
