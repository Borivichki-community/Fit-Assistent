package dev.andre.nutritionist.profile.persistence.repository

import dev.andre.nutritionist.profile.persistence.entity.LegalAcceptanceEntity
import dev.andre.nutritionist.profile.persistence.entity.LegalAcceptanceKey
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface LegalAcceptanceRepository : JpaRepository<LegalAcceptanceEntity, LegalAcceptanceKey>
