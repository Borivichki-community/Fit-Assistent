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
            }
        }
    }

    private suspend fun loadAvatar(command: PhotoCommand.LoadAvatar): PhotoEvent =
        socialRepository.getPublicProfiles(listOf(command.userId)).fold(
            onSuccess = {
                PhotoEvent.Internal.AvatarLoaded(command.userId, it.firstOrNull()?.avatarImageId)
            },
            onFailure = {
                if (it is CancellationException) throw it
                // Профиль без фото остаётся рабочим: сообщение здесь не нужно.
                PhotoEvent.Internal.AvatarLoaded(command.userId, null)
            },
        )

    private suspend fun upload(target: PhotoTarget, content: ByteArray): PhotoEvent =
        photoRepository.upload(target, content).fold(
            onSuccess = { PhotoEvent.Internal.Uploaded(target, it) },
            onFailure = {
                if (it is CancellationException) throw it
                PhotoEvent.Internal.Failed(target, "Не удалось сохранить фото. Проверьте соединение")
            },
        )
}
