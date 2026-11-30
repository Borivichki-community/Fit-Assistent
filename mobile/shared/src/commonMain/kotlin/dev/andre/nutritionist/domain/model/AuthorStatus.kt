package dev.andre.nutritionist.domain.model

/** Заявка на доверенный профиль; [NONE] — пользователь её не подавал. */
enum class TrustedRequestState {
    NONE,
    PENDING,
    APPROVED,
    REJECTED,
}

/** Сколько рецептов опубликовано и сколько ещё разрешено; [publishedLimit] равен null без предела. */
data class AuthorStatus(
    val publishedRecipes: Int,
    val publishedLimit: Int?,
    val request: TrustedRequestState,
)
