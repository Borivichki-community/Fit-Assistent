package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

class StudentCoachingCommandsFlowHandler(
    private val coachingRepository: CoachingRepository,
    private val socialRepository: SocialRepository,
    private val dispatchers: CoroutineDispatchers,
    private val today: () -> LocalDate = {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    },
) : CommandsFlowHandler<StudentCoachingCommand, StudentCoachingEvent> {

    override fun handle(commands: Flow<StudentCoachingCommand>): Flow<StudentCoachingEvent> = flow {
        commands.collect { command ->
            val event = withContext(dispatchers.io) {
                when (command) {
                    is StudentCoachingCommand.LoadData -> load(command.studentUserId)

                    is StudentCoachingCommand.SearchPeople ->
                        socialRepository.searchPeople(command.query).fold(
                            onSuccess = { StudentCoachingEvent.Internal.PeopleFound(it) },
                            onFailure = {
                                if (it is CancellationException) throw it
                                StudentCoachingEvent.Internal.SearchFailed(it)
                            },
                        )

                    is StudentCoachingCommand.RequestCoach ->
                        coachingRepository.requestCoach(command.coachId, command.canViewDiary).fold(
                            onSuccess = { StudentCoachingEvent.Internal.RequestSent(it) },
                            onFailure = { StudentCoachingEvent.Internal.RequestFailed(it.rethrowCancellation()) },
                        )

                    is StudentCoachingCommand.RespondInvite -> linkResult(
                        command.linkId,
                        coachingRepository.respondCoachInvite(command.linkId, command.accept, command.canViewDiary),
                    )

                    is StudentCoachingCommand.UpdateDiaryAccess -> linkResult(
                        command.linkId,
                        coachingRepository.updateDiaryAccess(command.linkId, command.canViewDiary),
                    )

                    is StudentCoachingCommand.UpdateProgressAccess -> linkResult(
                        command.linkId,
                        coachingRepository.updateProgressAccess(command.linkId, command.canViewProgress),
                    )

                    is StudentCoachingCommand.EndLink ->
                        linkResult(command.linkId, coachingRepository.endLink(command.linkId))
                }
            }
            emit(event)
        }
    }

    private suspend fun load(studentId: UserId): StudentCoachingEvent {
        val links = coachingRepository.getCoachLinks()
            .getOrElse { return StudentCoachingEvent.Internal.LoadFailed(it.rethrowCancellation()) }
            .filter { studentId.raw.isBlank() || it.studentId == studentId }
        val coachIds = links.map { it.coachId }.distinct()
        // Имена и фото — украшение: без них связи всё равно показываются.
        val profiles = if (coachIds.isEmpty()) {
            emptyList()
        } else {
            val found = socialRepository.getPublicProfiles(coachIds.take(MAX_PROFILES))
            found.exceptionOrNull()?.rethrowCancellation()
            found.getOrNull().orEmpty()
        }
        val names = profiles.filter { it.displayName.isNotBlank() }.associate { it.userId to it.displayName }
        val avatars = profiles.mapNotNull { profile -> profile.avatarImageId?.let { profile.userId to it } }.toMap()
        return StudentCoachingEvent.Internal.DataLoaded(links, names, dayNotes(links), avatars)
    }

    /** Замечания за последние две недели по действующим связям; без них экран всё равно открывается. */
    private suspend fun dayNotes(links: List<CoachStudentLink>): Map<CoachLinkId, List<CoachDayNote>> {
        val last = today()
        val first = DateFormatter.addDays(last, -(NOTE_DAYS - 1))
        return links.filter { it.status == CoachLinkStatus.ACTIVE }.associate { link ->
            val notes = coachingRepository.getDayNotes(link.id, first, last)
            notes.exceptionOrNull()?.rethrowCancellation()
            link.id to notes.getOrNull().orEmpty()
        }
    }

    private fun linkResult(linkId: CoachLinkId, result: Result<CoachStudentLink>): StudentCoachingEvent =
        result.fold(
            onSuccess = { StudentCoachingEvent.Internal.LinkChanged(it) },
            onFailure = { StudentCoachingEvent.Internal.LinkFailed(linkId, it.rethrowCancellation()) },
        )

    private fun Throwable.rethrowCancellation(): Throwable {
        if (this is CancellationException) throw this
        return this
    }

    private companion object {
        const val MAX_PROFILES = 50
        const val NOTE_DAYS = 14
    }
}
