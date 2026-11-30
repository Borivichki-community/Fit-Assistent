package dev.andre.nutritionist.data.local

import com.budgetntr.proto.profile.v1.ClientErrorReportRequest
import dev.andre.nutritionist.data.remote.grpc.ClientErrorReportMarshaller
import java.io.File
import java.io.IOException

private const val MAX_STORED = 50

/** Каждый отчёт — отдельный файл; при переполнении старые уступают место новым. */
class FileErrorReportOutbox(
    private val directory: File,
) : ErrorReportOutbox {

    override fun save(report: ClientErrorReportRequest) {
        try {
            directory.mkdirs()
            files().dropLast(MAX_STORED - 1).forEach { it.delete() }
            File(directory, "${report.reportId}.pb")
                .writeBytes(ClientErrorReportMarshaller.stream(report).readBytes())
        } catch (_: IOException) {
            // Отчёт об ошибке не должен сам становиться ошибкой.
        }
    }

    override fun list(): List<ClientErrorReportRequest> = files().mapNotNull { file ->
        try {
            file.inputStream().use(ClientErrorReportMarshaller::parse)
        } catch (_: IOException) {
            file.delete()
            null
        }
    }

    override fun remove(reportId: String) {
        File(directory, "$reportId.pb").delete()
    }

    /** От старых к новым. */
    private fun files(): List<File> =
        directory.listFiles { file -> file.name.endsWith(".pb") }.orEmpty().sortedBy { it.lastModified() }
}
