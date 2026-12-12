package dev.andre.nutritionist.android.export

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.presentation.export.DiaryReportDocument
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Сохраняет готовый отчёт в PDF: печать во временный файл, затем системный выбор места. */
class ReportSaver internal constructor(private val start: suspend (DiaryReportDocument) -> Unit) {
    suspend fun save(document: DiaryReportDocument) = start(document)
}

/** [onFinished] получает true, если файл записан; при отмене выбора места не вызывается. */
@Composable
fun rememberReportSaver(dispatchers: CoroutineDispatchers, onFinished: (saved: Boolean) -> Unit): ReportSaver {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Путь к готовому отчёту переживает пересоздание экрана, пока открыт системный выбор файла.
    var pendingExport by rememberSaveable { mutableStateOf<String?>(null) }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val report = pendingExport?.let(::File)
        pendingExport = null
        if (report != null) {
            scope.launch {
                val saved = withContext(dispatchers.io) {
                    runCatching {
                        uri?.let { target ->
                            context.contentResolver.openOutputStream(target, "wt")?.use { output ->
                                report.inputStream().use { it.copyTo(output) }
                            }
                        } != null
                    }.also { report.delete() }.getOrDefault(false)
                }
                if (uri != null) onFinished(saved)
            }
        }
    }
    return remember(saveFile) {
        ReportSaver { document ->
            val report = withContext(dispatchers.io) { runCatching { context.printReport(document) }.getOrNull() }
            if (report == null) {
                onFinished(false)
            } else {
                pendingExport = report.path
                saveFile.launch(document.fileName)
            }
        }
    }
}

/** Отчёт сначала печатается во временный файл: выбранное место получит уже готовый PDF. */
private fun Context.printReport(document: DiaryReportDocument): File {
    val folder = File(cacheDir, "export").apply { mkdirs() }
    val file = File(folder, document.fileName)
    file.outputStream().use { DiaryReportPdf.write(document, it) }
    return file
}
