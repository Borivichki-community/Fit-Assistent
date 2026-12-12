package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.copyForClient
import dev.andre.nutritionist.domain.model.isCoachingPlanOf
import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.GrantSource
import dev.andre.nutritionist.domain.model.GrantTargetType
import dev.andre.nutritionist.domain.model.MealPlanSearchCriteria
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachPlanRepository
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class ClientDiaryCommandsFlowHandler(
    private val coachingRepository: CoachingRepository,
    private val coachPlans: CoachPlanRepository,
    private val mealPlanRepository: MealPlanRepository,
    private val diaryRepository: DiaryRepository,
    private val socialRepository: SocialRepository,
    private val dispatchers: CoroutineDispatchers,
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    /** Тренировки клиента на сервере дневника; null — раздел тренировок не показывается. */
    private val workouts: dev.andre.nutritionist.data.remote.WorkoutRemoteDataSource? = null,
) : CommandsFlowHandler<ClientDiaryCommand, ClientDiaryEvent> {

    override fun handle(commands: Flow<ClientDiaryCommand>): Flow<ClientDiaryEvent> = channelFlow {
        commands.collect { command ->
            // Команды независимы: медленная неделя не должна задерживать отправку.
            launch {
                val event = withContext(dispatchers.io) {
                    when (command) {
                        is ClientDiaryCommand.Load -> load(command.coachId, command.studentId, command.date)

                        is ClientDiaryCommand.LoadWeek -> ClientDiaryEvent.Internal.WeekLoaded(
                            DateFormatter.mondayOf(command.date),
                            week(command.studentId, command.date),
                            command.linkId?.let { dayNotes(it, command.date) }.orEmpty(),
                        )

                        is ClientDiaryCommand.Assign -> assign(command)

                        is ClientDiaryCommand.Cancel -> coachPlans.cancel(command.id).fold(
                            onSuccess = { ClientDiaryEvent.Internal.Cancelled(it) },
                            onFailure = {
                                it.rethrowCancellation()
                                ClientDiaryEvent.Internal.ActionFailed("Не удалось отозвать: клиент мог уже ответить")
                            },
                        )

                        is ClientDiaryCommand.SetTargets -> coachingRepository.setClientTargets(
                            command.clientId,
                            command.calories,
                            command.proteinsGrams,
                            command.fatsGrams,
                            command.carbsGrams,
                        ).fold(
                            onSuccess = { ClientDiaryEvent.Internal.TargetsSaved(it, isReset = false) },
                            onFailure = {
                                it.rethrowCancellation()
                                ClientDiaryEvent.Internal.TargetsFailed("Не удалось сохранить нормы. Нужна связь, и клиент должен открывать дневник")
                            },
                        )

                        is ClientDiaryCommand.ResetTargets -> coachingRepository.resetClientTargets(command.clientId).fold(
                            onSuccess = { ClientDiaryEvent.Internal.TargetsSaved(it, isReset = true) },
                            onFailure = {
                                it.rethrowCancellation()
                                ClientDiaryEvent.Internal.TargetsFailed("Не удалось вернуть расчёт. Нужна связь")
                            },
                        )

                        is ClientDiaryCommand.SendFeedback ->
                            publish(command).fold(
                                onSuccess = {
                                    ClientDiaryEvent.Internal.FeedbackSent(it, command.isApproval, command.day)
                                },
                                onFailure = {
                                    it.rethrowCancellation()
                                    ClientDiaryEvent.Internal.FeedbackFailed(command.isApproval)
                                },
                            )
                    }
                }
                send(event)
            }
        }
    }

    private suspend fun load(
        coachId: UserId,
        studentId: UserId,
        date: LocalDate,
    ): ClientDiaryEvent {
        val link = coachingRepository.getCoachLinks()
            .getOrElse {
                it.rethrowCancellation()
                return ClientDiaryEvent.Internal.LoadFailed("Не удалось загрузить клиента")
            }
            .firstOrNull { it.coachId == coachId && it.studentId == studentId }
            ?.takeIf { it.status == CoachLinkStatus.ACTIVE }
            ?: return ClientDiaryEvent.Internal.LoadFailed("Связь с клиентом не активна")
        val profile = socialRepository.getPublicProfiles(listOf(studentId)).valueOrNull()?.firstOrNull()
        val assignments = coachPlans.refresh(coachId).valueOrNull()
            ?.filter { it.coachId == coachId && it.studentId == studentId }
        val targets = if (link.canViewDiary) coachingRepository.getClientTargets(studentId).valueOrNull() else null
        val plans = mealPlanRepository.searchMealPlans(MealPlanSearchCriteria(pageSize = PLAN_PAGE)).valueOrNull()
            ?.items.orEmpty()
            .filter { it.isCoachingPlanOf(coachId) && (it.clientId == null || it.clientId == studentId) }
            .filter { it.durationDays in 1..MAX_PLAN_DAYS }
        val week = if (link.canViewDiary) {
            week(studentId, date)
        } else {
            ClientDiaryState.WeekDiary.Unavailable("Клиент закрыл доступ к дневнику")
        }
        val overview = CoachClientOverview(
            name = profile?.displayName?.takeIf(String::isNotBlank),
            avatar = profile?.avatarImageId,
            targets = targets,
            assignments = assignments,
        )
        return ClientDiaryEvent.Internal.Loaded(ClientSummary(link, overview, plans), week, dayNotes(link.id, date))
    }

    private suspend fun publish(command: ClientDiaryCommand.SendFeedback): Result<String> {
        val day = command.day
            ?: return coachingRepository.publishFeedback(command.link.id, command.text, command.key)
        return coachingRepository.publishDayNote(
            command.link.id,
            day,
            command.text,
            command.isApproval,
            command.key,
        )
    }

    /** Без замечаний дневник всё равно показывается. */
    private suspend fun dayNotes(linkId: CoachLinkId, date: LocalDate): List<CoachDayNote> {
        val monday = DateFormatter.mondayOf(date)
        return coachingRepository.getDayNotes(linkId, monday, DateFormatter.addDays(monday, LAST_DAY_OFFSET))
            .valueOrNull().orEmpty()
    }

    private suspend fun week(
        studentId: UserId,
        date: LocalDate,
    ): ClientDiaryState.WeekDiary {
        val monday = DateFormatter.mondayOf(date)
        val result = diaryRepository.getRange(
            fromIso = monday.toString(),
            untilIso = DateFormatter.addDays(monday, LAST_DAY_OFFSET).toString(),
            targetUserId = studentId,
            timeZone = timeZone().id,
        )
        val sunday = DateFormatter.addDays(monday, LAST_DAY_OFFSET)
        // Тренировки необязательны: старый сервер или сбой не прячут дневник.
        val weekWorkouts = workouts?.list(monday, sunday, studentId)?.getOrElse {
            it.rethrowCancellation()
            emptyList()
        }.orEmpty()
        return result.fold(
            onSuccess = { records ->
                ClientDiaryState.WeekDiary.Loaded(
                    records.map { DatedMeal(it.recordedAt.toLocalDateTime(timeZone()).date, it) },
                    weekWorkouts,
                )
            },
            onFailure = {
                it.rethrowCancellation()
                ClientDiaryState.WeekDiary.Unavailable(
                    if (it is DomainError.Forbidden) {
                        "Нет доступа к дневнику клиента"
                    } else {
                        "Дневник не загрузился"
                    },
                )
            },
        )
    }

    private suspend fun assign(command: ClientDiaryCommand.Assign): ClientDiaryEvent {
        val copy = if (command.isShared) {
            copyForClient(command.planId, command.link.studentId)
                ?: return ClientDiaryEvent.Internal.AssignFailed("Не удалось сделать копию плана для клиента")
        } else {
            null
        }
        val planId = copy?.id ?: command.planId
        // План мог ещё не дойти до сервера: сначала досылается всё сохранённое.
        mealPlanRepository.syncPendingMealPlans(command.link.coachId).exceptionOrNull()?.rethrowCancellation()
        if (isWaiting(planId)) {
            return ClientDiaryEvent.Internal.AssignFailed(
                "План сохранён. Отправить его клиенту можно, когда появится связь",
                copy,
            )
        }
        val assignment = coachPlans
            .assign(command.link.id, planId, command.note, command.startDate, command.dayOffsets, command.placeOnDate)
            .getOrElse {
                it.rethrowCancellation()
                return ClientDiaryEvent.Internal.AssignFailed(
                    if (it is DomainError.ValidationError) {
                        "Этот план назначить нельзя: в нём должны быть блюда и от 1 до 30 дней"
                    } else {
                        "Не удалось назначить план"
                    },
                    copy,
                )
            }
        // Срок — отдельная выдача доступа: назначение уже состоялось, о неудаче сообщаем отдельно.
        val termFailed = command.accessDays?.let { days ->
            val granted = coachingRepository.grantAccess(
                userId = command.link.studentId,
                targetType = GrantTargetType.MEAL_PLAN,
                targetId = planId.raw,
                grantSource = GrantSource.COACH_GRANT,
                expiresAt = now() + days.days,
            )
            granted.exceptionOrNull()?.rethrowCancellation()
            granted.isFailure
        } ?: false
        return ClientDiaryEvent.Internal.Assigned(assignment, termFailed, command.placeOnDate)
    }

    private suspend fun isWaiting(planId: MealPlanTemplateId): Boolean =
        mealPlanRepository.getCachedMealPlans().valueOrNull().orEmpty()
            .any { it.id == planId && it.isPendingSync }

    /** Сохранённая копия с блюдами берётся сразу; без блюд план читается целиком. */
    private suspend fun copyForClient(planId: MealPlanTemplateId, client: UserId): MealPlanTemplate? {
        val cached = mealPlanRepository.getCachedMealPlans().valueOrNull().orEmpty()
        val saved = cached.firstOrNull { plan -> plan.id == planId && plan.days.any { it.items.isNotEmpty() } }
        val source = saved ?: mealPlanRepository.getMealPlanById(planId).valueOrNull()
        if (source == null || source.days.all { it.items.isEmpty() }) return null
        // План уже клиентский или такая копия у клиента уже есть: повторное назначение не плодит копии.
        if (source.clientId == client) return source
        cached.firstOrNull { plan -> plan.clientId == client && plan.hasSameMenuAs(source) }?.let { return it }
        return mealPlanRepository.saveMealPlan(source.copyForClient(client)).valueOrNull()
    }

    private fun MealPlanTemplate.hasSameMenuAs(other: MealPlanTemplate): Boolean =
        title == other.title && menu() == other.menu()

    private fun MealPlanTemplate.menu(): List<Triple<Int, MealType, Pair<String, Double>>> =
        days.flatMap { day -> day.items.map { Triple(day.dayNumber, it.mealSlot, it.itemId to it.weightGrams) } }
            .sortedWith(compareBy({ it.first }, { it.second }, { it.third.first }, { it.third.second }))

    private fun Throwable.rethrowCancellation(): Throwable {
        if (this is CancellationException) throw this
        return this
    }

    private fun <T> Result<T>.valueOrNull(): T? {
        exceptionOrNull()?.rethrowCancellation()
        return getOrNull()
    }

    private companion object {
        const val PLAN_PAGE = 50
        const val MAX_PLAN_DAYS = 30
        const val LAST_DAY_OFFSET = 6
    }
}
