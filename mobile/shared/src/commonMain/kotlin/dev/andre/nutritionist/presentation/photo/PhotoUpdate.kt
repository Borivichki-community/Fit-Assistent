package dev.andre.nutritionist.presentation.photo

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.model.isPendingUpload
import dev.andre.nutritionist.domain.model.isDraft

class PhotoUpdate : DslUpdate<PhotoState, PhotoEvent, PhotoCommand, PhotoNews>() {

    override fun NextBuilder<PhotoState, PhotoCommand, PhotoNews>.update(event: PhotoEvent) {
        when (event) {
            is PhotoEvent.Ui -> onUi(event)
            is PhotoEvent.Internal -> onInternal(event)
        }
    }

    private fun NextBuilder<PhotoState, PhotoCommand, PhotoNews>.onUi(event: PhotoEvent.Ui) {
        when (event) {
            is PhotoEvent.Ui.Bound -> {
                if (event.target == state.target && event.imageId == state.boundImageId) return
                val draft = state.target?.takeIf { it.isDraft }
                if (draft != null && !event.target.isDraft && draft.kind == event.target.kind &&
                    state.currentImageId != null
                ) {
                    val chosen = state.currentImageId
                    state {
                        copy(
                            target = event.target,
                            boundImageId = event.imageId,
                            content = PhotoState.Content.Uploading(chosen),
                        )
                    }
                    commands(PhotoCommand.AdoptDraft(draft, event.target))
                    return
                }
                // Новый редактор начинается без фото, оставшегося от брошенной карточки.
                if (event.target.isDraft && event.target != state.target) {
                    commands(PhotoCommand.DiscardDraft(event.target))
                }
                state {
                    copy(
                        target = event.target,
                        boundImageId = event.imageId,
                        content = PhotoState.Content.Ready(event.imageId),
                    )
                }
                // Неотправленное фото новее того, что прислал сервер вместе с карточкой.
                if (event.target !is PhotoTarget.OfUser && !event.target.isDraft) {
                    commands(PhotoCommand.LoadPending(event.target))
                }
            }

            is PhotoEvent.Ui.ProfileOpened -> {
                val target = PhotoTarget.OfUser(event.userId)
                if (state.content is PhotoState.Content.Uploading) return
                // Повторное открытие профиля обновляет фото, не скрывая уже показанное.
                state {
                    copy(
                        target = target,
                        content = if (this.target == target) content else PhotoState.Content.Loading,
                    )
                }
                commands(PhotoCommand.LoadAvatar(event.userId))
            }

            is PhotoEvent.Ui.Picked -> {
                val target = state.target ?: return
                if (state.content is PhotoState.Content.Uploading) return
                state { copy(content = PhotoState.Content.Uploading(currentImageId)) }
                commands(PhotoCommand.Upload(target, event.sourceUri))
            }

            PhotoEvent.Ui.RemoveClicked -> {
                val target = state.target ?: return
                if (state.content is PhotoState.Content.Uploading || state.currentImageId == null) return
                state { copy(content = PhotoState.Content.Uploading(currentImageId)) }
                commands(PhotoCommand.Remove(target))
            }
        }
    }

    private fun NextBuilder<PhotoState, PhotoCommand, PhotoNews>.onInternal(event: PhotoEvent.Internal) {
        when (event) {
            is PhotoEvent.Internal.AvatarLoaded -> {
                if (state.target != PhotoTarget.OfUser(event.userId)) return
                if (state.content is PhotoState.Content.Uploading) return
                state { copy(content = PhotoState.Content.Ready(event.imageId)) }
            }

            is PhotoEvent.Internal.PendingFound -> {
                if (event.target != state.target || state.content is PhotoState.Content.Uploading) return
                if (event.imageId == state.currentImageId) return
                state { copy(content = PhotoState.Content.Ready(event.imageId)) }
                news(PhotoNews.Changed(event.target, event.imageId))
            }

            is PhotoEvent.Internal.Uploaded -> {
                if (event.target != state.target) return
                state { copy(content = PhotoState.Content.Ready(event.imageId)) }
                news(
                    PhotoNews.Changed(event.target, event.imageId),
                    PhotoNews.ShowMessage(
                        when {
                            event.imageId == null -> "Фото удалено"
                            event.imageId.isPendingUpload ->
                                "Фото сохранено на устройстве и отправится при появлении сети"
                            else -> "Фото обновлено"
                        },
                    ),
                )
            }

            is PhotoEvent.Internal.Failed -> {
                if (event.target != state.target) return
                state { copy(content = PhotoState.Content.Ready(currentImageId)) }
                news(PhotoNews.ShowMessage(event.message))
            }
        }
    }
}
