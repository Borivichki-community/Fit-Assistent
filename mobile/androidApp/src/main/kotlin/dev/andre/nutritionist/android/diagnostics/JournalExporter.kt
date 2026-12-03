package dev.andre.nutritionist.android.diagnostics

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.andre.nutritionist.core.journal.JournalRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Собирает один текстовый файл: сведения об устройстве, журнал приложения и системный лог процесса. */
object JournalExporter {
    private const val LOGCAT_LINES = "2500"

    /** Открывает выбор приложения для отправки; false, если файл собрать не удалось. */
    suspend fun share(context: Context, chooserTitle: String): Boolean = runCatching {
        val file = withContext(Dispatchers.IO) { build(context) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    fun build(context: Context): File {
        val directory = File(context.cacheDir, "shared").apply { mkdirs() }
        directory.listFiles()?.forEach { it.delete() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val file = File(directory, "fitassistant-journal-$stamp.txt")
        file.bufferedWriter().use { out ->
            out.appendLine("FitAssistant: ${AppJournal.header()}")
            out.appendLine("== Журнал приложения ==")
            AppJournal.files().forEach { out.append(it.readText()) }
            out.appendLine("== Системный лог процесса ==")
            out.append(JournalRedactor.hide(ownLogcat()))
        }
        return file
    }

    private fun ownLogcat(): String = runCatching {
        val process = ProcessBuilder("logcat", "-d", "-t", LOGCAT_LINES, "-v", "threadtime")
            .redirectErrorStream(true)
            .start()
        process.inputStream.bufferedReader().use { it.readText() }.also { process.destroy() }
    }.getOrElse { "Системный лог недоступен: $it" }
}
