package dev.andre.nutritionist.android.ui.screens.payments

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.CoachSubscription
import dev.andre.nutritionist.domain.model.CoachSubscriptionStatus
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.PaymentSettings
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.payments.PaymentEvent
import dev.andre.nutritionist.presentation.payments.PaymentState
import dev.andre.nutritionist.presentation.payments.PaymentSubject
import dev.andre.nutritionist.presentation.payments.PaymentUiStateMapper
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Снимки шторки оплаты (build/payment-snapshots) с настоящим маппером подписей. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class PaymentScreenSnapshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val mapper = PaymentUiStateMapper(TimeZone.UTC)
    private val settings = PaymentSettings(isEnabled = true, isTestMode = true, commissionPercent = 15, coachSubscriptionPrice = Money(9_900))
    private val coach = PaymentSubject.Coach(UserId("coach"), "Анна Смирнова")

    private fun snapshot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            FitAssistantTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.surface) { content() }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/payment-snapshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun activeSubscriptionWithAutoRenew() {
        val events = mutableListOf<PaymentEvent.Ui>()
        val subscription = CoachSubscription(
            coach.coachId, CoachSubscriptionStatus.ACTIVE, true, true, Money(9_900), Instant.parse("2027-01-10T09:00:00Z"),
        )
        val state = mapper.map(PaymentState(coach, PaymentState.Content.Ready(settings, subscription)))
        snapshot("payment_subscription_active") { PaymentScreen(state, onEvent = { events += it }, onClose = {}) }

        compose.onNodeWithTag("payment_status").assertIsDisplayed()
        compose.onNodeWithTag("payment_auto_renew").performClick()
        assertEquals(listOf<PaymentEvent.Ui>(PaymentEvent.Ui.AutoRenewChanged(false)), events)
    }

    @Test
    fun planPurchase() {
        val events = mutableListOf<PaymentEvent.Ui>()
        val plan = PaymentSubject.Plan(MealPlanTemplateId("plan"), "Сушка за 4 недели", Money(99_000))
        val state = mapper.map(PaymentState(plan, PaymentState.Content.Ready(settings)))
        snapshot("payment_plan") { PaymentScreen(state, onEvent = { events += it }, onClose = {}) }

        compose.onNodeWithTag("payment_pay").performClick()
        assertEquals(listOf<PaymentEvent.Ui>(PaymentEvent.Ui.PayClicked), events)
    }
}
