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

    /** The same limit for meal plans: one plan holds many dishes. */
    const val UNTRUSTED_PLAN_LIMIT = 5

    private const val MIN_TITLE = 2
    private const val MAX_TITLE = 120

    private val invisible = Regex("[\\p{Cc}\\p{Cf}\\s]+")
    private val link = Regex("(?i)(https?://|www\\.)")
    private val markup = Regex("[<>{}\\[\\]`|\\\\]")

    /** Line breaks and invisible characters turn into single spaces: a title is always one visible line. */
    fun cleanTitle(title: String): String = title.replace(invisible, " ").trim()

    /**
     * Doubtful nutrition does not forbid publication, the application marks it;
     * only a card without ingredients and energy, which tells others nothing, is refused.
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
    }
}
