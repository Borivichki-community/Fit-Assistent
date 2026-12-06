package dev.andre.nutritionist.recipe.domain.service

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.sql.Types
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Замеры одного дня; отсутствующее число не измеряли. */
data class DayMeasurements(
    val day: LocalDate,
    val weightKg: BigDecimal? = null,
    val waistCm: BigDecimal? = null,
    val hipsCm: BigDecimal? = null,
    val chestCm: BigDecimal? = null,
    val comment: String = "",
) {
    val isEmpty: Boolean
        get() = weightKg == null && waistCm == null && hipsCm == null && chestCm == null && comment.isBlank()
}

private const val MAX_PROGRESS_DAYS = 400L
private const val MAX_COMMENT = 500
private val MAX_VALUE = BigDecimal("500")

@Service
class ProgressService(
    private val database: JdbcClient,
) {
    /** Повтор с теми же значениями ничего не меняет; пустые замеры убирают день. */
    @Transactional
    fun save(
        userId: String,
        entry: DayMeasurements,
    ): DayMeasurements {
        val values = listOfNotNull(entry.weightKg, entry.waistCm, entry.hipsCm, entry.chestCm)
        require(values.all { it > BigDecimal.ZERO && it <= MAX_VALUE }) { "Measurements must be between 0 and $MAX_VALUE" }
        require(entry.comment.length <= MAX_COMMENT) { "Comment must be at most $MAX_COMMENT characters" }
        if (entry.isEmpty) {
            database
                .sql("DELETE FROM progress_entries WHERE user_id = :user AND day = :day")
                .param("user", userId)
                .param("day", entry.day)
                .update()
            return entry
        }
        database
            .sql(
                """
                INSERT INTO progress_entries (user_id, day, weight_kg, waist_cm, hips_cm, chest_cm, comment)
                VALUES (:user, :day, :weight, :waist, :hips, :chest, :comment)
                ON CONFLICT (user_id, day) DO UPDATE SET weight_kg = EXCLUDED.weight_kg,
                    waist_cm = EXCLUDED.waist_cm, hips_cm = EXCLUDED.hips_cm, chest_cm = EXCLUDED.chest_cm,
                    comment = EXCLUDED.comment
                """.trimIndent(),
            ).param("user", userId)
            .param("day", entry.day)
            .param("weight", entry.weightKg, Types.NUMERIC)
            .param("waist", entry.waistCm, Types.NUMERIC)
            .param("hips", entry.hipsCm, Types.NUMERIC)
            .param("chest", entry.chestCm, Types.NUMERIC)
            .param("comment", entry.comment.trim())
            .update()
        return entry
    }

    /** Свои замеры или замеры клиента с действующей связью и открытым дневником. */
    @Transactional(readOnly = true)
    fun list(
        requesterId: String,
        ownerId: String,
        from: LocalDate,
        to: LocalDate,
    ): List<DayMeasurements> {
        require(!to.isBefore(from) && ChronoUnit.DAYS.between(from, to) < MAX_PROGRESS_DAYS) {
            "The range must be ordered and at most $MAX_PROGRESS_DAYS days"
        }
        if (requesterId != ownerId) {
            val isCoach =
                database
                    .sql(
                        "SELECT COUNT(*) FROM coach_student_links WHERE coach_id = :coach AND student_id = :student " +
                            "AND status = 'ACTIVE' AND can_view_progress",
                    ).param("coach", requesterId)
                    .param("student", ownerId)
                    .query(Long::class.java)
                    .single() > 0
            if (!isCoach) throw SecurityException("Progress is visible to the owner and their coach")
        }
        return database
            .sql("SELECT * FROM progress_entries WHERE user_id = :user AND day BETWEEN :from AND :to ORDER BY day")
            .param("user", ownerId)
            .param("from", from)
            .param("to", to)
            .query { row, _ ->
                DayMeasurements(
                    day = row.getObject("day", LocalDate::class.java),
                    weightKg = row.getBigDecimal("weight_kg"),
                    waistCm = row.getBigDecimal("waist_cm"),
                    hipsCm = row.getBigDecimal("hips_cm"),
                    chestCm = row.getBigDecimal("chest_cm"),
                    comment = row.getString("comment"),
                )
            }.list()
    }
}
