package dev.andre.nutritionist.domain.repository

/** Сведения об устройстве, без которых отчёт не разобрать. */
data class DeviceInfo(
    val appVersion: String,
    val androidVersion: String,
    val deviceModel: String,
)

/** Отчёты об ошибках: сначала сохраняются на устройстве, потом отправляются на сервер. */
interface ErrorReportRepository {
    /** Вызывается из обработчика падения, поэтому работает синхронно. */
    fun recordCrash(error: Throwable)

    /** Сообщение пользователя о карточке [subject]. */
    suspend fun reportProblem(subject: String, comment: String): Result<Unit>

    fun hasPending(): Boolean

    suspend fun sendPending(): Result<Unit>
}
