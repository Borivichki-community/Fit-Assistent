package dev.andre.nutritionist.profile.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Своя картинка тренера для шапки карточки; содержимое читается только по запросу самой картинки. */
@Entity
@Table(name = "profile_coach_covers")
class ProfileCoachCoverEntity(
    @Id
    @Column(name = "user_id", nullable = false, length = 64)
    val userId: String,
    @Column(name = "image_id", nullable = false)
    var imageId: UUID, // mutable by design: JPA managed entity
    @Column(name = "content", nullable = false)
    var content: ByteArray, // mutable by design: JPA managed entity
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(), // mutable by design: JPA managed entity
)
