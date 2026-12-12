package dev.andre.nutritionist.recipe.domain.service

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

enum class CardMark(
    val column: String,
) {
    LIKE("likes_count"),
    COPY("copies_count"),
}

enum class MarkedCard(
    val table: String,
    val marks: String,
    val key: String,
) {
    RECIPE("recipes", "recipe_marks", "recipe_id"),
    MEAL_PLAN("meal_plans", "meal_plan_marks", "meal_plan_id"),
    EXERCISE("exercises", "exercise_marks", "exercise_id"),
}

data class CardMarkCounts(
    val likes: Int,
    val copies: Int,
)

/** Отметки читателей на опубликованных рецептах и планах: по одной каждого вида от пользователя. */
@Service
class CardMarkService(
    private val jdbc: JdbcTemplate,
) {
    private data class Card(
        val authorId: String?,
        val visibility: String,
    )

    @Transactional
    fun setMark(
        card: MarkedCard,
        id: UUID,
        userId: String,
        mark: CardMark,
        active: Boolean,
    ): CardMarkCounts {
        val found = find(card, id) ?: throw NoSuchElementException("Card with id $id not found")
        if (found.visibility != "PUBLIC" && found.authorId != userId) {
            throw SecurityException("Access denied to private card $id")
        }
        // Свои отметки не считаются: иначе автор поднимал бы собственную карточку.
        if (found.authorId != userId) change(card, id, userId, mark, active)
        return counts(card, id)
    }

    /** Копия учитывается, только если карточка открыта всем и копирует не автор. */
    @Transactional
    fun countCopy(
        card: MarkedCard,
        id: UUID,
        userId: String,
    ) {
        val found = find(card, id) ?: return
        if (found.visibility == "PUBLIC" && found.authorId != userId) change(card, id, userId, CardMark.COPY, active = true)
    }

    private fun find(
        card: MarkedCard,
        id: UUID,
    ): Card? =
        jdbc
            .query(
                "SELECT author_id, visibility FROM ${card.table} WHERE id = ?",
                { row, _ -> Card(row.getString("author_id"), row.getString("visibility")) },
                id,
            ).firstOrNull()

    private fun change(
        card: MarkedCard,
        id: UUID,
        userId: String,
        mark: CardMark,
        active: Boolean,
    ) {
        val changed =
            if (active) {
                jdbc.update(
                    "INSERT INTO ${card.marks} (${card.key}, user_id, kind) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                    id,
                    userId,
                    mark.name,
                )
            } else {
                jdbc.update(
                    "DELETE FROM ${card.marks} WHERE ${card.key} = ? AND user_id = ? AND kind = ?",
                    id,
                    userId,
                    mark.name,
                )
            }
        if (changed > 0) {
            val step = if (active) 1 else -1
            jdbc.update("UPDATE ${card.table} SET ${mark.column} = ${mark.column} + ? WHERE id = ?", step, id)
        }
    }

    private fun counts(
        card: MarkedCard,
        id: UUID,
    ): CardMarkCounts =
        requireNotNull(
            jdbc.queryForObject(
                "SELECT likes_count, copies_count FROM ${card.table} WHERE id = ?",
                { row, _ -> CardMarkCounts(row.getInt("likes_count"), row.getInt("copies_count")) },
                id,
            ),
        )
}
