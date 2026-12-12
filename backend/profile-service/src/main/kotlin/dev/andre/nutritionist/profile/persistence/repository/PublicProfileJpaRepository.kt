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
                coaching_about = COALESCE(CAST(:about AS VARCHAR), coaching_about),
                coach_city = COALESCE(CAST(:city AS VARCHAR), coach_city),
                coach_gym = COALESCE(CAST(:gym AS VARCHAR), coach_gym),
                plans_only = COALESCE(CAST(:plansOnly AS BOOLEAN), plans_only),
                home_visits = COALESCE(CAST(:homeVisits AS BOOLEAN), home_visits),
                private_trainer = COALESCE(CAST(:privateTrainer AS BOOLEAN), private_trainer)
            WHERE user_id = :userId
        """,
        nativeQuery = true,
    )
    fun updateCoachCard(
        @Param("userId") userId: String,
        @Param("offers") offers: Boolean?,
        @Param("about") about: String?,
        @Param("city") city: String?,
        @Param("gym") gym: String?,
        @Param("plansOnly") plansOnly: Boolean?,
        @Param("homeVisits") homeVisits: Boolean?,
        @Param("privateTrainer") privateTrainer: Boolean?,
    )

    /** Фон шапки карточки тренера. */
    @Modifying(clearAutomatically = true)
    @Query(
        value = "UPDATE public_profiles SET coach_cover = :cover WHERE user_id = :userId",
        nativeQuery = true,
    )
    fun updateCoachCover(
        @Param("userId") userId: String,
        @Param("cover") cover: String,
    )

    /** Открытые профили тренеров после указанного, по имени; [city] и [gym] — строчными буквами. */
    @Query(
        value = """
            SELECT * FROM public_profiles
            WHERE offers_coaching AND is_open AND user_id <> :caller
                AND (:city = '' OR strpos(lower(coach_city), :city) > 0)
                AND (:gym = '' OR strpos(lower(coach_gym), :gym) > 0)
                AND (plans_only OR NOT CAST(:plansOnly AS BOOLEAN))
                AND (home_visits OR NOT CAST(:homeVisits AS BOOLEAN))
                AND (private_trainer OR NOT CAST(:privateTrainer AS BOOLEAN))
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
        @Param("city") city: String,
        @Param("gym") gym: String,
        @Param("plansOnly") plansOnly: Boolean,
        @Param("homeVisits") homeVisits: Boolean,
        @Param("privateTrainer") privateTrainer: Boolean,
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
