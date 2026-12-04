package dev.andre.nutritionist.recipe.persistence.repository

import dev.andre.nutritionist.recipe.persistence.entity.UserBlockEntity
import dev.andre.nutritionist.recipe.persistence.entity.UserBlockKey
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface UserBlockRepository : JpaRepository<UserBlockEntity, UserBlockKey> {
    @Query("SELECT b.id.targetUserId FROM UserBlockEntity b WHERE b.id.ownerId = :ownerId ORDER BY b.createdAt DESC")
    fun targetsOf(
        @Param("ownerId") ownerId: String,
    ): List<String>
}
