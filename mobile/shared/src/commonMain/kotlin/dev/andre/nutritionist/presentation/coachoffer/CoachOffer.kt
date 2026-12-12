package dev.andre.nutritionist.presentation.coachoffer

import dev.andre.nutritionist.domain.model.CoachWork
import dev.andre.nutritionist.presentation.formatters.CoachWorkFormatter
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealPlanSearchCriteria
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Предложение тренера на странице автора: «О себе», планы с ценами и заявка. */
data class CoachOfferState(
    val coachId: UserId = UserId(""),
    val userId: UserId? = null,
    /** null — человек не предлагает сопровождение или это ещё неизвестно. */
    val offer: Offer? = null,
    val canViewDiary: Boolean = true,
    val isSending: Boolean = false,
) {
    data class Offer(
        val about: String,
        val plans: List<MealPlanTemplate>,
        /** Действующая связь или заявка этого клиента с тренером. */
        val link: CoachStudentLink? = null,
        val work: CoachWork = CoachWork(),
    )
}

sealed interface CoachOfferEvent {
    sealed interface Ui : CoachOfferEvent {
        data class Load(val coachId: UserId, val userId: UserId?) : Ui
        data class DiaryAccessChanged(val canViewDiary: Boolean) : Ui
        data object RequestClicked : Ui
    }

    sealed interface Internal : CoachOfferEvent {
        data class Loaded(val coachId: UserId, val offer: CoachOfferState.Offer?) : Internal
        data class Requested(val link: CoachStudentLink) : Internal
        data object RequestFailed : Internal
    }
}

sealed interface CoachOfferCommand {
    data class Load(val coachId: UserId, val userId: UserId?) : CoachOfferCommand
    data class Request(val coachId: UserId, val canViewDiary: Boolean) : CoachOfferCommand
}

sealed interface CoachOfferNews {
    data class ShowMessage(val message: String) : CoachOfferNews
}

class CoachOfferUpdate : DslUpdate<CoachOfferState, CoachOfferEvent, CoachOfferCommand, CoachOfferNews>() {

    override fun NextBuilder<CoachOfferState, CoachOfferCommand, CoachOfferNews>.update(event: CoachOfferEvent) {
        when (event) {
            is CoachOfferEvent.Ui.Load -> {
                state {
                    if (coachId == event.coachId && userId == event.userId) {
                        this
                    } else {
                        CoachOfferState(coachId = event.coachId, userId = event.userId)
                    }
                }
                commands(CoachOfferCommand.Load(event.coachId, event.userId))
            }

            is CoachOfferEvent.Ui.DiaryAccessChanged -> state { copy(canViewDiary = event.canViewDiary) }

            CoachOfferEvent.Ui.RequestClicked -> {
                val offer = state.offer ?: return
                if (state.isSending || offer.link != null || state.userId == state.coachId) return
                state { copy(isSending = true) }
                commands(CoachOfferCommand.Request(state.coachId, state.canViewDiary))
            }

            is CoachOfferEvent.Internal.Loaded -> if (event.coachId == state.coachId) {
                state { copy(offer = event.offer) }
            }

            is CoachOfferEvent.Internal.Requested -> {
                state { copy(isSending = false, offer = offer?.copy(link = event.link)) }
                news(CoachOfferNews.ShowMessage("Заявка отправлена тренеру"))
            }

            CoachOfferEvent.Internal.RequestFailed -> {
                state { copy(isSending = false) }
                news(CoachOfferNews.ShowMessage("Не удалось отправить заявку. Для неё нужна сеть"))
            }
        }
    }
}

class CoachOfferCommandsFlowHandler(
    private val socialRepository: SocialRepository,
    private val mealPlanRepository: MealPlanRepository,
    private val coachingRepository: CoachingRepository,
) : CommandsFlowHandler<CoachOfferCommand, CoachOfferEvent> {

    override fun handle(commands: Flow<CoachOfferCommand>): Flow<CoachOfferEvent> = flow {
        commands.collect { command ->
            when (command) {
                is CoachOfferCommand.Load -> load(command)?.let { emit(it) }

                is CoachOfferCommand.Request -> emit(
                    coachingRepository.requestCoach(command.coachId, command.canViewDiary).fold(
                        onSuccess = { CoachOfferEvent.Internal.Requested(it) },
                        onFailure = {
                            if (it is CancellationException) throw it
                            CoachOfferEvent.Internal.RequestFailed
                        },
                    ),
                )
            }
        }
    }

    /** null — профиль получить не вышло: показанное остаётся, об ошибке скажет страница автора. */
    private suspend fun load(command: CoachOfferCommand.Load): CoachOfferEvent? {
        val profile = socialRepository.getPublicProfiles(listOf(command.coachId)).valueOrNull()
            ?.firstOrNull { it.userId == command.coachId }
            ?: return null
        if (!profile.offersCoaching || !profile.isOpen) {
            return CoachOfferEvent.Internal.Loaded(command.coachId, null)
        }
        val plans = mealPlanRepository.searchMealPlans(
            MealPlanSearchCriteria(
                authorId = command.coachId,
                visibility = ContentVisibility.PUBLIC,
                pageSize = PLAN_LIMIT,
            ),
        ).valueOrNull()?.items.orEmpty().filter { it.authorId == command.coachId }
        val link = coachingRepository.getCoachLinks().valueOrNull().orEmpty().firstOrNull {
            it.coachId == command.coachId && it.studentId == command.userId &&
                (it.status == CoachLinkStatus.ACTIVE || it.status == CoachLinkStatus.PENDING)
        }
        return CoachOfferEvent.Internal.Loaded(
            command.coachId,
            CoachOfferState.Offer(profile.coachingAbout, plans, link, profile.work),
        )
    }

    private fun <T> Result<T>.valueOrNull(): T? {
        exceptionOrNull()?.let { if (it is CancellationException) throw it }
        return getOrNull()
    }

    private companion object {
        const val PLAN_LIMIT = 30
    }
}

