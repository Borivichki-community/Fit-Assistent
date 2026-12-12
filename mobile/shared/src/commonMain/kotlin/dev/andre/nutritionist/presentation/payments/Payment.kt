package dev.andre.nutritionist.presentation.payments

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachSubscription
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PaymentRequest
import dev.andre.nutritionist.domain.model.PaymentSettings
import dev.andre.nutritionist.domain.model.PlanPurchase
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.payment.PaymentCancelledException
import dev.andre.nutritionist.domain.payment.PaymentLauncher
import dev.andre.nutritionist.domain.repository.PaymentRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

/** Что оплачивает экран: план тренера или месяц с тренером. */
sealed interface PaymentSubject {
    data class Plan(val planId: MealPlanTemplateId, val title: String, val price: Money) : PaymentSubject

    data class Coach(val coachId: UserId, val name: String) : PaymentSubject
}

/** Почему не удалось: от причины зависит подсказка. */
enum class PaymentFailure { OFFLINE, DECLINED, UNAVAILABLE }

data class PaymentState(
    val subject: PaymentSubject? = null,
    val content: Content = Content.Loading,
    /** Ключ текущей попытки: повтор после обрыва сети идёт с тем же ключом и не спишет деньги дважды. */
    val attempt: IdempotencyKey? = null,
    val isPaying: Boolean = false,
) {
    sealed interface Content {
        data object Loading : Content

        data class Ready(
            val settings: PaymentSettings,
            val subscription: CoachSubscription? = null,
            val purchase: PlanPurchase? = null,
        ) : Content

        data class Error(val failure: PaymentFailure) : Content
    }
}

sealed interface PaymentEvent {
    sealed interface Ui : PaymentEvent {
        data class Open(val subject: PaymentSubject) : Ui
        data object PayClicked : Ui
        data class AutoRenewChanged(val enabled: Boolean) : Ui
        data object Retry : Ui
    }

    sealed interface Internal : PaymentEvent {
        data class Loaded(val settings: PaymentSettings, val subscription: CoachSubscription?) : Internal
        data class LoadFailed(val failure: PaymentFailure) : Internal
        data class AttemptStarted(val key: IdempotencyKey) : Internal
        data class PlanPaid(val purchase: PlanPurchase) : Internal
        data class Subscribed(val subscription: CoachSubscription) : Internal
        data object PaymentCancelled : Internal
        data class PaymentFailed(val failure: PaymentFailure) : Internal
        data class AutoRenewSaved(val subscription: CoachSubscription) : Internal
        data class AutoRenewFailed(val failure: PaymentFailure) : Internal
    }
}

sealed interface PaymentCommand {
    data class Load(val subject: PaymentSubject) : PaymentCommand
    data class Pay(val subject: PaymentSubject, val price: Money, val key: IdempotencyKey?) : PaymentCommand
    data class SetAutoRenew(val coachId: UserId, val enabled: Boolean) : PaymentCommand
}

sealed interface PaymentNews {
    data class ShowMessage(val message: String) : PaymentNews

    /** План куплен: экран открывает его. */
    data class PlanOpened(val planId: MealPlanTemplateId) : PaymentNews
}

class PaymentUpdate : DslUpdate<PaymentState, PaymentEvent, PaymentCommand, PaymentNews>() {

    override fun NextBuilder<PaymentState, PaymentCommand, PaymentNews>.update(event: PaymentEvent) {
        when (event) {
            is PaymentEvent.Ui.Open -> {
                if (state.subject == event.subject && state.content is PaymentState.Content.Ready) return
                state { PaymentState(subject = event.subject) }
                commands(PaymentCommand.Load(event.subject))
            }

            PaymentEvent.Ui.Retry -> {
                val subject = state.subject ?: return
                state { copy(content = PaymentState.Content.Loading) }
                commands(PaymentCommand.Load(subject))
            }

            PaymentEvent.Ui.PayClicked -> {
                val subject = state.subject ?: return
                val ready = state.content as? PaymentState.Content.Ready ?: return
                if (state.isPaying || !ready.settings.isEnabled || ready.purchase != null) return
                if (ready.subscription?.isActive == true) return
                val price = when (subject) {
                    is PaymentSubject.Plan -> subject.price
                    is PaymentSubject.Coach -> ready.settings.coachSubscriptionPrice
                }
                state { copy(isPaying = true) }
                commands(PaymentCommand.Pay(subject, price, state.attempt))
            }

            is PaymentEvent.Ui.AutoRenewChanged -> {
                val subject = state.subject as? PaymentSubject.Coach ?: return
                val ready = state.content as? PaymentState.Content.Ready ?: return
                val subscription = ready.subscription ?: return
                if (!subscription.isActive || subscription.autoRenew == event.enabled) return
                // Переключатель отвечает сразу; если сервер не согласится, вернём как было.
                state { copy(content = ready.copy(subscription = subscription.copy(autoRenew = event.enabled))) }
                commands(PaymentCommand.SetAutoRenew(subject.coachId, event.enabled))
            }

            is PaymentEvent.Internal.Loaded -> state {
                copy(content = PaymentState.Content.Ready(event.settings, event.subscription))
            }

            is PaymentEvent.Internal.LoadFailed -> state { copy(content = PaymentState.Content.Error(event.failure)) }

            is PaymentEvent.Internal.AttemptStarted -> state { copy(attempt = event.key) }

            is PaymentEvent.Internal.PlanPaid -> {
                val ready = state.content as? PaymentState.Content.Ready
                state { copy(isPaying = false, attempt = null, content = ready?.copy(purchase = event.purchase) ?: content) }
                val subject = state.subject
                if (subject is PaymentSubject.Plan) news(PaymentNews.PlanOpened(subject.planId))
                news(PaymentNews.ShowMessage("План «${event.purchase.planTitle}» куплен"))
            }

            is PaymentEvent.Internal.Subscribed -> {
                val ready = state.content as? PaymentState.Content.Ready
                state { copy(isPaying = false, attempt = null, content = ready?.copy(subscription = event.subscription) ?: content) }
                news(PaymentNews.ShowMessage("Подписка оформлена"))
            }

            PaymentEvent.Internal.PaymentCancelled -> state { copy(isPaying = false) }

            is PaymentEvent.Internal.PaymentFailed -> {
                // Ключ попытки остаётся: следующее нажатие повторит ту же оплату.
                state { copy(isPaying = false) }
                news(PaymentNews.ShowMessage(message(event.failure)))
            }

            is PaymentEvent.Internal.AutoRenewSaved -> {
                val ready = state.content as? PaymentState.Content.Ready ?: return
                state { copy(content = ready.copy(subscription = event.subscription)) }
                news(
                    PaymentNews.ShowMessage(
                        if (event.subscription.autoRenew) "Автопродление включено" else "Автопродление выключено",
                    ),
                )
            }

            is PaymentEvent.Internal.AutoRenewFailed -> {
                val ready = state.content as? PaymentState.Content.Ready ?: return
                val subscription = ready.subscription ?: return
                state { copy(content = ready.copy(subscription = subscription.copy(autoRenew = !subscription.autoRenew))) }
                news(PaymentNews.ShowMessage(message(event.failure)))
            }
        }
    }

