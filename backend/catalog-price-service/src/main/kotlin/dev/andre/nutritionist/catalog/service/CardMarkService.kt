package dev.andre.nutritionist.catalog.service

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

data class CardMarkCounts(
    val likes: Int,
    val copies: Int,
)

/** Отметки читателей на опубликованных продуктах: по одной каждого вида от пользователя. */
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
        productId: UUID,
        userId: String,
        mark: CardMark,
        active: Boolean,
    ): CardMarkCounts {
        val card =
            jdbc
                .query(
                    "SELECT author_id, visibility FROM products WHERE id = ?",
                    { row, _ -> Card(row.getString("author_id"), row.getString("visibility")) },
                    productId,
                ).firstOrNull() ?: throw NoSuchElementException("Product with id $productId not found")
        if (card.visibility != "PUBLIC" && card.authorId != userId) {
            throw SecurityException("Access denied to private product $productId")
        }
        // Свои отметки не считаются: иначе автор поднимал бы собственную карточку.
        if (card.authorId != userId) {
            val changed =
                if (active) {
                    jdbc.update(
                        "INSERT INTO product_marks (product_id, user_id, kind) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                        productId,
                        userId,
                        mark.name,
                    )
                } else {
                    jdbc.update(
                        "DELETE FROM product_marks WHERE product_id = ? AND user_id = ? AND kind = ?",
                        productId,
                        userId,
                        mark.name,
                    )
                }
            if (changed > 0) {
                val step = if (active) 1 else -1
                jdbc.update("UPDATE products SET ${mark.column} = ${mark.column} + ? WHERE id = ?", step, productId)
            }
        }
        return requireNotNull(
            jdbc.queryForObject(
                "SELECT likes_count, copies_count FROM products WHERE id = ?",
                { row, _ -> CardMarkCounts(row.getInt("likes_count"), row.getInt("copies_count")) },
                productId,
            ),
        )
    }
}
