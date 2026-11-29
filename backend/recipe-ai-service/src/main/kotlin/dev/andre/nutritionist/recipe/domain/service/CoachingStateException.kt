package dev.andre.nutritionist.recipe.domain.service

/** Действие не подходит к текущему состоянию связи, назначения или оплаты. */
class CoachingStateException(
    message: String,
) : IllegalStateException(message)
