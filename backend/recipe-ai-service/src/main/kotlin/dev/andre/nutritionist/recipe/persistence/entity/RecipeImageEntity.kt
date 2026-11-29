package dev.andre.nutritionist.recipe.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Photo bytes live apart so that recipe search never reads them. */
@Entity
@Table(name = "recipe_images")
class RecipeImageEntity(
    @Id
    @Column(name = "recipe_id", nullable = false)
    val recipeId: UUID,
    @Column(name = "content", nullable = false)
    var content: ByteArray, // mutable by design: JPA managed entity
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(), // mutable by design: JPA managed entity
)
