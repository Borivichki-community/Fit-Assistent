package dev.andre.nutritionist.recipe.persistence.repository

/** Место в выдаче «сначала популярные, затем по названию». */
data class PopularityCursor(
    val popularity: Int,
    val title: String,
) {
    fun encode(): String = "p$popularity:$title"

    companion object {
        private val PREFIX = Regex("^p(\\d+):")

        /** Метка без популярности осталась от прежней версии сервера. */
        fun parse(value: String): PopularityCursor {
            val prefix = PREFIX.find(value) ?: return PopularityCursor(0, value)
            return PopularityCursor(prefix.groupValues[1].toIntOrNull() ?: 0, value.removePrefix(prefix.value))
        }
    }
}
