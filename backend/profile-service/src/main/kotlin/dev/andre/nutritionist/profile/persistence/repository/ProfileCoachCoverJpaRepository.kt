package dev.andre.nutritionist.profile.persistence.repository

import dev.andre.nutritionist.profile.persistence.entity.ProfileCoachCoverEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface ProfileCoachCoverJpaRepository : JpaRepository<ProfileCoachCoverEntity, String> {
    fun findFirstByImageId(imageId: UUID): ProfileCoachCoverEntity?
}
