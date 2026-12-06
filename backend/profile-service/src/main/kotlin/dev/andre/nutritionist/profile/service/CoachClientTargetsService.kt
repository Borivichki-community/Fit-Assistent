package dev.andre.nutritionist.profile.service

import dev.andre.nutritionist.profile.persistence.entity.CoachClientTargetsEntity
import dev.andre.nutritionist.profile.persistence.repository.CoachClientTargetsRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant

/** Нормы клиента, назначенные тренером. Они показываются вместо расчётных, не меняя сам профиль. */
@Service
class CoachClientTargetsService(
    private val targets: CoachClientTargetsRepository,
) {
    @Transactional(readOnly = true)
    fun find(clientId: String): CoachClientTargetsEntity? = targets.findById(clientId).orElse(null)

    @Transactional
    fun assign(
        clientId: String,
        coachId: String,
        calories: Int,
        proteinsGrams: Double,
        fatsGrams: Double,
        carbsGrams: Double,
    ): CoachClientTargetsEntity {
        require(calories in MIN_CALORIES..MAX_CALORIES) { "calories must be between $MIN_CALORIES and $MAX_CALORIES" }
        val macros = listOf(proteinsGrams, fatsGrams, carbsGrams).map(::grams)
        val entity = targets.findById(clientId).orElseGet { CoachClientTargetsEntity(clientId = clientId) }
        entity.coachId = coachId
        entity.targetCalories = calories
        entity.targetProteinsGrams = macros[0]
        entity.targetFatsGrams = macros[1]
        entity.targetCarbsGrams = macros[2]
        entity.updatedAt = Instant.now()
        return targets.save(entity)
    }

    /** Возвращает автоматический расчёт; повторный вызов ничего не меняет. */
    @Transactional
    fun reset(clientId: String) {
        if (targets.existsById(clientId)) targets.deleteById(clientId)
    }

    private fun grams(value: Double): BigDecimal {
        require(value.isFinite() && value in 0.0..MAX_GRAMS) { "macros must be between 0 and $MAX_GRAMS grams" }
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
    }

    companion object {
        const val MIN_CALORIES = 800
        const val MAX_CALORIES = 6000
        const val MAX_GRAMS = 1000.0
    }
}
