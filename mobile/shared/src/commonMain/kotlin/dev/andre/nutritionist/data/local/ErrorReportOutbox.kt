package dev.andre.nutritionist.data.local

import com.budgetntr.proto.profile.v1.ClientErrorReportRequest

/** Неотправленные отчёты на устройстве; операции синхронные ради обработчика падений. */
interface ErrorReportOutbox {
    fun save(report: ClientErrorReportRequest)

    fun list(): List<ClientErrorReportRequest>

    fun remove(reportId: String)
}
