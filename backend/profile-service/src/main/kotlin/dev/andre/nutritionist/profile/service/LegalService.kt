package dev.andre.nutritionist.profile.service

import dev.andre.nutritionist.profile.persistence.entity.LegalAcceptanceEntity
import dev.andre.nutritionist.profile.persistence.entity.LegalAcceptanceKey
import dev.andre.nutritionist.profile.persistence.repository.LegalAcceptanceRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Хранит факт принятия соглашения и согласия на обработку данных: кто, какую версию и когда. */
@Service
class LegalService(
    private val acceptances: LegalAcceptanceRepository,
) {
    @Transactional
    fun accept(
        userId: String,
        version: String,
    ) {
        val key = key(userId, version)
        // Время первого принятия не переписывается повторным вызовом.
        if (!acceptances.existsById(key)) acceptances.save(LegalAcceptanceEntity(key))
    }

    @Transactional(readOnly = true)
    fun isAccepted(
        userId: String,
        version: String,
    ): Boolean = acceptances.existsById(key(userId, version))

    private fun key(
        userId: String,
        version: String,
    ): LegalAcceptanceKey {
        require(version.matches(versionPattern)) { "version must be a date like 2026-12-04" }
        return LegalAcceptanceKey(userId, version)
    }

    private companion object {
        val versionPattern = Regex("\\d{4}-\\d{2}-\\d{2}")
    }
}
