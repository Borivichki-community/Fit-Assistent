package dev.andre.nutritionist.recipe.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/** A request for the trusted profile; the administrator decides by changing [state]. */
@Entity
@Table(name = "trusted_authors")
class TrustedAuthorEntity(
    @Id
    @Column(name = "user_id", nullable = false, length = 64)
    val userId: String,
    @Column(name = "state", nullable = false, length = 16)
    var state: String, // mutable by design: JPA managed entity
    @Column(name = "message", length = 500)
    var message: String? = null, // mutable by design: JPA managed entity
    @Column(name = "requested_at", nullable = false)
    var requestedAt: Instant = Instant.now(), // mutable by design: JPA managed entity
    @Column(name = "decided_at")
    var decidedAt: Instant? = null, // mutable by design: JPA managed entity
)
