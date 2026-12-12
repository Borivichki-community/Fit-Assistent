package dev.andre.nutritionist.profile.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/** Изменяется только запросом upsert из репозитория. */
@Entity
@Table(name = "public_profiles")
class PublicProfileEntity(
    @Id
    @Column(name = "user_id", nullable = false, length = 64)
    val userId: String,
    @Column(name = "display_name", nullable = false, length = 120)
    val displayName: String,
    @Column(name = "is_open", nullable = false)
    val isOpen: Boolean,
    @Column(name = "updated_at", nullable = false)
    val updatedAt: Instant,
    @Column(name = "username", length = 30)
    val username: String? = null,
    @Column(name = "email", length = 255)
    val email: String? = null,
    @Column(name = "offers_coaching", nullable = false)
    val offersCoaching: Boolean = false,
    @Column(name = "coaching_about", nullable = false, length = 1000)
    val coachingAbout: String = "",
    @Column(name = "coach_city", nullable = false, length = 80)
    val coachCity: String = "",
    @Column(name = "coach_gym", nullable = false, length = 120)
    val coachGym: String = "",
    @Column(name = "plans_only", nullable = false)
    val plansOnly: Boolean = false,
    @Column(name = "home_visits", nullable = false)
    val homeVisits: Boolean = false,
    @Column(name = "private_trainer", nullable = false)
    val privateTrainer: Boolean = false,
    @Column(name = "coach_cover", nullable = false, length = 80)
    val coachCover: String = "",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PublicProfileEntity) return false
        return userId == other.userId
    }

    override fun hashCode(): Int = userId.hashCode()
}
