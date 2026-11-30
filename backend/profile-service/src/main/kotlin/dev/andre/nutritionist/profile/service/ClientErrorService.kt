package dev.andre.nutritionist.profile.service

import dev.andre.nutritionist.profile.persistence.entity.ClientErrorReportEntity
import dev.andre.nutritionist.profile.persistence.repository.ClientErrorReportRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit

data class ClientError(
    val reportId: String,
    val kind: String,
    val message: String,
    val stackTrace: String,
    val comment: String,
    val subject: String,
    val appVersion: String,
    val androidVersion: String,
    val deviceModel: String,
    val occurredAt: Instant,
)

/** Keeps problems reported by the application and writes each one to the log that monitoring collects. */
@Service
class ClientErrorService(
    private val reports: ClientErrorReportRepository,
) {
    private val logger = LoggerFactory.getLogger(ClientErrorService::class.java)

    /** False means that the user has already sent the daily maximum. */
    @Transactional
    fun accept(
        error: ClientError,
        userId: String,
    ): Boolean {
        require(error.reportId.matches(reportIdPattern)) { "report_id must be 8..64 letters, digits or dashes" }
        require(error.kind in KINDS) { "kind must be one of $KINDS" }
        if (reports.existsById(error.reportId)) return true
        if (reports.countByUserIdAndReceivedAtAfter(userId, Instant.now().minus(1, ChronoUnit.DAYS)) >= DAILY_LIMIT) {
            return false
        }
        val saved =
            reports.save(
                ClientErrorReportEntity(
                    reportId = error.reportId,
                    userId = userId,
                    kind = error.kind,
                    message = error.message.cut(MAX_TEXT),
                    stackTrace = error.stackTrace.cut(MAX_STACK),
                    comment = error.comment.cut(MAX_TEXT),
                    subject = error.subject.cut(MAX_SUBJECT),
                    appVersion = error.appVersion.cut(MAX_SHORT),
                    androidVersion = error.androidVersion.cut(MAX_SHORT),
                    deviceModel = error.deviceModel.cut(MAX_MODEL),
                    occurredAt = error.occurredAt,
                ),
            )
        logger.warn(
            "client_error kind={} reportId={} appVersion={} subject={} message={} comment={}\n{}",
            saved.kind,
            saved.reportId,
            saved.appVersion,
            saved.subject,
            saved.message,
            saved.comment,
            saved.stackTrace.orEmpty(),
        )
        return true
    }

    private fun String.cut(limit: Int): String? = take(limit).ifBlank { null }

    private companion object {
        const val DAILY_LIMIT = 100
        const val MAX_TEXT = 2_000
        const val MAX_STACK = 20_000
        const val MAX_SUBJECT = 200
        const val MAX_SHORT = 64
        const val MAX_MODEL = 128
        val KINDS = setOf("CRASH", "USER_REPORT")
        val reportIdPattern = Regex("[A-Za-z0-9-]{8,64}")
    }
}
