package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.media.SanitizedImage
import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

/** Карточка упражнения так, как её хранит сервис; фото лежит отдельно и читается только по запросу. */
data class ExerciseCard(
    val id: UUID,
    val authorType: String,
    val authorId: String?,
    val originExerciseId: UUID?,
    val title: String,
    val description: String?,
    val instructions: String?,
    val kind: String,
    val muscleGroup: String?,
    val met: BigDecimal,
    val defaultSets: Int,
    val defaultReps: Int,
    val defaultMinutes: Int,
    val visibility: String,
    val likesCount: Int = 0,
    val copiesCount: Int = 0,
    /** Выводится из содержимого фото: новое фото — новый id, телефон не покажет старое из кэша. */
    val imageId: UUID? = null,
    val version: Long = 1,
)

/** Откуда искать упражнения: как у рецептов — все, системные, свои, сообщества. */
enum class ExerciseSource { ALL, SYSTEM, MINE, COMMUNITY }

data class ExerciseSearch(
    val query: String?,
    val source: ExerciseSource,
    val kind: String?,
    val pageSize: Int,
    val offset: Int,
)

data class ExercisePage(
    val items: List<ExerciseCard>,
    val nextOffset: Int?,
)

/**
 * Карточки упражнений: создание, правка, удаление, публикация и фото. Отметки «нравится» и копии считает
 * [CardMarkService] через [MarkedCard.EXERCISE], как у рецептов и планов.
 */
