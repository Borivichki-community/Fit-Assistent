package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachPlanRepository
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

class CoachStudentsCommandsFlowHandler(
    private val coachingRepository: CoachingRepository,
    private val dispatchers: CoroutineDispatchers,
    private val diaryRepository: DiaryRepository,
    private val socialRepository: SocialRepository,
    private val coachPlans: CoachPlanRepository,
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : CommandsFlowHandler<CoachStudentsCommand, CoachStudentsEvent> {

    override fun handle(commands: Flow<CoachStudentsCommand>): Flow<CoachStudentsEvent> = flow {
        commands.collect { command ->
            val event = withContext(dispatchers.io) {
                when (command) {
                    is CoachStudentsCommand.PublishFeedback -> {
                        val key = command.key ?: IdempotencyKey.generate()
                        coachingRepository.publishFeedback(command.linkId, command.text, key).fold(
                            onSuccess = { CoachStudentsEvent.Internal.FeedbackPublished(command.linkId, it) },
                            onFailure = {
                                it.rethrowCancellation()
                                CoachStudentsEvent.Internal.FeedbackFailed(key)
                            },
                        )
                    }

                    is CoachStudentsCommand.LoadLinks -> load(command.coachUserId)

                    is CoachStudentsCommand.SearchPeople ->
                        socialRepository.searchPeople(command.query).fold(
                            onSuccess = { CoachStudentsEvent.Internal.PeopleFound(it) },
                            onFailure = { CoachStudentsEvent.Internal.InviteFailed(it.rethrowCancellation()) },
                        )

                    is CoachStudentsCommand.InviteStudent ->
                        coachingRepository.inviteStudent(command.studentId, command.canViewDiary).fold(
                            onSuccess = { CoachStudentsEvent.Internal.StudentInvited(it) },
                            onFailure = { CoachStudentsEvent.Internal.InviteFailed(it.rethrowCancellation()) },
                        )

                    is CoachStudentsCommand.RespondRequest -> linkResult(
                        command.linkId,
                        coachingRepository.respondCoachInvite(command.linkId, command.accept),
                    )

                    is CoachStudentsCommand.EndLink -> {
                        // Назначенные нормы не должны остаться у клиента после ухода тренера; без связи это не мешает.
                        command.releaseTargetsOf?.let { coachingRepository.resetClientTargets(it).exceptionOrNull()?.rethrowCancellation() }
                        linkResult(command.linkId, coachingRepository.endLink(command.linkId))
                    }
                }
            }
            emit(event)
        }
    }

    private suspend fun load(coachId: UserId): CoachStudentsEvent {
        val links = coachingRepository.getCoachLinks()
            .getOrElse { return CoachStudentsEvent.Internal.LinksFailed(it.rethrowCancellation()) }
            .filter { coachId.raw.isBlank() || it.coachId == coachId }
        val today = now().toLocalDateTime(timeZone()).date
        return CoachStudentsEvent.Internal.LinksLoaded(links, overview(coachId, links), today)
    }

    private suspend fun overview(
        coachId: UserId,
        links: List<CoachStudentLink>,
    ): Map<UserId, CoachClientOverview> {
        if (links.isEmpty()) return emptyMap()
        val profiles = links.map { it.studentId }.distinct().chunked(PROFILE_BATCH)
            .flatMap { socialRepository.getPublicProfiles(it).valueOrNull().orEmpty() }
            .associateBy { it.userId }
        val assignments = coachPlans.refresh(coachId).valueOrNull()?.filter { it.coachId == coachId }
        val today = now().toLocalDateTime(timeZone()).date
        val from = DateFormatter.addDays(today, 1 - HISTORY_DAYS)
        return links.chunked(PARALLEL_CLIENTS).flatMap { batch ->
            coroutineScope {
                batch.map { link ->
                    async {
                        val isReadable = link.status == CoachLinkStatus.ACTIVE && link.canViewDiary
                        val records = if (isReadable) {
                            diaryRepository.getRange(
                                fromIso = from.toString(),
                                untilIso = today.toString(),
                                targetUserId = link.studentId,
                                timeZone = timeZone().id,
                            ).valueOrNull()
                        } else {
                            null
                        }
                        val profile = profiles[link.studentId]
                        link.studentId to CoachClientOverview(
                            name = profile?.displayName?.takeIf(String::isNotBlank),
                            avatar = profile?.avatarImageId,
                            meals = records?.map { DatedMeal(it.recordedAt.toLocalDateTime(timeZone()).date, it) },
                            targets = if (isReadable) {
                                coachingRepository.getClientTargets(link.studentId).valueOrNull()
                            } else {
                                null
                            },
                            assignments = assignments?.filter { it.studentId == link.studentId },
                        )
                    }
                }.awaitAll()
            }
        }.toMap()
    }

    private fun linkResult(linkId: CoachLinkId, result: Result<CoachStudentLink>): CoachStudentsEvent =
        result.fold(
            onSuccess = { CoachStudentsEvent.Internal.LinkChanged(it) },
            onFailure = { CoachStudentsEvent.Internal.LinkFailed(linkId, it.rethrowCancellation()) },
        )

    private fun Throwable.rethrowCancellation(): Throwable {
        if (this is CancellationException) throw this
        return this
    }

    private fun <T> Result<T>.valueOrNull(): T? {
        exceptionOrNull()?.rethrowCancellation()
        return getOrNull()
    }

    private companion object {
        const val HISTORY_DAYS = 7
        const val PROFILE_BATCH = 50
        const val PARALLEL_CLIENTS = 4
    }
}
