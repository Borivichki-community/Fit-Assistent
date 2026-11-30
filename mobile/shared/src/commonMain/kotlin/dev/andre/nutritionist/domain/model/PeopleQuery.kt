package dev.andre.nutritionist.domain.model

/** Что пользователь ввёл, приглашая человека: имя пользователя, почту или готовый идентификатор. */
object PeopleQuery {
    private val ACCOUNT_ID = Regex("[0-9a-fA-F]{8}-([0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}")

    /** true — человека нужно сначала найти: всё, кроме идентификатора учётной записи. */
    fun isSearch(input: String): Boolean = !ACCOUNT_ID.matches(input)
}
