package dev.andre.nutritionist.domain.settings

import dev.andre.nutritionist.domain.model.MealPlanTemplateId

/**
 * Локальные настройки приложения на этом устройстве.
 * Секреты и токены здесь не хранятся.
 */
data class AppSettings(
    val activeMealPlanId: MealPlanTemplateId? = null,
)
