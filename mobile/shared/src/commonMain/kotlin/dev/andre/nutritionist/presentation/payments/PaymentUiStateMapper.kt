package dev.andre.nutritionist.presentation.payments

import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.CoachSubscription
import dev.andre.nutritionist.domain.model.CoachSubscriptionStatus
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

data class PaymentUiState(
    val title: String = "",
    val subtitle: String = "",
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content

        data class Error(val message: String) : Content

        data class Ready(
            /** «99 ₽ в месяц», «990 ₽». */
            val priceLabel: String,
            /** «Подписка до 10.01.2027»; null — показывать нечего. */
            val statusLabel: String?,
            val isStatusActive: Boolean,
            val payButtonLabel: String,
            val isPayVisible: Boolean,
            val isPayEnabled: Boolean,
            val showAutoRenew: Boolean,
            val autoRenew: Boolean,
            val autoRenewHint: String,
            val commissionNote: String,
            /** «Тестовый режим: деньги не списываются»; null — настоящая оплата. */
            val testModeNote: String?,
            /** Оплата выключена на сервере. */
            val disabledNote: String?,
        ) : Content
    }
}

class PaymentUiStateMapper(
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : UiStateMapper<PaymentState, PaymentUiState> {

    override fun map(state: PaymentState): PaymentUiState {
        val subject = state.subject ?: return PaymentUiState()
        val (title, subtitle) = when (subject) {
            is PaymentSubject.Plan -> "Покупка плана" to subject.title
            is PaymentSubject.Coach -> "Подписка на тренера" to subject.name
        }
        val content = when (val content = state.content) {
            PaymentState.Content.Loading -> PaymentUiState.Content.Loading
            is PaymentState.Content.Error -> PaymentUiState.Content.Error(
                when (content.failure) {
                    PaymentFailure.OFFLINE -> "Нет связи. Оплата работает только с интернетом"
                    PaymentFailure.DECLINED, PaymentFailure.UNAVAILABLE -> "Оплата сейчас недоступна, попробуйте позже"
                },
            )
            is PaymentState.Content.Ready -> ready(state, subject, content)
        }
        return PaymentUiState(title, subtitle, content)
    }

    private fun ready(
        state: PaymentState,
        subject: PaymentSubject,
        content: PaymentState.Content.Ready,
    ): PaymentUiState.Content.Ready {
        val settings = content.settings
        val commission = "${settings.commissionPercent}% — комиссия сервиса, остальное получает тренер"
        val testNote = if (settings.isTestMode) "Тестовый режим: деньги не списываются" else null
        val disabled = if (settings.isEnabled) null else "Оплата пока не подключена"
        return when (subject) {
            is PaymentSubject.Plan -> {
                val price = MoneyFormatter.format(subject.price)
                val bought = content.purchase != null
                PaymentUiState.Content.Ready(
                    priceLabel = price,
                    statusLabel = if (bought) "План куплен и открыт" else null,
                    isStatusActive = bought,
                    payButtonLabel = if (state.isPaying) "Оплата…" else "Купить за $price",
                    isPayVisible = !bought,
                    isPayEnabled = settings.isEnabled && !state.isPaying,
                    showAutoRenew = false,
                    autoRenew = false,
                    autoRenewHint = "",
                    commissionNote = commission,
                    testModeNote = testNote,
                    disabledNote = disabled,
                )
            }
            is PaymentSubject.Coach -> {
                val subscription = content.subscription
                val monthly = MoneyFormatter.format(settings.coachSubscriptionPrice)
                val active = subscription?.isActive == true
                PaymentUiState.Content.Ready(
                    priceLabel = "$monthly в месяц",
                    statusLabel = status(subscription),
                    isStatusActive = active,
                    payButtonLabel = when {
                        state.isPaying -> "Оплата…"
                        subscription?.status == CoachSubscriptionStatus.EXPIRED -> "Возобновить за $monthly"
                        else -> "Оформить за $monthly"
                    },
                    isPayVisible = !active,
                    isPayEnabled = settings.isEnabled && !state.isPaying,
                    showAutoRenew = active,
                    autoRenew = subscription?.autoRenew == true,
                    autoRenewHint = if (subscription?.autoRenew == true) {
                        "Каждый месяц спишется $monthly. Отключить можно в любой момент"
                    } else {
                        "Подписка закончится в конце оплаченного месяца"
                    },
                    commissionNote = commission,
                    testModeNote = testNote,
                    disabledNote = disabled,
                )
            }
        }
    }

    private fun status(subscription: CoachSubscription?): String? = when {
        subscription == null -> null
        subscription.isActive -> subscription.periodEnd?.let { "Подписка действует до ${date(it)}" } ?: "Подписка действует"
        subscription.status == CoachSubscriptionStatus.NONE -> null
        else -> "Подписка закончилась — доступ к тренеру закрыт"
    }

    private fun date(instant: Instant): String {
        val date = instant.toLocalDateTime(timeZone).date
        return "${date.dayOfMonth.toString().padStart(2, '0')}.${date.monthNumber.toString().padStart(2, '0')}.${date.year}"
    }
}
