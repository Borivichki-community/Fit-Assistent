package dev.andre.nutritionist.presentation.coachcard

import dev.andre.nutritionist.domain.model.CoachCover
import dev.andre.nutritionist.domain.model.CoachWork
import dev.andre.nutritionist.domain.model.CoverGradient
import dev.andre.nutritionist.domain.repository.CoachCoverRepository
import dev.andre.nutritionist.domain.repository.PhotoProcessor
import dev.andre.nutritionist.domain.repository.SavedCoachCover
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val MAX_ABOUT = 1000

/** Анкета тренера: быть ли в списке тренеров и что о себе рассказать. */
data class CoachCardState(
    val userId: UserId = UserId(""),
    val offersCoaching: Boolean = false,
    val about: String = "",
    val work: CoachWork = CoachWork(),
    /** Анкета, как она лежит на сервере; null — ещё не получена. */
    val stored: PublicProfile? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val hasFailed: Boolean = false,
    /** Фон шапки: выбирается сразу, без кнопки «Сохранить», и хранится на телефоне до отправки. */
    val cover: CoachCover = CoachCover.Default,
    val isCoverPending: Boolean = false,
    val isCoverBusy: Boolean = false,
)

sealed interface CoachCardEvent {
    sealed interface Ui : CoachCardEvent {
        data class Load(val userId: UserId) : Ui
        data object Retry : Ui
        data class ListedChanged(val offersCoaching: Boolean) : Ui
        data class AboutChanged(val about: String) : Ui
        data class WorkChanged(val work: CoachWork) : Ui
        data object SaveClicked : Ui
        data class CoverPicked(val cover: CoachCover) : Ui

        /** Своя картинка из галереи: адрес файла на телефоне. */
        data class CoverPictureChosen(val sourceUri: String) : Ui
    }

    sealed interface Internal : CoachCardEvent {
        data class Loaded(val profile: PublicProfile, val cover: SavedCoachCover? = null) : Internal
        data class CoverLoaded(val cover: SavedCoachCover) : Internal
        data class CoverChanged(val cover: SavedCoachCover) : Internal
        data object CoverFailed : Internal
        data object LoadFailed : Internal
        data class Saved(val profile: PublicProfile) : Internal
        data object SaveFailed : Internal
    }
}

sealed interface CoachCardCommand {
    data class Load(val userId: UserId) : CoachCardCommand
    data class Save(val offersCoaching: Boolean, val about: String, val work: CoachWork) : CoachCardCommand
    data class LoadCover(val userId: UserId) : CoachCardCommand
    data class ChooseCover(val userId: UserId, val cover: CoachCover) : CoachCardCommand
    data class ChoosePicture(val userId: UserId, val sourceUri: String) : CoachCardCommand
}

sealed interface CoachCardNews {
    data class ShowMessage(val message: String) : CoachCardNews
}

class CoachCardUpdate : DslUpdate<CoachCardState, CoachCardEvent, CoachCardCommand, CoachCardNews>() {

    override fun NextBuilder<CoachCardState, CoachCardCommand, CoachCardNews>.update(event: CoachCardEvent) {
        when (event) {
            is CoachCardEvent.Ui.Load -> {
                // Уже полученная анкета не перезаписывается: в ней может быть несохранённый текст.
                if (state.userId == event.userId && (state.stored != null || state.isLoading)) return
                state { CoachCardState(userId = event.userId, isLoading = true) }
                // Фон с телефона виден сразу, даже без связи.
                commands(CoachCardCommand.LoadCover(event.userId), CoachCardCommand.Load(event.userId))
            }

            CoachCardEvent.Ui.Retry -> {
                if (state.isLoading) return
                state { copy(isLoading = true, hasFailed = false) }
                commands(CoachCardCommand.Load(state.userId))
            }

            is CoachCardEvent.Ui.ListedChanged -> if (!state.isSaving) {
                state { copy(offersCoaching = event.offersCoaching) }
            }

            is CoachCardEvent.Ui.AboutChanged -> if (!state.isSaving) {
                state { copy(about = event.about.take(MAX_ABOUT)) }
            }

            is CoachCardEvent.Ui.WorkChanged -> if (!state.isSaving) {
                state { copy(work = event.work.limited()) }
            }

            CoachCardEvent.Ui.SaveClicked -> {
                if (state.stored == null || state.isSaving) return
                state { copy(isSaving = true) }
                commands(CoachCardCommand.Save(state.offersCoaching, state.about.trim(), state.work.trimmed()))
            }

            is CoachCardEvent.Ui.CoverPicked -> {
                if (state.isCoverBusy || state.userId.raw.isBlank() || event.cover == state.cover) return
                state { copy(cover = event.cover, isCoverBusy = true) }
                commands(CoachCardCommand.ChooseCover(state.userId, event.cover))
            }

            is CoachCardEvent.Ui.CoverPictureChosen -> {
                if (state.isCoverBusy || state.userId.raw.isBlank()) return
                state { copy(isCoverBusy = true) }
                commands(CoachCardCommand.ChoosePicture(state.userId, event.sourceUri))
            }

            is CoachCardEvent.Internal.CoverLoaded -> if (!state.isCoverBusy) {
                state { copy(cover = event.cover.cover, isCoverPending = event.cover.isPending) }
            }

            is CoachCardEvent.Internal.CoverChanged -> {
                state { copy(cover = event.cover.cover, isCoverPending = event.cover.isPending, isCoverBusy = false) }
                if (event.cover.isPending) {
                    news(CoachCardNews.ShowMessage("Фон сохранён на телефоне и уйдёт на сервер, когда появится связь"))
                }
            }

            CoachCardEvent.Internal.CoverFailed -> {
                state { copy(isCoverBusy = false) }
                news(CoachCardNews.ShowMessage("Не удалось открыть картинку. Выберите другую"))
            }

            is CoachCardEvent.Internal.Loaded -> if (event.profile.userId == state.userId) {
                val cover = event.cover
                if (cover != null && !state.isCoverBusy) {
                    state { copy(cover = cover.cover, isCoverPending = cover.isPending) }
                }
                state {
                    copy(
                        stored = event.profile,
                        offersCoaching = event.profile.offersCoaching,
                        about = event.profile.coachingAbout,
                        work = event.profile.work,
                        isLoading = false,
                        hasFailed = false,
                    )
                }
            }

            CoachCardEvent.Internal.LoadFailed -> state { copy(isLoading = false, hasFailed = true) }

            is CoachCardEvent.Internal.Saved -> {
                state {
                    copy(
                        stored = event.profile,
                        offersCoaching = event.profile.offersCoaching,
                        about = event.profile.coachingAbout,
                        work = event.profile.work,
                        isSaving = false,
                    )
                }
                news(CoachCardNews.ShowMessage("Анкета сохранена"))
            }

            CoachCardEvent.Internal.SaveFailed -> {
                state { copy(isSaving = false) }
                news(CoachCardNews.ShowMessage("Не удалось сохранить анкету. Для этого нужна сеть"))
            }
        }
    }
}

