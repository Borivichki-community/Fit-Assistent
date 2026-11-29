package dev.andre.nutritionist.presentation.assignedplans

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachPlanRepository
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.domain.usecase.ApplyAssignedPlanDayUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

class AssignedPlansCommandsFlowHandler(
    private val coachPlans: CoachPlanRepository,
    private val coachingRepository: CoachingRepository,
    private val socialRepository: SocialRepository,
    private val applyDay: ApplyAssignedPlanDayUseCase,
    private val today: () -> LocalDate = { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date },
) : CommandsFlowHandler<AssignedPlansCommand, AssignedPlansEvent> {

    override fun handle(commands: Flow<AssignedPlansCommand>): Flow<AssignedPlansEvent> = channelFlow {
        var observation: Job? = null // mutable by design: подписка заменяется при смене пользователя
        commands.collect { command ->
            when (command) {
                is AssignedPlansCommand.Observe -> {
                    observation?.cancel()
                    observation = launch {
                        coachPlans.observeClientAssignments(command.userId).collect {
                            send(AssignedPlansEvent.Internal.Observed(it, today()))
                        }
                    }
                }

                is AssignedPlansCommand.Refresh -> launch { send(refresh(command.userId)) }

                is AssignedPlansCommand.Answer -> launch {
                    val result = coachPlans.respond(command.id, command.accept, command.startDate)
                    send(
                        result.fold(
                            onSuccess = { AssignedPlansEvent.Internal.Answered(command.id, command.accept) },
                            onFailure = {
                                AssignedPlansEvent.Internal.ActionFailed(
                                    command.id,
                                    message(it, "Не удалось отправить ответ. Для ответа нужна сеть"),
                                )
                            },
                        ),
                    )
                }

                is AssignedPlansCommand.Apply -> launch {
                    send(
                        applyDay(command.assignment, command.date).fold(
                            onSuccess = {
                                AssignedPlansEvent.Internal.Applied(command.assignment.id, command.day, it.size)
                            },
                            onFailure = {
                                AssignedPlansEvent.Internal.ActionFailed(
                                    command.assignment.id,
                                    message(it, "Не удалось добавить день в дневник"),
                                )
                            },
                        ),
                    )
                }
            }
        }
    }

    private suspend fun refresh(userId: UserId): AssignedPlansEvent {
        val assignments = coachPlans.refresh(userId).getOrElse { return refreshFailed(it) }
        val entitlements = coachingRepository.getEntitlements().getOrElse { return refreshFailed(it) }
        val coachIds = assignments.filter { it.studentId == userId }.map { it.coachId }.distinct()
        // Имена тренеров — украшение: без них список всё равно показывается.
        val names = if (coachIds.isEmpty()) {
            emptyMap()
        } else {
            val profiles = socialRepository.getPublicProfiles(coachIds)
            profiles.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            profiles.getOrNull().orEmpty()
                .filter { it.displayName.isNotBlank() }
                .associate { it.userId to it.displayName }
        }
        return AssignedPlansEvent.Internal.Refreshed(entitlements, names)
    }

    private fun refreshFailed(error: Throwable): AssignedPlansEvent {
        if (error is CancellationException) throw error
        return AssignedPlansEvent.Internal.RefreshFailed(
            "Нет связи с сервером: показаны сохранённые на устройстве рационы",
        )
    }

    private fun message(error: Throwable, fallback: String): String {
        if (error is CancellationException) throw error
        return when {
            error is DomainError.ValidationError && error.field == "precondition" ->
                "Действие больше недоступно: обновите список"
            else -> fallback
        }
    }
}
