package dev.andre.nutritionist.domain.model

/** Что пользователь ввёл, приглашая человека: почту, имя пользователя или готовый идентификатор. */
object PeopleQuery {
    private val USERNAME = Regex("[A-Za-z][A-Za-z0-9_.]{2,29}")

    /** true — человека нужно сначала найти. Идентификаторы содержат «-», которого в имени не бывает. */
    fun isSearch(input: String): Boolean = '@' in input || USERNAME.matches(input)

    /** Приводит ввод к имени пользователя; null — такое имя сервер не примет. */
    fun username(input: String): String? =
        input.trim().removePrefix("@").lowercase().takeIf(USERNAME::matches)
}