@Service
class ExerciseCardService(
    private val jdbc: JdbcTemplate,
) {
    @Transactional(readOnly = true)
    fun search(
        search: ExerciseSearch,
        auth: AuthContext,
    ): ExercisePage {
        val caller = auth.userId
        val where = mutableListOf<String>()
        val args = mutableListOf<Any>()
        if (caller != null) {
            where += "(visibility = 'PUBLIC' OR author_id = ?)"
            args += caller
        } else {
            where += "visibility = 'PUBLIC'"
        }
        when (search.source) {
            ExerciseSource.ALL -> Unit
            ExerciseSource.SYSTEM -> where += "author_type = 'SYSTEM'"
            ExerciseSource.MINE -> {
                where += "author_id = ?"
                args += caller ?: return ExercisePage(emptyList(), null)
            }
            ExerciseSource.COMMUNITY -> {
                where += "author_type <> 'SYSTEM' AND visibility = 'PUBLIC'"
                if (caller != null) {
                    where += "(author_id IS NULL OR author_id <> ?)"
                    args += caller
                }
            }
        }
        search.kind?.takeIf { it.isNotBlank() }?.let {
            where += "kind = ?"
            args += it
        }
        search.query?.trim()?.takeIf { it.isNotEmpty() }?.let {
            where += "(lower(title) LIKE ? OR lower(coalesce(muscle_group, '')) LIKE ?)"
            val pattern = "%${it.lowercase()}%"
            args += pattern
            args += pattern
        }
        val size = search.pageSize.coerceIn(1, MAX_PAGE)
        // На странице одна лишняя строка: по ней видно, есть ли следующая.
        val rows =
            jdbc.query(
                "SELECT * FROM exercises WHERE ${where.joinToString(" AND ")} " +
                    "ORDER BY CASE WHEN author_type = 'SYSTEM' THEN 0 ELSE 1 END, " +
                    "likes_count + copies_count * 2 DESC, title, id LIMIT ? OFFSET ?",
                mapper,
                *(args + (size + 1) + search.offset.coerceAtLeast(0)).toTypedArray(),
            )
        val hasMore = rows.size > size
        return ExercisePage(rows.take(size), if (hasMore) search.offset + size else null)
    }

    @Transactional(readOnly = true)
    fun get(
        id: UUID,
        auth: AuthContext,
    ): ExerciseCard {
        val card = find(id) ?: throw NoSuchElementException("Exercise with id $id not found")
        requireReadable(card, auth)
        return card
    }

    /** Создаёт карточку с id телефона или меняет свою; повтор того же сохранения ничего не портит. */
    @Transactional
    fun save(
        card: ExerciseCard,
        auth: AuthContext,
    ): ExerciseCard {
        val caller = auth.requireCaller()
        require(card.title.isNotBlank()) { "title is required" }
        require(card.title.length <= MAX_TITLE) { "title is longer than $MAX_TITLE characters" }
        require(card.kind in KINDS) { "kind must be one of $KINDS" }
        require(card.met >= BigDecimal.ZERO && card.met <= MAX_MET) { "met must be between 0 and $MAX_MET" }
        require(card.defaultSets in 0..MAX_SETS && card.defaultReps in 0..MAX_REPS && card.defaultMinutes in 0..MAX_MINUTES) {
            "default sets, reps or minutes are out of range"
        }
        val existing = find(card.id)
        if (existing == null) {
            val origin = card.originExerciseId?.takeIf { originId -> find(originId)?.let { readable(it, auth) } == true }
            val authorType = if (auth.hasRole(AuthContext.ROLE_COACH)) "COACH" else "USER"
            jdbc.update(
                "INSERT INTO exercises (id, author_type, author_id, origin_exercise_id, title, description, instructions, " +
                    "kind, muscle_group, met, default_sets, default_reps, default_minutes, visibility) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PRIVATE')",
                card.id,
                authorType,
                caller,
                origin,
                card.title.trim(),
                card.description,
                card.instructions,
                card.kind,
                card.muscleGroup,
                card.met,
                card.defaultSets,
                card.defaultReps,
                card.defaultMinutes,
            )
        } else {
            if (existing.authorId != caller && !auth.isAdmin) throw SecurityException("Only the author changes an exercise card")
            // Изменённая опубликованная карточка снимается с публикации, как рецепт: её смотрят заново.
            jdbc.update(
                "UPDATE exercises SET title = ?, description = ?, instructions = ?, kind = ?, muscle_group = ?, met = ?, " +
                    "default_sets = ?, default_reps = ?, default_minutes = ?, " +
                    "visibility = CASE WHEN visibility = 'PUBLIC' THEN 'PRIVATE' ELSE visibility END, " +
                    "version = version + 1, updated_at = now() WHERE id = ?",
                card.title.trim(),
                card.description,
                card.instructions,
                card.kind,
                card.muscleGroup,
                card.met,
                card.defaultSets,
                card.defaultReps,
                card.defaultMinutes,
                card.id,
            )
        }
        return requireNotNull(find(card.id))
    }

    @Transactional
    fun delete(
        id: UUID,
        auth: AuthContext,
    ): Boolean {
        val card = find(id) ?: return true
        if (card.authorId != auth.requireCaller() && !auth.isAdmin) throw SecurityException("Only the author deletes an exercise card")
        return jdbc.update("DELETE FROM exercises WHERE id = ?", id) > 0
    }

    @Transactional
    fun publish(
        id: UUID,
        visibility: String,
        auth: AuthContext,
    ): ExerciseCard {
        val card = find(id) ?: throw NoSuchElementException("Exercise with id $id not found")
        if (card.authorId != auth.requireCaller() && !auth.isAdmin) throw SecurityException("Only the author publishes an exercise card")
        require(visibility in VISIBILITIES) { "visibility must be one of $VISIBILITIES" }
        jdbc.update("UPDATE exercises SET visibility = ?, updated_at = now() WHERE id = ?", visibility, id)
        return requireNotNull(find(id))
    }

    /** Фото карточки; пустое содержимое убирает фото. */
    @Transactional
    fun setImage(
        id: UUID,
        image: SanitizedImage?,
        auth: AuthContext,
    ): ExerciseCard {
        val card = find(id) ?: throw NoSuchElementException("Exercise with id $id not found")
        if (card.authorId != auth.requireCaller() && !auth.isAdmin) throw SecurityException("Only the author changes the photo")
        if (image == null) {
            jdbc.update("DELETE FROM exercise_images WHERE exercise_id = ?", id)
        } else {
            jdbc.update(
                "INSERT INTO exercise_images (exercise_id, content) VALUES (?, ?) " +
                    "ON CONFLICT (exercise_id) DO UPDATE SET content = EXCLUDED.content, updated_at = now()",
                id,
                image.content,
            )
        }
        jdbc.update("UPDATE exercises SET image_id = ?, updated_at = now() WHERE id = ?", image?.id, id)
        return requireNotNull(find(id))
    }

    @Transactional(readOnly = true)
    fun getImage(
        imageId: UUID,
        auth: AuthContext,
    ): ByteArray {
        val card =
            jdbc.query("SELECT * FROM exercises WHERE image_id = ?", mapper, imageId).firstOrNull()
                ?: throw NoSuchElementException("Photo $imageId not found")
        requireReadable(card, auth)
        return jdbc
            .query("SELECT content FROM exercise_images WHERE exercise_id = ?", { row, _ -> row.getBytes("content") }, card.id)
            .firstOrNull() ?: throw NoSuchElementException("Photo $imageId not found")
    }

    private fun find(id: UUID): ExerciseCard? = jdbc.query("SELECT * FROM exercises WHERE id = ?", mapper, id).firstOrNull()

    // Ссылка на карточку открывает её и без публикации в каталоге.
    private fun readable(
        card: ExerciseCard,
        auth: AuthContext,
    ): Boolean =
        card.visibility != "PRIVATE" || card.authorId == auth.userId || auth.isAdmin || isInGrantedPlan(card.id, auth.userId)

    /** Личное упражнение тренера открывается клиенту, если стоит в плане, к которому у клиента есть доступ. */
    private fun isInGrantedPlan(
        id: UUID,
        userId: String?,
    ): Boolean {
        if (userId == null) return false
        return jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM meal_plan_items i JOIN access_grants g ON g.target_id = i.plan_id " +
                "WHERE i.item_type = 'EXERCISE' AND i.item_id = ? AND g.user_id = ? AND g.target_type = 'MEAL_PLAN' " +
                "AND (g.expires_at IS NULL OR g.expires_at > now()))",
            Boolean::class.java,
            id,
            userId,
        ) == true
    }

    private fun requireReadable(
        card: ExerciseCard,
        auth: AuthContext,
    ) {
        if (!readable(card, auth)) throw SecurityException("Access denied to private exercise ${card.id}")
    }

    private fun AuthContext.requireCaller(): String = userId ?: throw SecurityException("Sign in to change exercise cards")

    private val mapper =
        RowMapper { row, _ ->
            ExerciseCard(
                id = row.getObject("id", UUID::class.java),
                authorType = row.getString("author_type"),
                authorId = row.getString("author_id"),
                originExerciseId = row.getObject("origin_exercise_id", UUID::class.java),
                title = row.getString("title"),
                description = row.getString("description"),
                instructions = row.getString("instructions"),
                kind = row.getString("kind"),
                muscleGroup = row.getString("muscle_group"),
                met = row.getBigDecimal("met"),
                defaultSets = row.getInt("default_sets"),
                defaultReps = row.getInt("default_reps"),
                defaultMinutes = row.getInt("default_minutes"),
                visibility = row.getString("visibility"),
                likesCount = row.getInt("likes_count"),
                copiesCount = row.getInt("copies_count"),
                imageId = row.getObject("image_id", UUID::class.java),
                version = row.getLong("version"),
            )
        }

    companion object {
        val KINDS = setOf("STRENGTH", "CARDIO", "MOBILITY")
        val VISIBILITIES = setOf("PRIVATE", "LINK_ONLY", "PUBLIC")
        private const val MAX_PAGE = 50
        private const val MAX_TITLE = 255
        private const val MAX_SETS = 20
        private const val MAX_REPS = 200
        private const val MAX_MINUTES = 600
        private val MAX_MET = BigDecimal("25")
    }
}
