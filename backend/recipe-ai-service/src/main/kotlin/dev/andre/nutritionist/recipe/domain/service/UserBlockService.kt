package dev.andre.nutritionist.recipe.domain.service

import dev.andre.nutritionist.recipe.infrastructure.security.AuthContext
import dev.andre.nutritionist.recipe.persistence.entity.UserBlockEntity
import dev.andre.nutritionist.recipe.persistence.entity.UserBlockKey
import dev.andre.nutritionist.recipe.persistence.repository.CoachStudentLinkRepository
import dev.andre.nutritionist.recipe.persistence.repository.UserBlockRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

private const val MAX_BLOCKS = 500
private const val MAX_USER_ID_LENGTH = 64

/** Чёрный список пользователя. Заблокированный не может стать его тренером или клиентом. */
@Service
class UserBlockService(
    private val blocks: UserBlockRepository,
    private val links: CoachStudentLinkRepository,
    private val coaching: CoachLinkService,
) {
    @Transactional
    fun set(
        targetUserId: String,
        blocked: Boolean,
        auth: AuthContext,
    ): List<String> {
        val caller = auth.requireUserId()
        require(targetUserId.isNotBlank() && targetUserId.length <= MAX_USER_ID_LENGTH) { "user_id must identify a user" }
        require(targetUserId != caller) { "Cannot block yourself" }
        val key = UserBlockKey(caller, targetUserId)
        if (!blocked) {
            blocks.findById(key).ifPresent { blocks.delete(it) }
        } else if (!blocks.existsById(key)) {
            require(blocks.targetsOf(caller).size < MAX_BLOCKS) { "The block list is full" }
            blocks.save(UserBlockEntity(key))
            listOfNotNull(
                links.findByCoachIdAndStudentId(caller, targetUserId),
                links.findByCoachIdAndStudentId(targetUserId, caller),
            ).forEach { coaching.end(it.id, auth) }
        }
        return blocks.targetsOf(caller)
    }

    @Transactional(readOnly = true)
    fun blockedBy(userId: String): List<String> = blocks.targetsOf(userId)
}
