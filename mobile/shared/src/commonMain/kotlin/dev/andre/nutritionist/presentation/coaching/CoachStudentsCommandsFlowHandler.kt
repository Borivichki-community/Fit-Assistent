package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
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

class CoachStudentsCommandsFlowHandler(
    private val coachingRepository: CoachingRepository,
    private val dispatchers: CoroutineDispatchers,
    private val diaryRepository: DiaryRepository? = null,
    private val socialRepository: SocialRepository? = null,
) : CommandsFlowHandler<CoachStudentsCommand, CoachStudentsEvent> {

    override fun handle(commands: Flow<CoachStudentsCommand>): Flow<CoachStudentsEvent> = flow {
        commands.collect { command ->
            when (command) {
                is CoachStudentsCommand.PublishFeedback -> {
                    val key = command.key ?: IdempotencyKey.generate()
                    val result = withContext(dispatchers.io) {
                        coachingRepository.publishFeedback(command.linkId, command.text, key)
                    }
                    result.fold(
                        onSuccess = { emit(CoachStudentsEvent.Internal.FeedbackPublished(command.linkId, it)) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            emit(CoachStudentsEvent.Internal.FeedbackFailed(key))
                        },
                    )
                }
                is CoachStudentsCommand.LoadLinks -> {
                    val result = withContext(dispatchers.io) {
                        coachingRepository.getCoachLinks()
                    }
                    result.fold(
                        onSuccess = { links ->
                            val coachLinks = links.filter {
                                command.coachUserId.raw.isBlank() || it.coachId == command.coachUserId
                            }
                            val overview = withContext(dispatchers.io) { clientOverview(coachLinks) }
                            emit(CoachStudentsEvent.Internal.LinksLoaded(coachLinks, overview))
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(CoachStudentsEvent.Internal.LinksFailed(error))
                        },
                    )
                }

                is CoachStudentsCommand.InviteStudent -> {
                    val result = withContext(dispatchers.io) {
                        coachingRepository.inviteStudent(
                            studentId = command.studentId,
                            canViewDiary = command.canViewDiary,
                        )
                    }
                    result.fold(
                        onSuccess = { link ->
                            emit(CoachStudentsEvent.Internal.StudentInvited(link))
                        },
                        onFailure = { error ->
                            if (error is CancellationException) throw error
                            emit(CoachStudentsEvent.Internal.InviteFailed(error))
                        },
                    )
                }
            }
        }
    }

    private suspend fun clientOverview(links: List<CoachStudentLink>): Map<UserId, CoachClientOverview> {
        if (links.isEmpty()) return emptyMap()
        val names = links.map { it.studentId }.distinct().chunked(50).flatMap { ids ->
            socialRepository?.getPublicProfiles(ids)?.valueOrNull().orEmpty()
        }.associate { it.userId to it.displayName.takeIf(String::isNotBlank) }
        val date = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
        return links.chunked(4).flatMap { batch ->
            coroutineScope {
                batch.map { link ->
                    async {
                        val meals = if (link.status == CoachLinkStatus.ACTIVE && link.canViewDiary) {
                            diaryRepository?.getRange(date, date, link.studentId)?.valueOrNull()
                        } else {
                            null
                        }
                        link.studentId to CoachClientOverview(names[link.studentId], meals)
                    }
                }.awaitAll()
            }
        }.toMap()
    }

    private fun <T> Result<T>.valueOrNull(): T? {
        val failure = exceptionOrNull()
        if (failure is CancellationException) throw failure
        return getOrNull()
    }
}
