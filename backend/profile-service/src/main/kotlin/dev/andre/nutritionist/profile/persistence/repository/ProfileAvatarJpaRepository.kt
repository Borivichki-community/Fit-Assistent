package dev.andre.nutritionist.profile.persistence.repository

import dev.andre.nutritionist.profile.persistence.entity.ProfileAvatarEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

/** Идентификатор фото пользователя без самого содержимого. */
interface AvatarReference {
    val userId: String
    val imageId: UUID
}

@Repository
interface ProfileAvatarJpaRepository : JpaRepository<ProfileAvatarEntity, String> {
    @Query("SELECT a.userId AS userId, a.imageId AS imageId FROM ProfileAvatarEntity a WHERE a.userId IN :userIds")
    fun findReferences(
        @Param("userIds") userIds: List<String>,
    ): List<AvatarReference>

    fun findFirstByImageId(imageId: UUID): ProfileAvatarEntity?
}
