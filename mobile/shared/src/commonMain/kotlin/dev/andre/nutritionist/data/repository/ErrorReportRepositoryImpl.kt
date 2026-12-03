package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.profile.v1.ClientErrorReportRequest
import dev.andre.nutritionist.data.local.ErrorReportOutbox
import dev.andre.nutritionist.data.remote.grpc.ErrorReportGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.repository.DeviceInfo
import dev.andre.nutritionist.domain.repository.ErrorReportRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** Приложение не прикладывает ни журналов, ни тел запросов; почта и токены вырезаются из текстов. */
class ErrorReportRepositoryImpl(
    private val outbox: ErrorReportOutbox,
    private val client: ErrorReportGrpcServiceClient,
    private val device: DeviceInfo,
    private val dispatchers: CoroutineDispatchers,
    private val syncScheduler: SyncScheduler? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ErrorReportRepository {

    override fun recordCrash(error: Throwable) {
        outbox.save(
            report("CRASH").copy(
                message = clean("${error::class.simpleName}: ${error.message.orEmpty()}", MAX_TEXT),
                stackTrace = clean(error.stackTraceToString(), MAX_STACK),
            ),
        )
    }

    override suspend fun reportProblem(subject: String, comment: String): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                outbox.save(
                    report("USER_REPORT").copy(
                        subject = clean(subject, MAX_SUBJECT),
                        comment = clean(comment.trim(), MAX_TEXT),
                    ),
                )
                syncScheduler?.scheduleDiarySync()
                Unit
            }.onFailure { if (it is CancellationException) throw it }
        }

    override fun hasPending(): Boolean = outbox.list().isNotEmpty()

    override suspend fun sendPending(): Result<Unit> = withContext(dispatchers.io) {
        for (report in outbox.list()) {
            try {
                // Отказ из-за суточного предела оставляет отчёт на следующий раз.
                if (client.reportClientError(report).accepted) outbox.remove(report.reportId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: DomainError.ValidationError) {
                // Отвергнутый отчёт не станет верным при повторе.
                outbox.remove(report.reportId)
            } catch (failure: Exception) {
                return@withContext Result.failure(failure)
            }
        }
        Result.success(Unit)
    }

    private fun report(kind: String) = ClientErrorReportRequest(
        reportId = IdempotencyKey.generate().raw,
        kind = kind,
        appVersion = device.appVersion,
        androidVersion = device.androidVersion,
        deviceModel = device.deviceModel,
        occurredAtEpochMs = now(),
    )

    private fun clean(text: String, limit: Int): String = text
        .replace(token, "<token>")
        .replace(email, "<email>")
        .take(limit)

    private companion object {
        const val MAX_TEXT = 2_000
        const val MAX_STACK = 20_000
        const val MAX_SUBJECT = 200
        val token = Regex("(?i)bearer\\s+[A-Za-z0-9._-]+|eyJ[A-Za-z0-9._-]{20,}")
        val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    }
}
