package dev.andre.nutritionist.diary.service

import dev.andre.nutritionist.diary.domain.model.UserId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** Подход: повторы и вес. */
data class WorkoutSet(val reps: Int, val weightKg: Double)

/** Упражнение дня; [id] создаёт телефон, поэтому повтор сохранения ничего не дублирует. */
data class WorkoutEntry(
    val id: UUID,
    val userId: String,
    val day: LocalDate,
    val name: String,
    val minutes: Int,
    val caloriesBurned: Int,
    val cardId: UUID?,
    val sets: List<WorkoutSet>,
    val source: String,
    val updatedAt: Instant,
)

/** Тренировки дня в дневнике: хранит, меняет, удаляет и отдаёт за период. Доступ проверяет gRPC-слой. */
@Service
class WorkoutService(
    private val jdbc: JdbcTemplate,
) {
    @Transactional
    fun save(entry: WorkoutEntry): WorkoutEntry {
        require(entry.name.isNotBlank() && entry.name.length <= MAX_NAME) { "name is required, up to $MAX_NAME characters" }
        require(entry.minutes in 0..MAX_MINUTES) { "minutes must be between 0 and $MAX_MINUTES" }
        require(entry.caloriesBurned in 0..MAX_CALORIES) { "calories must be between 0 and $MAX_CALORIES" }
        require(entry.sets.size <= MAX_SETS && entry.sets.all { it.reps in 0..MAX_REPS && it.weightKg in 0.0..MAX_WEIGHT }) {
            "sets are out of range"
        }
        val owner =
            jdbc.query("SELECT user_id FROM workout_entries WHERE id = ?", { row, _ -> row.getString(1) }, entry.id).firstOrNull()
        // Чужой id не перезаписывается: запись другого человека не меняется через свою.
        if (owner != null && owner != entry.userId) throw SecurityException("Workout ${entry.id} belongs to another user")
        jdbc.update(
            "INSERT INTO workout_entries (id, user_id, day, name, minutes, calories_burned, card_id, sets, source, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now()) " +
                "ON CONFLICT (id) DO UPDATE SET day = EXCLUDED.day, name = EXCLUDED.name, minutes = EXCLUDED.minutes, " +
                "calories_burned = EXCLUDED.calories_burned, card_id = EXCLUDED.card_id, sets = EXCLUDED.sets, " +
                "source = EXCLUDED.source, updated_at = now()",
            entry.id,
            entry.userId,
            entry.day,
            entry.name.trim(),
            entry.minutes,
            entry.caloriesBurned,
            entry.cardId,
            encode(entry.sets),
            entry.source.ifBlank { "MANUAL" },
        )
        return requireNotNull(find(entry.id))
    }

    /** Повторное удаление не ошибка: запись уже удалена. */
    @Transactional
    fun delete(
        userId: UserId,
        id: UUID,
    ) {
        jdbc.update("DELETE FROM workout_entries WHERE id = ? AND user_id = ?", id, userId.raw)
    }

    @Transactional(readOnly = true)
    fun list(
        userId: UserId,
        from: LocalDate,
        to: LocalDate,
    ): List<WorkoutEntry> {
        require(!to.isBefore(from) && from.plusDays(MAX_RANGE_DAYS).isAfter(to)) { "range must be up to $MAX_RANGE_DAYS days" }
        return jdbc.query(
            "SELECT * FROM workout_entries WHERE user_id = ? AND day >= ? AND day <= ? ORDER BY day, updated_at",
            mapper,
            userId.raw,
            from,
            to,
        )
    }

    private fun find(id: UUID): WorkoutEntry? = jdbc.query("SELECT * FROM workout_entries WHERE id = ?", mapper, id).firstOrNull()

    private val mapper =
        RowMapper { row, _ ->
            WorkoutEntry(
                id = row.getObject("id", UUID::class.java),
                userId = row.getString("user_id"),
                day = row.getDate("day").toLocalDate(),
                name = row.getString("name"),
                minutes = row.getInt("minutes"),
                caloriesBurned = row.getInt("calories_burned"),
                cardId = row.getObject("card_id", UUID::class.java),
                sets = decode(row.getString("sets")),
                source = row.getString("source"),
                updatedAt = row.getTimestamp("updated_at").toInstant(),
            )
        }

    private fun encode(sets: List<WorkoutSet>): String = sets.joinToString(";") { "${it.reps}:${it.weightKg}" }

    private fun decode(text: String): List<WorkoutSet> =
        text.split(";").mapNotNull { part ->
            val reps = part.substringBefore(":").toIntOrNull() ?: return@mapNotNull null
            WorkoutSet(reps, part.substringAfter(":", "0").toDoubleOrNull() ?: 0.0)
        }

    companion object {
        private const val MAX_NAME = 255
        private const val MAX_MINUTES = 1440
        private const val MAX_CALORIES = 10_000
        private const val MAX_SETS = 50
        private const val MAX_REPS = 1000
        private const val MAX_WEIGHT = 1000.0
        private const val MAX_RANGE_DAYS = 400L
    }
}
