package dev.andre.nutritionist.android.health

import androidx.health.connect.client.records.ExerciseSessionRecord

/** Названия самых частых видов тренировок; остальные показываются как «Тренировка». */
internal object WorkoutTitles {
    fun of(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Бег"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Ходьба"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Велосипед"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Плавание"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Йога"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Поход"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Силовая тренировка"
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Танцы"
        else -> "Тренировка"
    }
}