    private fun message(failure: PaymentFailure): String = when (failure) {
        PaymentFailure.OFFLINE -> "Нет связи. Деньги не списаны — нажмите ещё раз, когда появится интернет"
        PaymentFailure.DECLINED -> "Оплата не прошла. Деньги не списаны"
        PaymentFailure.UNAVAILABLE -> "Оплата пока недоступна"
    }
}

class PaymentCommandsFlowHandler(
    private val repository: PaymentRepository,
    private val launcher: PaymentLauncher,
) : CommandsFlowHandler<PaymentCommand, PaymentEvent> {

    override fun handle(commands: Flow<PaymentCommand>): Flow<PaymentEvent> = flow {
        commands.collect { command ->
            when (command) {
                is PaymentCommand.Load -> emit(load(command.subject))
                is PaymentCommand.Pay -> pay(command)
                is PaymentCommand.SetAutoRenew -> emit(
                    repository.setAutoRenew(command.coachId, command.enabled).fold(
                        onSuccess = { PaymentEvent.Internal.AutoRenewSaved(it) },
                        onFailure = { PaymentEvent.Internal.AutoRenewFailed(failureOf(it)) },
                    ),
                )
            }
        }
    }

    private suspend fun load(subject: PaymentSubject): PaymentEvent {
        val settings = repository.settings().getOrElse { return PaymentEvent.Internal.LoadFailed(failureOf(it)) }
        val subscription = when (subject) {
            is PaymentSubject.Plan -> null
            is PaymentSubject.Coach -> repository.subscription(subject.coachId)
                .getOrElse { return PaymentEvent.Internal.LoadFailed(failureOf(it)) }
        }
        return PaymentEvent.Internal.Loaded(settings, subscription)
    }

    private suspend fun FlowCollector<PaymentEvent>.pay(command: PaymentCommand.Pay) {
        val key = command.key ?: IdempotencyKey.generate().also { emit(PaymentEvent.Internal.AttemptStarted(it)) }
        val request = when (val subject = command.subject) {
            is PaymentSubject.Plan -> PaymentRequest.Plan(subject.planId, command.price, subject.title)
            is PaymentSubject.Coach -> PaymentRequest.CoachMonth(subject.coachId, command.price, "Месяц с тренером ${subject.name}")
        }
        val receipt = try {
            launcher.pay(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: PaymentCancelledException) {
            emit(PaymentEvent.Internal.PaymentCancelled)
            return
        } catch (failure: Exception) {
            emit(PaymentEvent.Internal.PaymentFailed(failureOf(failure)))
            return
        }
        val event = when (val subject = command.subject) {
            is PaymentSubject.Plan -> repository.buyPlan(subject.planId, receipt, key).fold(
                onSuccess = { PaymentEvent.Internal.PlanPaid(it) },
                onFailure = { PaymentEvent.Internal.PaymentFailed(failureOf(it)) },
            )
            is PaymentSubject.Coach -> repository.subscribe(subject.coachId, receipt, key).fold(
                onSuccess = { PaymentEvent.Internal.Subscribed(it) },
                onFailure = { PaymentEvent.Internal.PaymentFailed(failureOf(it)) },
            )
        }
        emit(event)
    }

    private fun failureOf(failure: Throwable): PaymentFailure {
        if (failure is CancellationException) throw failure
        return when (failure) {
            is DomainError.NetworkUnavailable -> PaymentFailure.OFFLINE
            is DomainError.ValidationError, is DomainError.Forbidden -> PaymentFailure.DECLINED
            else -> PaymentFailure.UNAVAILABLE
        }
    }
}
