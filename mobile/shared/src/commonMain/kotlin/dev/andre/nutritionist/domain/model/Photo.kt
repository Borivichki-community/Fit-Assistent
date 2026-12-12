package dev.andre.nutritionist.domain.model

/** Чьё это фото: определяет, какой сервис его хранит. */
enum class PhotoKind {
    PRODUCT,
    RECIPE,
    AVATAR,
    PROGRESS,
    EXERCISE,
}

/** Ссылка на неизменяемое фото: для нового содержимого сервер выдаёт новый идентификатор. */
data class PhotoRef(
    val kind: PhotoKind,
    val id: ImageId,
)

private const val PENDING_PHOTO_PREFIX = "pending-"

/** Идентификатор фото, которое пока есть только на устройстве. */
fun pendingImageId(content: ByteArray): ImageId =
    ImageId(PENDING_PHOTO_PREFIX + content.contentHashCode().toUInt())

val ImageId.isPendingUpload: Boolean get() = raw.startsWith(PENDING_PHOTO_PREFIX)

/** Номер новой, ещё не сохранённой карточки: её фото живёт на устройстве до сохранения. */
const val DRAFT_CARD_ID = "draft-new"

val PhotoTarget.isDraft: Boolean
    get() = when (this) {
        is PhotoTarget.OfProduct -> id.raw == DRAFT_CARD_ID
        is PhotoTarget.OfRecipe -> id.raw == DRAFT_CARD_ID
        is PhotoTarget.OfUser -> false
        is PhotoTarget.OfExercise -> id.raw == DRAFT_CARD_ID
    }

/** Карточка, фото которой меняет пользователь. */
sealed interface PhotoTarget {
    val kind: PhotoKind

    data class OfProduct(val id: ProductId) : PhotoTarget {
        override val kind: PhotoKind get() = PhotoKind.PRODUCT
    }

    data class OfRecipe(val id: RecipeId) : PhotoTarget {
        override val kind: PhotoKind get() = PhotoKind.RECIPE
    }

    /** Фото карточки упражнения; у новой, ещё не сохранённой карточки — черновое, с [DRAFT_CARD_ID]. */
    data class OfExercise(val id: ExerciseCardId) : PhotoTarget {
        override val kind: PhotoKind get() = PhotoKind.EXERCISE
    }

    /** Фото текущего пользователя. */
    data class OfUser(val id: UserId) : PhotoTarget {
        override val kind: PhotoKind get() = PhotoKind.AVATAR
    }
}
