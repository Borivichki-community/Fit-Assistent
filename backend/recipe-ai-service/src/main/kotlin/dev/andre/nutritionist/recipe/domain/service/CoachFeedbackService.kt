package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.persistence.entity.CoachingEventType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.sql.Types
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Последнее замечание дня и одобрен ли день. */
data class DayNote(
    val day: LocalDate,
    val comment: String,
    val approved: Boolean,
)

private const val MAX_NOTE_DAYS = 62L

@Service
class CoachFeedbackService(
    private val database: JdbcClient,
    private val events: CoachingEventService,
) {
    @Transactional
    fun publish(
        linkId: UUID,
        coachId: String,
        requestKey: String,
        feedback: String,
        day: LocalDate? = null,
        approved: Boolean = false,
    ): String {
        require(!approved || day != null) { "Only a day can be approved" }
        val text = feedback.trim()
        require(text.isNotEmpty() && text.length <= 1000) { "Feedback must contain 1 to 1000 characters" }
        require(requestKey.isNotBlank() && requestKey.length <= 128) { "Invalid idempotency-key" }
        val studentId =
            database
                .sql(
                    """
                    SELECT student_id FROM coach_student_links
                    WHERE id = :link AND coach_id = :coach AND status = 'ACTIVE'
                    FOR UPDATE
                    """.trimIndent(),
                ).param("link", linkId)
                .param("coach", coachId)
                .query(String::class.java)
                .optional()
                .orElse(null)
                ?: throw SecurityException("Feedback requires an active coach relationship")

        val existing =
            database
                .sql(
                    "SELECT feedback FROM coach_feedback WHERE link_id = :link AND request_key = :key",
                ).param("link", linkId)
                .param("key", requestKey)
                .query(String::class.java)
                .optional()
                .orElse(null)
        if (existing != null) {
            require(existing == text) { "Idempotency key already used for different feedback" }
            return existing
        }

        database
            .sql(
                "INSERT INTO coach_feedback (link_id, request_key, feedback, day, approved) " +
                    "VALUES (:link, :key, :feedback, :day, :approved)",
            ).param("link", linkId)
            .param("key", requestKey)
            .param("feedback", text)
            .param("day", day, Types.DATE)
            .param("approved", approved)
            .update()
        events.record(
            type = CoachingEventType.FEEDBACK_PUBLISHED,
            parties = CoachingParties(linkId, coachId, studentId),
            actorId = coachId,
            note = text,
        )
        return text
    }

    /** Замечания видят обе стороны действующей связи. */
    @Transactional(readOnly = true)
    fun dayNotes(
        linkId: UUID,
        userId: String,
        from: LocalDate,
        to: LocalDate,
    ): List<DayNote> {
        require(!to.isBefore(from) && ChronoUnit.DAYS.between(from, to) < MAX_NOTE_DAYS) {
            "The range must be ordered and at most $MAX_NOTE_DAYS days"
        }
        val takesPart =
            database
                .sql(
                    "SELECT COUNT(*) FROM coach_student_links " +
                        "WHERE id = :link AND status = 'ACTIVE' AND (coach_id = :user OR student_id = :user)",
                ).param("link", linkId)
                .param("user", userId)
                .query(Long::class.java)
                .single() > 0
        if (!takesPart) throw SecurityException("Day notes require an active coach relationship")
        return database
            .sql(
                """
                SELECT day,
                       COALESCE((ARRAY_AGG(feedback ORDER BY id DESC) FILTER (WHERE NOT approved))[1], '') AS comment,
                       BOOL_OR(approved) AS approved
                FROM coach_feedback
                WHERE link_id = :link AND day BETWEEN :from AND :to
                GROUP BY day
                ORDER BY day
                """.trimIndent(),
            ).param("link", linkId)
            .param("from", from)
            .param("to", to)
            .query { row, _ ->
                DayNote(row.getObject("day", LocalDate::class.java), row.getString("comment"), row.getBoolean("approved"))
            }.list()
    }

    fun latestByLink(linkIds: List<UUID>): Map<UUID, String> {
        if (linkIds.isEmpty()) return emptyMap()
        return database
            .sql(
                """
                SELECT DISTINCT ON (feedback.link_id) feedback.link_id, feedback.feedback
                FROM coach_feedback AS feedback
                JOIN coach_student_links AS link ON link.id = feedback.link_id
                WHERE feedback.link_id IN (:links) AND link.status = 'ACTIVE'
                ORDER BY feedback.link_id, feedback.id DESC
                """.trimIndent(),
            ).param("links", linkIds)
            .query { row, _ ->
                row.getObject("link_id", UUID::class.java) to row.getString("feedback")
            }.list()
            .toMap()
    }
}
