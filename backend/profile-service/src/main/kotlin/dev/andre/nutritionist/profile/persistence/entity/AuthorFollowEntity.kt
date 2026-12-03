package dev.andre.nutritionist.profile.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.io.Serializable
import java.time.Instant

@Embeddable
data class AuthorFollowKey(
    @Column(name = "follower_id", nullable = false, length = 64)
    val followerId: String,
    @Column(name = "author_id", nullable = false, length = 64)
    val authorId: String,
) : Serializable

@Entity
@Table(name = "author_follows")
class AuthorFollowEntity(
    @EmbeddedId
    val key: AuthorFollowKey,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuthorFollowEntity) return false
        return key == other.key
    }

    override fun hashCode(): Int = key.hashCode()
}
