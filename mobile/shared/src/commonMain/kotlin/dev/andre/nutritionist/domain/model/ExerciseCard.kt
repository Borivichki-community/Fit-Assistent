package dev.andre.nutritionist.domain.model

/** Вид упражнения: от него зависит, что записывается — подходы с весом или минуты. */
enum class ExerciseKind { STRENGTH, CARDIO, MOBILITY }

/**
 * Карточка упражнения: как карточка блюда — своя, системная или из сообщества, публикуется, копируется,
 * получает отметки и фото. [met] — энергозатраты упражнения для расчёта калорий.
 */
data class ExerciseCard(
    val id: ExerciseCardId,
    val title: String,
    val kind: ExerciseKind = ExerciseKind.STRENGTH,
    val muscleGroup: String = "",
    val description: String = "",
    val instructions: String = "",
    val met: Double = DEFAULT_MET,
    val defaultSets: Int = 0,
    val defaultReps: Int = 0,
    val defaultMinutes: Int = 0,
    val authorType: RecipeAuthorType = RecipeAuthorType.USER,
    val authorId: UserId? = null,
    val originId: ExerciseCardId? = null,
    val visibility: ContentVisibility = ContentVisibility.PRIVATE,
    val likesCount: Int = 0,
    val copiesCount: Int = 0,
    val imageId: ImageId? = null,
    val version: Long = 0L,
    /** Изменения лежат на устройстве и ещё не отправлены на сервер. */
    val isPendingSync: Boolean = false,
    /** Отмечена «нравится» и лежит в избранном. */
    val isFavorite: Boolean = false,
) {
    companion object {
        const val DEFAULT_MET = 5.0
    }
}

/** Один подход: повторы и вес снаряда; вес 0 — упражнение с весом тела. */
data class ExerciseSet(
    val reps: Int,
    val weightKg: Double,
)

/** Откуда искать упражнения в каталоге. */
enum class ExerciseSourceFilter { ALL, SYSTEM, MINE, COMMUNITY }