data class CoachPlanOfferUi(
    val key: String,
    val title: String,
    val priceLabel: String,
    /** План упражнений: значок штанги вместо тарелки. */
    val isWorkout: Boolean = false,
    /** «Питание · 28 дней». */
    val detailLabel: String = "",
    /** «990 ₽», «Бесплатно», «По назначению». */
    val price: String = "",
    /** Платный план, который клиент может купить: цена в копейках для шторки оплаты. */
    val saleMinor: Long = 0L,
)

/** Формат работы тренера: «Онлайн», «В зале», «Выезд»; выключенные показываются бледно. */
data class CoachFormatUi(val label: String, val isOn: Boolean, val kind: CoachFormatKind)

enum class CoachFormatKind { ONLINE, GYM, HOME }

data class CoachOfferUi(
    val about: String,
    val plans: List<CoachPlanOfferUi>,
    /** Что уже происходит между клиентом и тренером; null — можно отправить заявку. */
    val statusLabel: String?,
    val showRequest: Boolean,
    val canViewDiary: Boolean,
    val isSendEnabled: Boolean,
    val workLabel: String? = null,
    /** «Казань · World Class»; null — не указано. */
    val locationLabel: String? = null,
    val formats: List<CoachFormatUi> = emptyList(),
    /** «6 планов». */
    val plansCountLabel: String = "",
    /** Чужая страница тренера: можно оформить подписку и купить платные планы. */
    val canPay: Boolean = false,
)

data class CoachOfferUiState(val offer: CoachOfferUi? = null)

class CoachOfferUiStateMapper : UiStateMapper<CoachOfferState, CoachOfferUiState> {
    override fun map(state: CoachOfferState): CoachOfferUiState {
        val offer = state.offer ?: return CoachOfferUiState()
        val isOwnPage = state.userId == state.coachId
        return CoachOfferUiState(
            CoachOfferUi(
                about = offer.about.ifBlank { "Тренер пока ничего о себе не рассказал" },
                plans = offer.plans.map { plan(it) },
                statusLabel = when (offer.link?.status) {
                    CoachLinkStatus.ACTIVE -> "Это ваш тренер"
                    CoachLinkStatus.PENDING -> "Заявка уже есть: ответ — в разделе «Мой тренер»"
                    CoachLinkStatus.UNSPECIFIED, CoachLinkStatus.REVOKED, null -> null
                },
                showRequest = !isOwnPage && offer.link == null && state.userId != null,
                canViewDiary = state.canViewDiary,
                isSendEnabled = !state.isSending,
                workLabel = CoachWorkFormatter.format(offer.work),
                locationLabel = listOf(offer.work.city, offer.work.gym).map { it.trim() }.filter { it.isNotEmpty() }
                    .joinToString(" · ").ifEmpty { null },
                formats = listOf(
                    CoachFormatUi("Онлайн", isOn = true, kind = CoachFormatKind.ONLINE),
                    CoachFormatUi("В зале", isOn = !offer.work.plansOnly && (offer.work.gym.isNotBlank() || offer.work.privateTrainer), kind = CoachFormatKind.GYM),
                    CoachFormatUi("Выезд", isOn = offer.work.homeVisits, kind = CoachFormatKind.HOME),
                ),
                plansCountLabel = "${offer.plans.size} ${plansWord(offer.plans.size)}",
                canPay = !isOwnPage && state.userId != null,
            ),
        )
    }

    private fun plansWord(count: Int): String = when {
        count % 100 in 11..14 -> "планов"
        count % 10 == 1 -> "план"
        count % 10 in 2..4 -> "плана"
        else -> "планов"
    }

    private fun plan(plan: MealPlanTemplate) = CoachPlanOfferUi(
        key = plan.id.raw,
        saleMinor = if (plan.accessMode == AccessMode.PAID) plan.price.amountMinor else 0L,
        title = plan.title,
        isWorkout = plan.kind == dev.andre.nutritionist.domain.model.PlanKind.WORKOUT,
        detailLabel = (if (plan.kind == dev.andre.nutritionist.domain.model.PlanKind.WORKOUT) "Упражнения" else "Питание") +
            " · ${plan.durationDays} дн.",
        price = when {
            plan.accessMode == AccessMode.COACH_ASSIGNED -> "По назначению"
            plan.price.amountMinor > 0L -> MoneyFormatter.format(plan.price)
            else -> "Бесплатно"
        },
        priceLabel = "${plan.durationDays} дн. · " + when {
            plan.accessMode == AccessMode.COACH_ASSIGNED -> "по назначению тренера"
            plan.price.amountMinor > 0L -> MoneyFormatter.format(plan.price)
            else -> "бесплатно"
        },
    )
}
