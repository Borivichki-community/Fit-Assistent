package dev.andre.nutritionist.presentation.photo

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.repository.PhotoProcessor
import dev.andre.nutritionist.domain.repository.PhotoRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class PhotoCommandsFlowHandler(
    private val photoRepository: PhotoRepository,
    private val photoProcessor: PhotoProcessor,
    private val socialRepository: SocialRepository,
) : CommandsFlowHandler<PhotoCommand, PhotoEvent> {

    override fun handle(commands: Flow<PhotoCommand>): Flow<PhotoEvent> = channelFlow {
        commands.collect { command ->
            when (command) {
                // Фото профиля спрашивается в стороне: молчащий сервер не задерживает остальные действия с фото.
                is PhotoCommand.LoadAvatar -> launch { loadAvatar(command) { send(it) } }

                is PhotoCommand.LoadPending -> photoRepository.pendingCardPhoto(command.target)?.let {
                    send(PhotoEvent.Internal.PendingFound(command.target, it.imageId))
                } ?: Unit

                is PhotoCommand.Upload -> send(
                    photoProcessor.prepareJpeg(command.sourceUri).fold(
                        onSuccess = { upload(command.target, it) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            PhotoEvent.Internal.Failed(command.target, "Не удалось открыть это изображение")
                        },
                    ),
                )

                is PhotoCommand.Remove -> send(upload(command.target, ByteArray(0)))

                is PhotoCommand.DiscardDraft -> photoRepository.discardPendingCardPhoto(command.target)

                is PhotoCommand.AdoptDraft -> send(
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

    private suspend fun loadAvatar(command: PhotoCommand.LoadAvatar, emit: suspend (PhotoEvent) -> Unit) {
        val saved = photoRepository.savedAvatar(command.userId)
        // Неотправленный выбор новее того, что пока хранит сервер.
        if (saved?.isPending == true) return emit(PhotoEvent.Internal.AvatarLoaded(command.userId, saved.imageId))
        // Запомненное фото показывается сразу, свежее подтягивается следом.
        if (saved != null) emit(PhotoEvent.Internal.AvatarLoaded(command.userId, saved.imageId))
        val fresh = withTimeoutOrNull(AVATAR_WAIT_MILLIS) { socialRepository.getPublicProfiles(listOf(command.userId)) }
        val imageId = if (fresh == null) {
            saved?.imageId
        } else {
            fresh.fold(
                onSuccess = { profiles ->
                    profiles.firstOrNull()?.avatarImageId.also { photoRepository.rememberAvatar(command.userId, it) }
                },
                onFailure = {
                    if (it is CancellationException) throw it
                    saved?.imageId
                },
            )
        }
        // Без связи показывается запомненное фото; сообщение здесь не нужно.
        if (saved == null || imageId != saved.imageId) emit(PhotoEvent.Internal.AvatarLoaded(command.userId, imageId))
    }

    private companion object {
        /** Сколько фото профиля ждёт сервер: запомненное уже показано. */
        const val AVATAR_WAIT_MILLIS = 5_000L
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
