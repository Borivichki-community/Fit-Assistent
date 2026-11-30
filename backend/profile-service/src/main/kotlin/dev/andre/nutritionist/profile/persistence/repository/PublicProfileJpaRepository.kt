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

    @Modifying(clearAutomatically = true)
    @Query(
        value = "UPDATE public_profiles SET username = NULL WHERE username = :username AND user_id <> :userId",
        nativeQuery = true,
    )
    fun releaseUsername(
        @Param("username") username: String,
        @Param("userId") userId: String,
    )

    /** Контакты для поиска; отсутствующее значение остаётся прежним. */
    @Modifying(clearAutomatically = true)
    @Query(
        value = """
            UPDATE public_profiles SET
                username = COALESCE(CAST(:username AS VARCHAR), username),
                email = COALESCE(CAST(:email AS VARCHAR), email)
            WHERE user_id = :userId
        """,
        nativeQuery = true,
    )
    fun updateContacts(
        @Param("userId") userId: String,
        @Param("username") username: String?,
        @Param("email") email: String?,
    )

    /** Анкета тренера; отсутствующее значение остаётся прежним. */
    @Modifying(clearAutomatically = true)
    @Query(
        value = """
            UPDATE public_profiles SET
                offers_coaching = COALESCE(CAST(:offers AS BOOLEAN), offers_coaching),
                coaching_about = COALESCE(CAST(:about AS VARCHAR), coaching_about)
            WHERE user_id = :userId
        """,
        nativeQuery = true,
    )
    fun updateCoachCard(
        @Param("userId") userId: String,
        @Param("offers") offers: Boolean?,
        @Param("about") about: String?,
    )

    /** Открытые профили тренеров после указанного, по имени. */
    @Query(
        value = """
            SELECT * FROM public_profiles
            WHERE offers_coaching AND is_open AND user_id <> :caller
                AND (display_name, user_id) > (:afterName, :afterId)
            ORDER BY display_name, user_id
            LIMIT :size
        """,
        nativeQuery = true,
    )
    fun findCoaches(
        @Param("caller") caller: String,
        @Param("afterName") afterName: String,
        @Param("afterId") afterId: String,
        @Param("size") size: Int,
    ): List<PublicProfileEntity>

    fun findTop10ByUsernameStartingWithAndUserIdNotOrderByUsername(
        prefix: String,
        userId: String,
    ): List<PublicProfileEntity>

    fun findTop10ByEmailAndUserIdNot(
        email: String,
        userId: String,
    ): List<PublicProfileEntity>
}
