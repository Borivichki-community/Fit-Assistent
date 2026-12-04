package dev.andre.nutritionist.presentation.progressphotos

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.ProgressAlbum
import dev.andre.nutritionist.domain.model.ProgressPhoto
import dev.andre.nutritionist.domain.model.ProgressPose
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.PhotoProcessor
import dev.andre.nutritionist.domain.repository.ProgressPhotoRepository
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Выбранное, но ещё не отправленное фото: повтор уходит с тем же номером. */
data class PendingProgressPhoto(val photo: ProgressPhoto, val sourceUri: String)

data class ProgressPhotosState(
    val userId: UserId = UserId(""),
    val isOwn: Boolean = true,
    /** null — список ещё не получен. */
    val album: ProgressAlbum? = null,
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val pose: ProgressPose = ProgressPose.FRONT,
    val failedUpload: PendingProgressPhoto? = null,
    val deleteCandidate: ImageId? = null,
    val error: String? = null,
)

sealed interface ProgressPhotosEvent {
    sealed interface Ui : ProgressPhotosEvent {
        data class Load(val userId: UserId, val isOwn: Boolean) : Ui
        data object Refresh : Ui
        data class PoseSelected(val pose: ProgressPose) : Ui
        data class PhotoPicked(val sourceUri: String) : Ui
        data object RetryUpload : Ui
        data class SharingChanged(val shared: Boolean) : Ui
        data class DeleteClicked(val id: ImageId) : Ui
        data object DeleteConfirmed : Ui
        data object DeleteDismissed : Ui
    }

    sealed interface Internal : ProgressPhotosEvent {
        data class Loaded(val userId: UserId, val album: ProgressAlbum) : Internal
        data class LoadFailed(val userId: UserId) : Internal
        data object Changed : Internal
        data class UploadFailed(val pending: PendingProgressPhoto?, val reason: String) : Internal
        data class ChangeFailed(val reason: String) : Internal
    }
}

sealed interface ProgressPhotosCommand {
    data class Load(val userId: UserId) : ProgressPhotosCommand
    data class Upload(val sourceUri: String, val pose: ProgressPose) : ProgressPhotosCommand
    data class Retry(val pending: PendingProgressPhoto) : ProgressPhotosCommand
    data class Delete(val id: ImageId) : ProgressPhotosCommand
    data class Share(val shared: Boolean) : ProgressPhotosCommand
}

class ProgressPhotosUpdate : DslUpdate<ProgressPhotosState, ProgressPhotosEvent, ProgressPhotosCommand, Nothing>() {

    override fun NextBuilder<ProgressPhotosState, ProgressPhotosCommand, Nothing>.update(event: ProgressPhotosEvent) {
        when (event) {
            is ProgressPhotosEvent.Ui.Load -> {
                if (state.userId != event.userId) {
                    state { ProgressPhotosState(userId = event.userId, isOwn = event.isOwn, isLoading = true) }
                } else {
                    state { copy(isLoading = true) }
                }
                commands(ProgressPhotosCommand.Load(event.userId))
            }

            ProgressPhotosEvent.Ui.Refresh -> reload()

            is ProgressPhotosEvent.Ui.PoseSelected -> state { copy(pose = event.pose) }

            is ProgressPhotosEvent.Ui.PhotoPicked -> if (state.isOwn && !state.isBusy) {
                state { copy(isBusy = true, error = null, failedUpload = null) }
                commands(ProgressPhotosCommand.Upload(event.sourceUri, state.pose))
            }

            ProgressPhotosEvent.Ui.RetryUpload -> {
                val pending = state.failedUpload ?: return
                if (state.isBusy) return
                state { copy(isBusy = true, error = null) }
                commands(ProgressPhotosCommand.Retry(pending))
            }

            is ProgressPhotosEvent.Ui.SharingChanged -> {
                val album = state.album ?: return
                if (!state.isOwn || state.isBusy) return
                state { copy(isBusy = true, error = null, album = album.copy(sharedWithCoach = event.shared)) }
                commands(ProgressPhotosCommand.Share(event.shared))
            }

            is ProgressPhotosEvent.Ui.DeleteClicked -> if (state.isOwn) state { copy(deleteCandidate = event.id) }

            ProgressPhotosEvent.Ui.DeleteDismissed -> state { copy(deleteCandidate = null) }

            ProgressPhotosEvent.Ui.DeleteConfirmed -> {
                val id = state.deleteCandidate ?: return
                state { copy(deleteCandidate = null, isBusy = true, error = null) }
                commands(ProgressPhotosCommand.Delete(id))
            }

            is ProgressPhotosEvent.Internal.Loaded -> if (event.userId == state.userId) {
                state { copy(album = event.album, isLoading = false) }
            }

            // Уже показанные фото остаются на экране.
            is ProgressPhotosEvent.Internal.LoadFailed -> if (event.userId == state.userId) {
                state { copy(isLoading = false, error = "Фото не загрузились: нужна связь с сервером") }
            }

            ProgressPhotosEvent.Internal.Changed -> {
                state { copy(isBusy = false, failedUpload = null) }
                reload()
            }

            is ProgressPhotosEvent.Internal.UploadFailed ->
                state { copy(isBusy = false, failedUpload = event.pending, error = event.reason) }

            // Показанное могло разойтись с сервером, поэтому список перечитывается.
            is ProgressPhotosEvent.Internal.ChangeFailed -> {
                state { copy(isBusy = false, error = event.reason) }
                commands(ProgressPhotosCommand.Load(state.userId))
            }
        }
    }

