package dev.andre.nutritionist.recipe.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.io.Serializable
import java.time.Instant

@Embeddable
data class UserBlockKey(
    @Column(name = "owner_id", nullable = false, length = 64)
    val ownerId: String = "",
    @Column(name = "target_user_id", nullable = false, length = 64)
    val targetUserId: String = "",
) : Serializable

@Entity
@Table(name = "user_blocks")
class UserBlockEntity(
    @EmbeddedId
    val id: UserBlockKey = UserBlockKey(),
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
)
