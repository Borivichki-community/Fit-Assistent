package dev.andre.nutritionist.recipe

import dev.andre.nutritionist.recipe.domain.service.DayMeasurements
import dev.andre.nutritionist.recipe.domain.service.PhotoPose
import dev.andre.nutritionist.recipe.domain.service.ProgressPhotoService
import dev.andre.nutritionist.recipe.domain.service.ProgressService
import dev.andre.nutritionist.recipe.domain.service.StoredProgressPhoto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Base64
import java.util.UUID

class ProgressIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var progress: ProgressService

    @Autowired
    private lateinit var photos: ProgressPhotoService

    @Autowired
    private lateinit var database: JdbcClient

    @Test
    fun `a coach sees progress photos only while the client allows it`() {
        val client = "photo-${UUID.randomUUID().toString().take(8)}"
        val coach = "coach-${UUID.randomUUID().toString().take(8)}"
        val photo = StoredProgressPhoto(UUID.randomUUID(), LocalDate.of(2026, 12, 4), PhotoPose.FRONT)
        val image = Base64.getDecoder().decode(TINY_PNG)

        photos.add(client, photo, image)
        photos.add(client, photo, image)

        assertEquals(listOf(photo), photos.album(client, client).photos)
        assertThrows(SecurityException::class.java) { photos.album(coach, client) }
        assertThrows(SecurityException::class.java) { photos.add(coach, photo, image) }
        database
            .sql(
                "INSERT INTO coach_student_links (id, coach_id, student_id, status, can_view_diary, can_view_progress, " +
                    "created_at, updated_at) VALUES (:id, :coach, :student, 'ACTIVE', TRUE, TRUE, now(), now())",
            ).param("id", UUID.randomUUID())
            .param("coach", coach)
            .param("student", client)
            .update()
        assertEquals(emptyList<StoredProgressPhoto>(), photos.album(coach, client).photos)
        assertThrows(NoSuchElementException::class.java) { photos.content(coach, photo.id) }

        photos.share(client, true)
        assertEquals(listOf(photo), photos.album(coach, client).photos)
        assertEquals(true, photos.content(coach, photo.id).isNotEmpty())
        photos.delete(coach, photo.id)
        assertEquals(listOf(photo), photos.album(client, client).photos)

        photos.share(client, false)
        assertThrows(NoSuchElementException::class.java) { photos.content(coach, photo.id) }
        photos.delete(client, photo.id)
        assertEquals(emptyList<StoredProgressPhoto>(), photos.album(client, client).photos)
    }

    @Test
    fun `a day is saved once, replaced and removed, and hidden from strangers`() {
        val user = "progress-${UUID.randomUUID().toString().take(8)}"
        val day = LocalDate.of(2026, 11, 30)

        progress.save(user, DayMeasurements(day, weightKg = BigDecimal("74.50")))
        progress.save(user, DayMeasurements(day, weightKg = BigDecimal("74.00"), comment = "утро"))

        val saved = progress.list(user, user, day.minusDays(1), day).single()
        assertEquals(0, BigDecimal("74.00").compareTo(saved.weightKg))
        assertEquals("утро", saved.comment)
        assertThrows(SecurityException::class.java) { progress.list("stranger", user, day, day) }

        progress.save(user, DayMeasurements(day))
        assertEquals(emptyList<DayMeasurements>(), progress.list(user, user, day, day))
    }

    @Test
    fun `a coach reads measurements only after the client opens progress, the diary alone is not enough`() {
        val client = "measure-${UUID.randomUUID().toString().take(8)}"
        val coach = "coach-${UUID.randomUUID().toString().take(8)}"
        val day = LocalDate.of(2026, 11, 30)
        progress.save(client, DayMeasurements(day, weightKg = BigDecimal("74.50")))
        database
            .sql(
                "INSERT INTO coach_student_links (id, coach_id, student_id, status, can_view_diary, can_view_progress, " +
                    "created_at, updated_at) VALUES (:id, :coach, :student, 'ACTIVE', TRUE, FALSE, now(), now())",
            ).param("id", UUID.randomUUID())
            .param("coach", coach)
            .param("student", client)
            .update()

        assertThrows(SecurityException::class.java) { progress.list(coach, client, day, day) }

        database
            .sql("UPDATE coach_student_links SET can_view_progress = TRUE WHERE coach_id = :coach")
            .param("coach", coach)
            .update()
        assertEquals(1, progress.list(coach, client, day, day).size)
    }

    private companion object {
        const val TINY_PNG =
            "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAE0lEQVR4nGP4z8DwnwGM/zMwAAAf7gP9NRsAMwAAAABJRU5ErkJggg=="
    }
}
