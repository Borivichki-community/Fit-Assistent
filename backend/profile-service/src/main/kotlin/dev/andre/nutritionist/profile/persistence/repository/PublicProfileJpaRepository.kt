package dev.andre.nutritionist.profile.persistence.repository

import dev.andre.nutritionist.profile.persistence.entity.PublicProfileEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface PublicProfileJpaRepository : JpaRepository<PublicProfileEntity, String> {
    /** Атомарный upsert: отсутствующие поля сохраняют прежние значения. */
    @Modifying(clearAutomatically = true)
    @Query(
        value = """
            INSERT INTO public_profiles (user_id, display_name, is_open, updated_at)
            VALUES (:userId, COALESCE(CAST(:displayName AS VARCHAR), ''), COALESCE(CAST(:isOpen AS BOOLEAN), TRUE), now())
            ON CONFLICT (user_id) DO UPDATE SET
                display_name = COALESCE(CAST(:displayName AS VARCHAR), public_profiles.display_name),
                is_open = COALESCE(CAST(:isOpen AS BOOLEAN), public_profiles.is_open),
                updated_at = now()
        """,
        nativeQuery = true,
    )
    fun upsert(
        @Param("userId") userId: String,
        @Param("displayName") displayName: String?,
        @Param("isOpen") isOpen: Boolean?,
    )
}
