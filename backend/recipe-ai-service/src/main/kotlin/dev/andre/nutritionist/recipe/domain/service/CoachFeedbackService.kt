package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.persistence.entity.CoachingEventType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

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
    ): String {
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
                "INSERT INTO coach_feedback (link_id, request_key, feedback) VALUES (:link, :key, :feedback)",
            ).param("link", linkId)
            .param("key", requestKey)
            .param("feedback", text)
            .update()
        events.record(
            type = CoachingEventType.FEEDBACK_PUBLISHED,
            parties = CoachingParties(linkId, coachId, studentId),
            actorId = coachId,
            note = text,
        )
        return text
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
