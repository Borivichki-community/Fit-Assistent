package dev.andre.nutritionist.catalog.service

import java.math.BigDecimal

/** Too many cards were published by one author during the last day. */
class PublicationLimitException(
    message: String,
) : RuntimeException(message)

/**
 * What a user product must satisfy before other users can see it. The messages are shown to the author,
 * so they are written in the language of the application.
 */
object PublicationRules {
    const val DAILY_LIMIT = 20

    /** How many products an author may keep published before the profile is trusted. */
    const val UNTRUSTED_LIMIT = 20

    private const val MIN_NAME = 2
    private const val MAX_NAME = 120

    private val invisible = Regex("[\\p{Cc}\\p{Cf}\\s]+")
    private val link = Regex("(?i)(https?://|www\\.)")
    private val markup = Regex("[<>{}\\[\\]`|\\\\]")

    /** Line breaks and invisible characters turn into single spaces: a name is always one visible line. */
    fun cleanName(name: String): String = name.replace(invisible, " ").trim()

    fun requirePublishable(
        name: String,
        calories: BigDecimal,
        proteins: BigDecimal,
        fats: BigDecimal,
        carbs: BigDecimal,
    ) {
        require(name.length in MIN_NAME..MAX_NAME) { "Название для публикации: от $MIN_NAME до $MAX_NAME символов" }
        require(!link.containsMatchIn(name) && !markup.containsMatchIn(name)) {
            "Уберите из названия ссылки и служебные символы"
        }
        // Несходящиеся значения публикацию не запрещают: приложение отмечает такую карточку.
        require(listOf(calories, proteins, fats, carbs).any { it.signum() > 0 }) {
            "Укажите калорийность или БЖУ, чтобы опубликовать продукт"
        }
    }
}
