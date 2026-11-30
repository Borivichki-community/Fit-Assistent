package dev.andre.nutritionist.presentation.formatters

/** Читаемый JSON из словарей, списков, строк, чисел и логических значений. */
internal object JsonText {

    fun write(value: Any?): String = buildString { appendJson(value, indent = 0) }

    private fun StringBuilder.appendJson(value: Any?, indent: Int) {
        when (value) {
            null -> append("null")
            is String -> appendQuoted(value)
            is Boolean -> append(value)
            is Double -> if (value.isFinite()) append(value) else append("null")
            is Number -> append(value)
            is Map<*, *> -> appendBlock('{', '}', value.entries.toList(), indent) { entry, inner ->
                appendQuoted(entry.key.toString())
                append(": ")
                appendJson(entry.value, inner)
            }
            is List<*> -> appendBlock('[', ']', value, indent) { item, inner -> appendJson(item, inner) }
            else -> appendQuoted(value.toString())
        }
    }

    private fun <T> StringBuilder.appendBlock(
        open: Char,
        close: Char,
        items: List<T>,
        indent: Int,
        appendItem: StringBuilder.(T, Int) -> Unit,
    ) {
        append(open)
        if (items.isNotEmpty()) {
            val inner = indent + 1
            items.forEachIndexed { index, item ->
                if (index > 0) append(',')
                append('\n').append("  ".repeat(inner))
                appendItem(item, inner)
            }
            append('\n').append("  ".repeat(indent))
        }
        append(close)
    }

    private fun StringBuilder.appendQuoted(value: String) {
        append('"')
        value.forEach { char ->
            when {
                char == '"' -> append("\\\"")
                char == '\\' -> append("\\\\")
                char == '\n' -> append("\\n")
                char == '\r' -> append("\\r")
                char == '\t' -> append("\\t")
                char < ' ' -> append("\\u").append(char.code.toString(16).padStart(4, '0'))
                else -> append(char)
            }
        }
        append('"')
    }
}
