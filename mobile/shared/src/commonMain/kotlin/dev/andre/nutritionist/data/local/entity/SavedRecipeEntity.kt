package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(tableName = "saved_recipes", primaryKeys = ["owner_id", "id"])
data class SavedRecipeEntity(
    val id: String,
    @ColumnInfo(name = "plan_id") val planId: String? = null,
    val title: String,
    @ColumnInfo(name = "meal_type") val mealType: String,
    val calories: Double,
    val proteins: Double,
    val fats: Double,
    val carbs: Double,
    @ColumnInfo(name = "cost_minor") val costMinor: Long,
    @ColumnInfo(name = "ingredients_json") val ingredientsJson: String,
    val instructions: String,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    @ColumnInfo(name = "author_type", defaultValue = "'USER'") val authorType: String = "USER",
    @ColumnInfo(name = "author_id") val authorId: String? = null,
    @ColumnInfo(name = "origin_recipe_id") val originRecipeId: String? = null,
    val description: String? = null,
    @ColumnInfo(name = "visibility", defaultValue = "'PRIVATE'") val visibility: String = "PRIVATE",
    @ColumnInfo(name = "servings_count", defaultValue = "1") val servingsCount: Int = 1,
    @ColumnInfo(name = "total_weight_grams", defaultValue = "0.0") val totalWeightGrams: Double = 0.0,
    @ColumnInfo(name = "cooking_time_minutes", defaultValue = "0") val cookingTimeMinutes: Int = 0,
    @ColumnInfo(name = "version", defaultValue = "0") val version: Long = 0L,
    @ColumnInfo(name = "tags", defaultValue = "''") val tags: String = "",
    @ColumnInfo(name = "image_id") val imageId: String? = null,
    /** Чей это список: на одном телефоне может быть несколько аккаунтов. */
    @ColumnInfo(name = "owner_id", defaultValue = "''") val ownerId: String = "",
)
