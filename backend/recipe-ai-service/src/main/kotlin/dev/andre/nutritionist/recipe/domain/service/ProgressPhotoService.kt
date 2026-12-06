package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.media.ImageSanitizer
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

enum class PhotoPose { FRONT, SIDE, BACK }

data class StoredProgressPhoto(
    val id: UUID,
    val day: LocalDate,
    val pose: PhotoPose,
)

/** @param photos пуст для тренера, пока клиент не разрешил показывать фото. */
data class ProgressAlbum(
    val photos: List<StoredProgressPhoto>,
    val sharedWithCoach: Boolean,
)

private const val MAX_PHOTOS = 300L

@Service
class ProgressPhotoService(
    private val database: JdbcClient,
) {
    /** Повтор с тем же [id] ничего не добавляет. */
    @Transactional
    fun add(
        userId: String,
        photo: StoredProgressPhoto,
        content: ByteArray,
    ) {
        val owner = ownerOf(photo.id)
        if (owner != null) {
            if (owner != userId) throw SecurityException("The photo id is already taken")
            return
        }
        val stored =
            database
                .sql("SELECT COUNT(*) FROM progress_photos WHERE user_id = :user")
                .param("user", userId)
                .query(Long::class.java)
                .single()
        require(stored < MAX_PHOTOS) { "At most $MAX_PHOTOS progress photos are kept" }
        database
            .sql(
                "INSERT INTO progress_photos (id, user_id, day, pose, content) " +
                    "VALUES (:id, :user, :day, :pose, :content) ON CONFLICT (id) DO NOTHING",
            ).param("id", photo.id)
            .param("user", userId)
            .param("day", photo.day)
            .param("pose", photo.pose.name)
            .param("content", ImageSanitizer.sanitize(content).content)
            .update()
    }

    @Transactional(readOnly = true)
    fun album(
        requesterId: String,
        ownerId: String,
    ): ProgressAlbum {
        if (requesterId != ownerId && !isCoach(requesterId, ownerId)) {
            throw SecurityException("Progress photos are visible to the owner and their coach")
        }
        val shared = isShared(ownerId)
        if (requesterId != ownerId && !shared) return ProgressAlbum(emptyList(), false)
        val photos =
            database
                .sql("SELECT id, day, pose FROM progress_photos WHERE user_id = :user ORDER BY day DESC, pose, created_at")
                .param("user", ownerId)
                .query { row, _ ->
                    StoredProgressPhoto(
                        id = row.getObject("id", UUID::class.java),
                        day = row.getObject("day", LocalDate::class.java),
                        pose = PhotoPose.valueOf(row.getString("pose")),
                    )
                }.list()
        return ProgressAlbum(photos, shared)
    }

    /** Чужое фото без права на него неотличимо от отсутствующего. */
    @Transactional(readOnly = true)
    fun content(
        requesterId: String,
        id: UUID,
    ): ByteArray {
        val owner = ownerOf(id)
        val allowed = owner != null && (owner == requesterId || (isCoach(requesterId, owner) && isShared(owner)))
        if (!allowed) throw NoSuchElementException("Photo $id not found")
        return database
            .sql("SELECT content FROM progress_photos WHERE id = :id")
            .param("id", id)
            .query { row, _ -> row.getBytes("content") }
            .single()
    }

    @Transactional
    fun delete(
        userId: String,
        id: UUID,
    ) {
        database
            .sql("DELETE FROM progress_photos WHERE id = :id AND user_id = :user")
            .param("id", id)
            .param("user", userId)
            .update()
    }

    @Transactional
    fun share(
        userId: String,
        shared: Boolean,
    ) {
        database
            .sql(
                "INSERT INTO progress_photo_sharing (user_id, shared_with_coach) VALUES (:user, :shared) " +
                    "ON CONFLICT (user_id) DO UPDATE SET shared_with_coach = EXCLUDED.shared_with_coach",
            ).param("user", userId)
            .param("shared", shared)
            .update()
    }

    private fun ownerOf(id: UUID): String? =
        database
            .sql("SELECT user_id FROM progress_photos WHERE id = :id")
            .param("id", id)
            .query(String::class.java)
            .optional()
            .orElse(null)

    private fun isShared(userId: String): Boolean =
        database
            .sql("SELECT COUNT(*) FROM progress_photo_sharing WHERE user_id = :user AND shared_with_coach")
            .param("user", userId)
            .query(Long::class.java)
            .single() > 0

    private fun isCoach(
        coachId: String,
        studentId: String,
    ): Boolean =
        database
            .sql(
                "SELECT COUNT(*) FROM coach_student_links WHERE coach_id = :coach AND student_id = :student " +
                    "AND status = 'ACTIVE' AND can_view_progress",
            ).param("coach", coachId)
            .param("student", studentId)
            .query(Long::class.java)
            .single() > 0
}
