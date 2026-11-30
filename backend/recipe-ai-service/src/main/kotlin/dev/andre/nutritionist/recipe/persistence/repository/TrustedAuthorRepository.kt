package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.persistence.entity.TrustedAuthorEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface TrustedAuthorRepository : JpaRepository<TrustedAuthorEntity, String> {
    fun existsByUserIdAndState(
        userId: String,
        state: String,
    ): Boolean
}