    private fun NextBuilder<ProgressPhotosState, ProgressPhotosCommand, Nothing>.reload() {
        state { copy(isLoading = true, error = null) }
        commands(ProgressPhotosCommand.Load(state.userId))
    }
}

class ProgressPhotosCommandsFlowHandler(
    private val repository: ProgressPhotoRepository,
    private val processor: PhotoProcessor,
    private val clock: Clock = Clock.System,
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : CommandsFlowHandler<ProgressPhotosCommand, ProgressPhotosEvent> {

    @OptIn(ExperimentalUuidApi::class)
    override fun handle(commands: Flow<ProgressPhotosCommand>): Flow<ProgressPhotosEvent> = flow {
        commands.collect { command ->
            when (command) {
                is ProgressPhotosCommand.Load -> emit(
                    repository.album(command.userId).fold(
                        onSuccess = { ProgressPhotosEvent.Internal.Loaded(command.userId, it) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            ProgressPhotosEvent.Internal.LoadFailed(command.userId)
                        },
                    ),
                )

                is ProgressPhotosCommand.Upload -> {
                    val day = clock.now().toLocalDateTime(timeZone).date
                    val photo = ProgressPhoto(ImageId(Uuid.random().toString()), day, command.pose)
                    emit(upload(PendingProgressPhoto(photo, command.sourceUri)))
                }

                is ProgressPhotosCommand.Retry -> emit(upload(command.pending))

                is ProgressPhotosCommand.Delete ->
                    emit(change(repository.delete(command.id), "Не удалось удалить фото. Нужна связь с сервером"))

                is ProgressPhotosCommand.Share -> emit(
                    change(repository.setSharedWithCoach(command.shared), "Не удалось изменить доступ тренера. Нужна связь"),
                )
            }
        }
    }

    private suspend fun upload(pending: PendingProgressPhoto): ProgressPhotosEvent {
        val content = processor.prepareJpeg(pending.sourceUri).getOrElse {
            if (it is CancellationException) throw it
            return ProgressPhotosEvent.Internal.UploadFailed(null, "Не удалось открыть это изображение")
        }
        return repository.add(pending.photo, content).fold(
            onSuccess = { ProgressPhotosEvent.Internal.Changed },
            onFailure = {
                if (it is CancellationException) throw it
                ProgressPhotosEvent.Internal.UploadFailed(pending, "Фото не отправилось. Проверьте связь и повторите")
            },
        )
    }

    private fun change(result: Result<Unit>, failure: String): ProgressPhotosEvent = result.fold(
        onSuccess = { ProgressPhotosEvent.Internal.Changed },
        onFailure = {
            if (it is CancellationException) throw it
            ProgressPhotosEvent.Internal.ChangeFailed(failure)
        },
    )
}

data class ProgressPhotoUi(val id: ImageId, val ref: PhotoRef, val poseLabel: String)

data class ProgressPhotoDayUi(val label: String, val photos: List<ProgressPhotoUi>)

data class PoseOptionUi(val pose: ProgressPose, val label: String, val selected: Boolean)

data class ProgressPhotosUiState(
    val days: List<ProgressPhotoDayUi> = emptyList(),
    val canEdit: Boolean = false,
    val sharedWithCoach: Boolean = false,
    /** Переключатель доступа работает, когда известно его нынешнее значение. */
    val canShare: Boolean = false,
    val poses: List<PoseOptionUi> = emptyList(),
    val isBusy: Boolean = false,
    val isLoading: Boolean = false,
    val canRetryUpload: Boolean = false,
    val message: String? = null,
    val isDeleteAsked: Boolean = false,
)

class ProgressPhotosUiStateMapper : UiStateMapper<ProgressPhotosState, ProgressPhotosUiState> {
    override fun map(state: ProgressPhotosState): ProgressPhotosUiState {
        val album = state.album
        val days = album?.photos.orEmpty().groupBy { it.day }.map { (day, photos) ->
            ProgressPhotoDayUi(
                label = DateFormatter.formatDate(day),
                photos = photos.map { ProgressPhotoUi(it.id, PhotoRef(PhotoKind.PROGRESS, it.id), label(it.pose)) },
            )
        }
        return ProgressPhotosUiState(
            days = days,
            canEdit = state.isOwn,
            sharedWithCoach = album?.sharedWithCoach ?: false,
            canShare = state.isOwn && album != null && !state.isBusy,
            poses = ProgressPose.entries.map { PoseOptionUi(it, label(it), it == state.pose) },
            isBusy = state.isBusy,
            isLoading = state.isLoading,
            canRetryUpload = state.failedUpload != null && !state.isBusy,
            message = state.error ?: when {
                album == null -> null
                !state.isOwn && !album.sharedWithCoach -> "Клиент пока не показывает вам фото"
                days.isEmpty() && state.isOwn -> "Снимайте спереди, сбоку и сзади — так видны изменения"
                days.isEmpty() -> "Фото пока нет"
                else -> null
            },
            isDeleteAsked = state.deleteCandidate != null,
        )
    }

    private fun label(pose: ProgressPose): String = when (pose) {
        ProgressPose.FRONT -> "Спереди"
        ProgressPose.SIDE -> "Сбоку"
        ProgressPose.BACK -> "Сзади"
    }
}
