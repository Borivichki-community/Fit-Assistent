package dev.andre.nutritionist.data.local

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.RecipeAuthorType

/**
 * Системные упражнения на телефоне — те же, что засеяны на сервере (changeset 010, те же id). С ними каталог
 * упражнений работает с первого запуска и без связи; ответ сервера потом обновляет карточки.
 */
object ExerciseSeed {
    private fun system(
        n: String,
        title: String,
        kind: ExerciseKind,
        muscle: String,
        met: Double,
        sets: Int,
        reps: Int,
        minutes: Int,
        description: String,
    ) = ExerciseCard(
        id = ExerciseCardId("40000000-0000-0000-0000-0000000000$n"),
        title = title,
        kind = kind,
        muscleGroup = muscle,
        description = description,
        met = met,
        defaultSets = sets,
        defaultReps = reps,
        defaultMinutes = minutes,
        authorType = RecipeAuthorType.SYSTEM,
        visibility = ContentVisibility.PUBLIC,
        version = 1L,
    )

    val cards: List<ExerciseCard> = listOf(
        system("01", "Приседания со штангой", ExerciseKind.STRENGTH, "Ноги", 5.0, 4, 8, 0, "Базовое упражнение на ноги и ягодицы."),
        system("02", "Жим штанги лёжа", ExerciseKind.STRENGTH, "Грудь", 5.0, 4, 8, 0, "Базовое упражнение на грудь, плечи и трицепс."),
        system("03", "Становая тяга", ExerciseKind.STRENGTH, "Спина", 6.0, 3, 5, 0, "Тяга штанги с пола: спина, ягодицы, задняя поверхность бедра."),
        system("04", "Подтягивания", ExerciseKind.STRENGTH, "Спина", 8.0, 4, 8, 0, "Упражнение с весом тела на широчайшие и бицепс."),
        system("05", "Отжимания", ExerciseKind.STRENGTH, "Грудь", 3.8, 3, 15, 0, "Упражнение с весом тела на грудь и трицепс."),
        system("06", "Жим гантелей сидя", ExerciseKind.STRENGTH, "Плечи", 5.0, 3, 10, 0, "Упражнение на дельтовидные мышцы."),
        system("07", "Выпады с гантелями", ExerciseKind.STRENGTH, "Ноги", 5.0, 3, 10, 0, "Упражнение на ноги и баланс."),
        system("08", "Планка", ExerciseKind.MOBILITY, "Пресс", 3.8, 3, 0, 1, "Статическое упражнение на мышцы кора."),
        system("09", "Бег", ExerciseKind.CARDIO, "Всё тело", 9.8, 0, 0, 30, "Кардио в среднем темпе."),
        system("10", "Ходьба быстрым шагом", ExerciseKind.CARDIO, "Всё тело", 4.3, 0, 0, 40, "Лёгкое кардио на каждый день."),
        system("11", "Велотренажёр", ExerciseKind.CARDIO, "Ноги", 7.0, 0, 0, 30, "Кардио без нагрузки на суставы."),
        system("12", "Растяжка всего тела", ExerciseKind.MOBILITY, "Всё тело", 2.3, 0, 0, 15, "Растяжка после тренировки."),
    )
}
