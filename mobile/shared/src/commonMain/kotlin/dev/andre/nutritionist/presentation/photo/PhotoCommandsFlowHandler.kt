package dev.andre.nutritionist.presentation.photo

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.repository.PhotoProcessor
import dev.andre.nutritionist.domain.repository.PhotoRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class PhotoCommandsFlowHandler(
    private val photoRepository: PhotoRepository,
    private val photoProcessor: PhotoProcessor,
    private val socialRepository: SocialRepository,
) : CommandsFlowHandler<PhotoCommand, PhotoEvent> {

    override fun handle(commands: Flow<PhotoCommand>): Flow<PhotoEvent> = flow {
        commands.collect { command ->
            when (command) {
                is PhotoCommand.LoadAvatar -> emit(loadAvatar(command))

                is PhotoCommand.LoadPending -> photoRepository.pendingCardPhoto(command.target)?.let {
                    emit(PhotoEvent.Internal.PendingFound(command.target, it.imageId))
                } ?: Unit

                is PhotoCommand.Upload -> emit(
                    photoProcessor.prepareJpeg(command.sourceUri).fold(
                        onSuccess = { upload(command.target, it) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            PhotoEvent.Internal.Failed(command.target, "Не удалось открыть это изображение")
                        },
                    ),
                )

                is PhotoCommand.Remove -> emit(upload(command.target, ByteArray(0)))

                is PhotoCommand.DiscardDraft -> photoRepository.discardPendingCardPhoto(command.target)

                is PhotoCommand.AdoptDraft -> emit(
                    photoRepository.adoptCardPhoto(command.draft, command.target).fold(
                        onSuccess = { PhotoEvent.Internal.Uploaded(command.target, it) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            PhotoEvent.Internal.Failed(command.target, "Не удалось сохранить фото")
                        },
                    ),
                )
            }
        }
    }

    private suspend fun loadAvatar(command: PhotoCommand.LoadAvatar): PhotoEvent {
        val saved = photoRepository.savedAvatar(command.userId)
        // Неотправленный выбор новее того, что пока хранит сервер.
        if (saved?.isPending == true) return PhotoEvent.Internal.AvatarLoaded(command.userId, saved.imageId)
        return socialRepository.getPublicProfiles(listOf(command.userId)).fold(
            onSuccess = {
                val imageId = it.firstOrNull()?.avatarImageId
                photoRepository.rememberAvatar(command.userId, imageId)
                PhotoEvent.Internal.AvatarLoaded(command.userId, imageId)
            },
            onFailure = {
                if (it is CancellationException) throw it
                // Без связи показывается запомненное фото; сообщение здесь не нужно.
                PhotoEvent.Internal.AvatarLoaded(command.userId, saved?.imageId)
            },
        )
    }

    private suspend fun upload(target: PhotoTarget, content: ByteArray): PhotoEvent =
        photoRepository.upload(target, content).fold(
            onSuccess = { PhotoEvent.Internal.Uploaded(target, it) },
            onFailure = {
                if (it is CancellationException) throw it
                PhotoEvent.Internal.Failed(target, "Не удалось сохранить фото. Проверьте соединение")
            },
        )
}
