package dev.andre.nutritionist.profile.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.io.Serializable
import java.time.Instant

@Embeddable
data class LegalAcceptanceKey(
    @Column(name = "user_id", nullable = false, length = 64)
    val userId: String = "",
    @Column(name = "version", nullable = false, length = 32)
    val version: String = "",
) : Serializable

@Entity
@Table(name = "legal_acceptances")
class LegalAcceptanceEntity(
    @EmbeddedId
    val id: LegalAcceptanceKey = LegalAcceptanceKey(),
    @Column(name = "accepted_at", nullable = false)
    val acceptedAt: Instant = Instant.now(),
)
