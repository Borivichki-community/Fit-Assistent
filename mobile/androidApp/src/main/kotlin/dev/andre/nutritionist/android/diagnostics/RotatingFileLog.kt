package dev.andre.nutritionist.android.diagnostics

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Текстовый журнал из двух файлов: когда текущий переполняется, он становится прежним, а прежний стирается. */
class RotatingFileLog(
    private val directory: File,
    private val maxBytes: Long = MAX_BYTES,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val current get() = File(directory, "journal.log")
    private val previous get() = File(directory, "journal.1.log")

    fun append(line: String) = synchronized(lock) {
        directory.mkdirs()
        if (current.length() >= maxBytes) {
            previous.delete()
            current.renameTo(previous)
        }
        current.appendText("${stamp(now())} $line\n")
    }

    /** От старого к новому. */
    fun files(): List<File> = synchronized(lock) { listOf(previous, current).filter { it.exists() } }

    private fun stamp(time: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(time))

    companion object {
        const val MAX_BYTES = 1_000_000L
    }
}