class CoachCardCommandsFlowHandler(
    private val socialRepository: SocialRepository,
    private val covers: CoachCoverRepository? = null,
    private val photoProcessor: PhotoProcessor? = null,
) : CommandsFlowHandler<CoachCardCommand, CoachCardEvent> {

    override fun handle(commands: Flow<CoachCardCommand>): Flow<CoachCardEvent> = flow {
        commands.collect { command ->
            when (command) {
                is CoachCardCommand.Load -> {
                    // Фон, выбранный без связи, уходит раньше чтения: иначе сервер вернул бы прежний.
                    covers?.syncPending(command.userId)
                    val result = socialRepository.getPublicProfiles(listOf(command.userId))
                    result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                    val profile = result.getOrNull()?.firstOrNull { it.userId == command.userId }
                    emit(
                        profile?.let {
                            CoachCardEvent.Internal.Loaded(it, covers?.reconcile(command.userId, it.coachCover))
                        } ?: CoachCardEvent.Internal.LoadFailed,
                    )
                }

                is CoachCardCommand.LoadCover -> covers?.saved(command.userId)?.let {
                    emit(CoachCardEvent.Internal.CoverLoaded(it))
                }

                is CoachCardCommand.ChooseCover -> emit(
                    covers?.choose(command.userId, command.cover)?.let { CoachCardEvent.Internal.CoverChanged(it) }
                        ?: CoachCardEvent.Internal.CoverFailed,
                )

                is CoachCardCommand.ChoosePicture -> {
                    val content = photoProcessor?.prepareJpeg(command.sourceUri)
                    content?.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                    val bytes = content?.getOrNull()
                    val saved = bytes?.let { covers?.choosePicture(command.userId, it) }
                    emit(saved?.let { CoachCardEvent.Internal.CoverChanged(it) } ?: CoachCardEvent.Internal.CoverFailed)
                }

                is CoachCardCommand.Save -> emit(
                    socialRepository.updateMyCoachCard(command.offersCoaching, command.about, command.work).fold(
                        onSuccess = { CoachCardEvent.Internal.Saved(it) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            CoachCardEvent.Internal.SaveFailed
                        },
                    ),
                )
            }
        }
    }
}

data class CoachCardUiState(
    val offersCoaching: Boolean = false,
    val about: String = "",
    val work: CoachWork = CoachWork(),
    val isEditable: Boolean = false,
    val canSave: Boolean = false,
    val canRetry: Boolean = false,
    val notice: String? = null,
    val cover: CoachCoverUi = CoachCoverUi.Gradient(CoverGradient.EMERALD),
    val coverOptions: List<CoverOptionUi> = emptyList(),
    val isPictureSelected: Boolean = false,
    /** Фон ещё не на сервере: клиенты пока видят прежний. */
    val coverNote: String? = null,
    val isCoverEditable: Boolean = false,
)

/** Плитка готового фона в анкете. */
data class CoverOptionUi(
    val gradient: CoverGradient,
    val isSelected: Boolean,
)

class CoachCardUiStateMapper : UiStateMapper<CoachCardState, CoachCardUiState> {
    override fun map(state: CoachCardState): CoachCardUiState {
        val stored = state.stored
        val isChanged = stored != null &&
            (
                stored.offersCoaching != state.offersCoaching || stored.coachingAbout != state.about.trim() ||
                    stored.work != state.work.trimmed()
                )
        return CoachCardUiState(
            offersCoaching = state.offersCoaching,
            about = state.about,
            work = state.work,
            isEditable = stored != null && !state.isSaving,
            canSave = isChanged && !state.isSaving,
            canRetry = state.hasFailed && !state.isLoading,
            cover = state.cover.toUi(),
            coverOptions = CoverGradient.entries.map { gradient ->
                CoverOptionUi(gradient, isSelected = state.cover == CoachCover.Gradient(gradient))
            },
            isPictureSelected = state.cover is CoachCover.Picture,
            coverNote = "Фон пока только на телефоне: клиенты увидят его, когда он уйдёт на сервер"
                .takeIf { state.isCoverPending },
            isCoverEditable = state.userId.raw.isNotBlank() && !state.isCoverBusy,
            notice = when {
                state.hasFailed -> "Анкета не загрузилась: изменить её можно, когда появится связь"
                stored != null && !stored.isOpen && state.offersCoaching ->
                    "Профиль закрыт: в списке тренеров вас не видно, пока он не открыт в настройках"
                else -> null
            },
        )
    }
}
