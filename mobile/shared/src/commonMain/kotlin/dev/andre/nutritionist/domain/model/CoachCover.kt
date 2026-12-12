package dev.andre.nutritionist.domain.model

/** Готовые фоны шапки карточки тренера; цвета рисует телефон, сервер хранит только ключ. */
enum class CoverGradient(val key: String) {
    EMERALD("emerald"),
    SUNSET("sunset"),
    OCEAN("ocean"),
    BERRY("berry"),
    FOREST("forest"),
}

/** Фон шапки карточки тренера. */
sealed interface CoachCover {
    data class Gradient(val gradient: CoverGradient) : CoachCover

    /** Своя картинка тренера; пока она только на телефоне, у неё временный номер (pending-…). */
    data class Picture(val imageId: ImageId) : CoachCover

    companion object {
        /** Фон, который был у всех до выбора: изумрудный. */
        val Default: CoachCover = Gradient(CoverGradient.EMERALD)

        private const val GRADIENT = "gradient:"
        private const val IMAGE = "image:"

        /** Неизвестное значение (новый градиент с более нового сервера) показывается обычным фоном. */
        fun decode(raw: String): CoachCover {
            val value = raw.trim()
            return when {
                value.startsWith(IMAGE) -> value.removePrefix(IMAGE).takeIf { it.isNotBlank() }
                    ?.let { Picture(ImageId(it)) } ?: Default
                value.startsWith(GRADIENT) -> CoverGradient.entries
                    .firstOrNull { it.key == value.removePrefix(GRADIENT) }
                    ?.let(::Gradient) ?: Default
                else -> Default
            }
        }

        fun encode(cover: CoachCover): String = when (cover) {
            is Gradient -> GRADIENT + cover.gradient.key
            is Picture -> IMAGE + cover.imageId.raw
        }
    }
}
