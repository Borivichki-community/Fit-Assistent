package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.persistence.entity.RecipeEntity

/** Too many recipes were published by one author during the last day. */
class PublicationLimitException(
    message: String,
) : RuntimeException(message)

/**
 * What a user recipe must satisfy before other users can see it. The messages are shown to the author,
 * so they are written in the language of the application.
 */
object RecipePublicationRules {
    const val DAILY_LIMIT = 20

    /** How many recipes an author may keep published before the profile is trusted. */
    const val UNTRUSTED_LIMIT = 20

    private const val MIN_TITLE = 2
    private const val MAX_TITLE = 120
    private const val MAX_CALORIES = 900.0
    private const val MAX_GRAMS = 101.0

    private val invisible = Regex("[\\p{Cc}\\p{Cf}\\s]+")
    private val link = Regex("(?i)(https?://|www\\.)")
    private val markup = Regex("[<>{}\\[\\]`|\\\\]")

    /** Line breaks and invisible characters turn into single spaces: a title is always one visible line. */
    fun cleanTitle(title: String): String = title.replace(invisible, " ").trim()

    /**
     * Nutrition of a recipe comes from its products, so only physically impossible values are refused;
     * a card without ingredients and energy tells others nothing.
     */
    fun requirePublishable(recipe: RecipeEntity) {
        val title = recipe.title
        require(title.length in MIN_TITLE..MAX_TITLE) { "Название для публикации: от $MIN_TITLE до $MAX_TITLE символов" }
        require(!link.containsMatchIn(title) && !markup.containsMatchIn(title)) {
            "Уберите из названия ссылки и служебные символы"
        }
        val calories = recipe.caloriesPer100g.toDouble()
        require(recipe.ingredients.isNotEmpty() || calories > 0.0) {
            "Добавьте ингредиенты или укажите калорийность, чтобы опубликовать рецепт"
        }
        val grams = listOf(recipe.proteinsPer100g, recipe.fatsPer100g, recipe.carbsPer100g).sumOf { it.toDouble() }
        require(calories <= MAX_CALORIES && grams <= MAX_GRAMS) {
            "Проверьте КБЖУ: на 100 г не бывает больше 900 ккал и 100 г белков, жиров и углеводов вместе"
        }
    }
}
