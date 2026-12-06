package dev.andre.nutritionist.profile.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant

/** Нормы, которые тренер назначил клиенту; у клиента без назначения строки нет. */
@Entity
@Table(name = "coach_client_targets")
class CoachClientTargetsEntity(
    @Id
    @Column(name = "client_id", nullable = false, length = 64)
    val clientId: String = "",
    @Column(name = "coach_id", nullable = false, length = 64)
    var coachId: String = "",
    @Column(name = "target_calories", nullable = false)
    var targetCalories: Int = 0,
    @Column(name = "target_proteins_grams", nullable = false)
    var targetProteinsGrams: BigDecimal = BigDecimal.ZERO,
    @Column(name = "target_fats_grams", nullable = false)
    var targetFatsGrams: BigDecimal = BigDecimal.ZERO,
    @Column(name = "target_carbs_grams", nullable = false)
    var targetCarbsGrams: BigDecimal = BigDecimal.ZERO,
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
)
