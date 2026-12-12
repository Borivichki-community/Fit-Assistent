package dev.andre.nutritionist.android.ui.screens.payments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.coachoffer.CoachOfferUi
import dev.andre.nutritionist.presentation.payments.PaymentSubject

/**
 * Подписка на тренера и покупка его платных планов на странице тренера.
 * Отдельный блок под предложением тренера: сама страница (CoachOfferSection) не меняется.
 */
@Composable
fun CoachPaymentsSection(
    coachId: UserId,
    offer: CoachOfferUi,
    snackbarHostState: SnackbarHostState,
) {
    if (!offer.canPay) return
    // Открытая шторка переживает поворот экрана: запоминаем, что оплачивалось.
    var openPlanKey by rememberSaveable(coachId) { mutableStateOf<String?>(null) }
    var subscriptionOpen by rememberSaveable(coachId) { mutableStateOf(false) }
    val paidPlans = offer.plans.filter { it.saleMinor > 0L }
    val accent = FitThemeTokens.colors.emeraldAccent

    Column(
        modifier = Modifier.fillMaxWidth().testTag("coach_payments"),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        OutlinedButton(
            onClick = { subscriptionOpen = true },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("coach_subscription_open"),
        ) {
            Text("Подписка на тренера", color = accent, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        }
        paidPlans.forEach { plan ->
            OutlinedButton(
                onClick = { openPlanKey = plan.key },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("coach_plan_buy_${plan.key}"),
            ) {
                Text("Купить «${plan.title}» · ${plan.price}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    if (subscriptionOpen) {
        PaymentSheetRoute(
            subject = PaymentSubject.Coach(coachId, name = ""),
            snackbarHostState = snackbarHostState,
            onDismiss = { subscriptionOpen = false },
        )
    }
    paidPlans.firstOrNull { it.key == openPlanKey }?.let { plan ->
        PaymentSheetRoute(
            subject = PaymentSubject.Plan(MealPlanTemplateId(plan.key), plan.title, Money(plan.saleMinor)),
            snackbarHostState = snackbarHostState,
            onDismiss = { openPlanKey = null },
        )
    }
}
