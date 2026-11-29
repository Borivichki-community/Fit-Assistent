package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Всё, что пользователь может забрать с собой. */
data class UserDataSnapshot(
    val userId: UserId,
    val exportedAt: Instant,
    val profile: Profile?,
    val diary: List<MealRecord>,
    val myRecipes: List<Recipe>,
    val favoriteRecipes: List<Recipe>,
    val favoriteProducts: List<Product>,
    val mealPlans: List<MealPlanTemplate>,
    /** false, если планы не удалось получить с сервера. */
    val mealPlansIncluded: Boolean,
)

class ExportUserDataUseCase(
    private val profileRepository: ProfileRepository,
    private val diaryRepository: DiaryRepository,
    private val recipeCatalogRepository: RecipeCatalogRepository,
    private val recipeRepository: RecipeRepository,
    private val catalogRepository: CatalogRepository,
    private val ownedMealPlans: PlaceFoodInMealPlansUseCase,
    private val dispatchers: CoroutineDispatchers,
    private val clock: Clock = Clock.System,
) {
    suspend operator fun invoke(userId: UserId): Result<UserDataSnapshot> = withContext(dispatchers.io) {
        runCatching {
            // Планы живут на сервере: без сети выгружаем остальное и честно отмечаем пропуск.
            val plans = ownedMealPlans.ownedPlans(userId)
            UserDataSnapshot(
                userId = userId,
                exportedAt = clock.now(),
                profile = profileRepository.observeProfile(userId).first(),
                diary = diaryRepository.getDailyRecords(0L, Long.MAX_VALUE).getOrThrow(),
                myRecipes = recipeCatalogRepository.observeMyRecipes().first()
                    .filter { it.authorId == null || it.authorId == userId },
                favoriteRecipes = recipeRepository.observeSavedRecipes().first(),
                favoriteProducts = catalogRepository.observeFavoriteProducts().first(),
                mealPlans = plans.getOrDefault(emptyList()),
                mealPlansIncluded = plans.isSuccess,
            )
        }.onFailure { if (it is CancellationException) throw it }
    }
}
