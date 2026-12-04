package dev.andre.nutritionist.domain.model

import kotlinx.datetime.LocalDate

enum class ProgressPose { FRONT, SIDE, BACK }

data class ProgressPhoto(val id: ImageId, val day: LocalDate, val pose: ProgressPose)

/** Фото прогресса одного человека; тренеру без разрешения список приходит пустым. */
data class ProgressAlbum(val photos: List<ProgressPhoto> = emptyList(), val sharedWithCoach: Boolean = false)
