package dev.andre.nutritionist.presentation.coachcard

import dev.andre.nutritionist.domain.model.CoachCover
import dev.andre.nutritionist.domain.model.CoverGradient
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef

/** Фон шапки карточки тренера для экрана: готовый градиент или картинка (берётся как фото профиля). */
sealed interface CoachCoverUi {
    data class Gradient(val gradient: CoverGradient) : CoachCoverUi

    data class Picture(val photo: PhotoRef) : CoachCoverUi
}

fun CoachCover.toUi(): CoachCoverUi = when (this) {
    is CoachCover.Gradient -> CoachCoverUi.Gradient(gradient)
    // Картинку шапки сервер отдаёт тем же запросом, что и фото профиля.
    is CoachCover.Picture -> CoachCoverUi.Picture(PhotoRef(PhotoKind.AVATAR, imageId))
}
