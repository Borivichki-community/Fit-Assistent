package dev.andre.nutritionist.presentation.photo

import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.model.UserId

/** Состояние редактора фото одной карточки: продукта, рецепта или своего профиля. */
data class PhotoState(
    val target: PhotoTarget? = null,
    /** Идентификатор, с которым карточку передал экран; повторная передача не отменяет загрузку. */
    val boundImageId: ImageId? = null,
    val content: Content = Content.Ready(null),
) {
    sealed interface Content {
        data object Loading : Content
        data class Ready(val imageId: ImageId?) : Content
        data class Uploading(val previous: ImageId?) : Content
    }

    val currentImageId: ImageId?
        get() = when (content) {
            Content.Loading -> null
            is Content.Ready -> content.imageId
            is Content.Uploading -> content.previous
        }
}

sealed interface PhotoEvent {
    sealed interface Ui : PhotoEvent {
        data class Bound(val target: PhotoTarget, val imageId: ImageId?) : Ui
        data class ProfileOpened(val userId: UserId) : Ui
        data class Picked(val sourceUri: String) : Ui
        data object RemoveClicked : Ui
    }

    sealed interface Internal : PhotoEvent {
        data class AvatarLoaded(val userId: UserId, val imageId: ImageId?) : Internal
        data class PendingFound(val target: PhotoTarget, val imageId: ImageId?) : Internal
        data class Uploaded(val target: PhotoTarget, val imageId: ImageId?) : Internal
        data class Failed(val target: PhotoTarget, val message: String) : Internal
    }
}

sealed interface PhotoCommand {
    data class LoadAvatar(val userId: UserId) : PhotoCommand
    data class LoadPending(val target: PhotoTarget) : PhotoCommand
    data class DiscardDraft(val target: PhotoTarget) : PhotoCommand
    /** Фото новой карточки переезжает на сохранённую и отправляется. */
    data class AdoptDraft(val draft: PhotoTarget, val target: PhotoTarget) : PhotoCommand
    data class Upload(val target: PhotoTarget, val sourceUri: String) : PhotoCommand
    data class Remove(val target: PhotoTarget) : PhotoCommand
}

sealed interface PhotoNews {
    data class Changed(val target: PhotoTarget, val imageId: ImageId?) : PhotoNews
    data class ShowMessage(val message: String) : PhotoNews
}

data class PhotoUiState(
    val photo: PhotoRef? = null,
    val canEdit: Boolean = false,
    val canRemove: Boolean = false,
    val isBusy: Boolean = false,
)
