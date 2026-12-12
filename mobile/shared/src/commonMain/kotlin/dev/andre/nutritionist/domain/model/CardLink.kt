package dev.andre.nutritionist.domain.model

private val CARD_ID = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,127}")

/** Карточка, на которую можно дать ссылку и открыть её в приложении. */
sealed interface CardLink {
    val rawId: String

    /**
     * Карточка есть на сервере: черновику и созданной без сети ссылку дать нельзя.
     * Идентификатор уходит в маршрут приложения, поэтому посторонние знаки не принимаются.
     */
    val isOnServer: Boolean
        get() = CARD_ID.matches(rawId) && !rawId.startsWith("local-") && rawId != DRAFT_CARD_ID

    data class OfProduct(val id: ProductId) : CardLink {
        override val rawId: String get() = id.raw
    }

    data class OfRecipe(val id: RecipeId) : CardLink {
        override val rawId: String get() = id.raw
    }

    data class OfProfile(val id: UserId) : CardLink {
        override val rawId: String get() = id.raw
    }

    data class OfPlan(val id: MealPlanTemplateId) : CardLink {
        override val rawId: String get() = id.raw
    }

    data class OfExercise(val id: ExerciseCardId) : CardLink {
        override val rawId: String get() = id.raw
    }
}

/**
 * Вид ссылки на карточку. Без домена это ссылка своей схемы приложения; с доменом —
 * обычная https-ссылка, которую открывают мессенджеры. Старые ссылки своей схемы читаются всегда.
 */
class CardLinkFormat(domain: String = "") {

    private val domain = domain.trim().trimEnd('/').lowercase()

    /** null — карточки нет на сервере, ссылка никому не откроется. */
    fun url(link: CardLink): String? {
        if (!link.isOnServer) return null
        val prefix = if (domain.isEmpty()) APP_PREFIX else "https://$domain/"
        return "$prefix${kindOf(link)}/${link.rawId}"
    }

    /** Разбирает только свои ссылки: чужой адрес или лишние части пути дают null. */
    fun parse(url: String): CardLink? {
        val clean = url.trim().substringBefore('#').substringBefore('?')
        val prefix = listOfNotNull(APP_PREFIX, "https://$domain/".takeIf { domain.isNotEmpty() })
            .firstOrNull { clean.startsWith(it, ignoreCase = true) }
            ?: return null
        val parts = clean.drop(prefix.length).trimEnd('/').split('/')
        if (parts.size != 2) return null
        val (kind, id) = parts
        val link = when (kind) {
            PRODUCT -> CardLink.OfProduct(ProductId(id))
            RECIPE -> CardLink.OfRecipe(RecipeId(id))
            PROFILE -> CardLink.OfProfile(UserId(id))
            PLAN -> CardLink.OfPlan(MealPlanTemplateId(id))
            EXERCISE -> CardLink.OfExercise(ExerciseCardId(id))
            else -> null
        }
        return link?.takeIf { it.isOnServer }
    }

    private fun kindOf(link: CardLink): String = when (link) {
        is CardLink.OfProduct -> PRODUCT
        is CardLink.OfRecipe -> RECIPE
        is CardLink.OfProfile -> PROFILE
        is CardLink.OfPlan -> PLAN
        is CardLink.OfExercise -> EXERCISE
    }

    companion object {
        const val APP_SCHEME = "fitassistant"
        const val APP_HOST = "card"
        private const val APP_PREFIX = "$APP_SCHEME://$APP_HOST/"
        private const val PRODUCT = "product"
        private const val RECIPE = "recipe"
        private const val PROFILE = "user"
        private const val PLAN = "plan"
        private const val EXERCISE = "exercise"
    }
}
