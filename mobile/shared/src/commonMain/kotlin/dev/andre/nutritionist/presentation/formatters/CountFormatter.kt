package dev.andre.nutritionist.presentation.formatters

/** Склонение русских существительных после числа. */
object CountFormatter {

    fun plural(count: Long, one: String, few: String, many: String): String {
        val tail = count % 100
        val last = count % 10
        val word = when {
            tail in 11L..14L -> many
            last == 1L -> one
            last in 2L..4L -> few
            else -> many
        }
        return "$count $word"
    }

    fun followers(count: Long): String = plural(count, "подписчик", "подписчика", "подписчиков")
}
