package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.TrustedAuthorEntity
import dev.andre.nutritionist.recipe.persistence.repository.RecipeRepository
import dev.andre.nutritionist.recipe.persistence.repository.TrustedAuthorRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/** State of the trusted profile request; [NONE] means that the author never asked. */
enum class TrustedState { NONE, PENDING, APPROVED, REJECTED }

data class AuthorStatus(
    val publishedRecipes: Long,
    val state: TrustedState,
) {
    /** Zero means that the profile is trusted and has no limit. */
    val publishedLimit: Int
        get() = if (state == TrustedState.APPROVED) 0 else RecipePublicationRules.UNTRUSTED_LIMIT
}

@Service
class AuthorStatusService(
    private val requests: TrustedAuthorRepository,
    private val recipes: RecipeRepository,
) {
    @Transactional(readOnly = true)
    fun status(auth: AuthContext): AuthorStatus = statusOf(userOf(auth))

    @Transactional
    fun requestTrusted(
        message: String,
        auth: AuthContext,
    ): AuthorStatus {
        val user = userOf(auth)
        val note = message.trim().ifEmpty { null }
        require((note?.length ?: 0) <= MAX_MESSAGE) { "Сообщение для администратора: не длиннее $MAX_MESSAGE символов" }
        val existing = requests.findById(user).orElse(null)
        if (existing == null) {
            requests.save(TrustedAuthorEntity(userId = user, state = TrustedState.PENDING.name, message = note))
        } else if (existing.state == TrustedState.REJECTED.name) {
            existing.state = TrustedState.PENDING.name
            existing.message = note
            existing.requestedAt = Instant.now()
            existing.decidedAt = null
        }
        return statusOf(user)
    }

    private fun statusOf(user: String): AuthorStatus {
        val saved = requests.findById(user).orElse(null)?.state
        return AuthorStatus(
            publishedRecipes = recipes.countByAuthorIdAndVisibility(user, "PUBLIC"),
            state = TrustedState.entries.firstOrNull { it.name == saved } ?: TrustedState.NONE,
        )
    }

    private fun userOf(auth: AuthContext): String = checkNotNull(auth.userId) { "Authentication required" }

    private companion object {
        const val MAX_MESSAGE = 500
    }
}
