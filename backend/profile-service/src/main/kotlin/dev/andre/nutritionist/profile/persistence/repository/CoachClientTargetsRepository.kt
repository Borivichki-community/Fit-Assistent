package dev.andre.nutritionist.profile.persistence.repository

import dev.andre.nutritionist.profile.persistence.entity.CoachClientTargetsEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface CoachClientTargetsRepository : JpaRepository<CoachClientTargetsEntity, String>
