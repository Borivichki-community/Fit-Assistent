package dev.andre.nutritionist.domain.model

/** Чьё это фото: определяет, какой сервис его хранит. */
enum class PhotoKind {
    PRODUCT,
    RECIPE,
    AVATAR,
}

/** Ссылка на неизменяемое фото: для нового содержимого сервер выдаёт новый идентификатор. */
data class PhotoRef(
    val kind: PhotoKind,
    val id: ImageId,
)

/** Карточка, фото которой меняет пользователь. */
sealed interface PhotoTarget {
    val kind: PhotoKind

    data class OfProduct(val id: ProductId) : PhotoTarget {
        override val kind: PhotoKind get() = PhotoKind.PRODUCT
    }

    data class OfRecipe(val id: RecipeId) : PhotoTarget {
        override val kind: PhotoKind get() = PhotoKind.RECIPE
    }

    /** Фото текущего пользователя. */
    data class OfUser(val id: UserId) : PhotoTarget {
        override val kind: PhotoKind get() = PhotoKind.AVATAR
    }
}
