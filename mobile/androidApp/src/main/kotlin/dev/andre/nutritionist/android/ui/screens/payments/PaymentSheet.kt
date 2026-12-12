package dev.andre.nutritionist.android.ui.screens.payments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.ui.components.FitSwitchRow
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.payments.PaymentEvent
import dev.andre.nutritionist.presentation.payments.PaymentNews
import dev.andre.nutritionist.presentation.payments.PaymentSubject
import dev.andre.nutritionist.presentation.payments.PaymentUiState
import dev.andre.nutritionist.presentation.payments.PaymentViewModel
import org.koin.androidx.compose.koinViewModel

/**
 * Шторка оплаты: покупка плана или подписка на тренера со статусом и автопродлением.
 * ViewModel переживает поворот экрана; ключ попытки оплаты хранится в ней же.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentSheetRoute(
    subject: PaymentSubject,
    snackbarHostState: SnackbarHostState,
    onDismiss: () -> Unit,
    viewModel: PaymentViewModel = koinViewModel(key = "payment-$subject"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(subject) { viewModel.dispatch(PaymentEvent.Ui.Open(subject)) }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is PaymentNews.ShowMessage -> snackbarHostState.showSnackbar(news.message)
                is PaymentNews.PlanOpened -> Unit
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        PaymentScreen(state = state, onEvent = viewModel::dispatch, onClose = onDismiss)
    }
}

@Composable
fun PaymentScreen(
    state: PaymentUiState,
    onEvent: (PaymentEvent.Ui) -> Unit,
    onClose: () -> Unit,
) {
    val tokens = FitThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.large)
            .padding(bottom = Spacing.large)
            .navigationBarsPadding()
            .testTag("payment_sheet"),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        Text(state.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        if (state.subtitle.isNotBlank()) {
            Text(state.subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (val content = state.content) {
            PaymentUiState.Content.Loading -> Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) { CircularProgressIndicator(color = tokens.emeraldAccent) }

            is PaymentUiState.Content.Error -> {
                Text(content.message, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    OutlinedButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("Закрыть") }
                    Button(onClick = { onEvent(PaymentEvent.Ui.Retry) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Повторить")
                    }
                }
            }

            is PaymentUiState.Content.Ready -> ReadyContent(content, onEvent)
        }
    }
}

@Composable
private fun ReadyContent(content: PaymentUiState.Content.Ready, onEvent: (PaymentEvent.Ui) -> Unit) {
    val tokens = FitThemeTokens.colors
    Text(
        content.priceLabel,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = tokens.emeraldAccent,
    )
    content.statusLabel?.let { status ->
        Surface(
            shape = RoundedCornerShape(50),
            color = if (content.isStatusActive) tokens.emeraldAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
        ) {
            Text(
                status,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (content.isStatusActive) tokens.emeraldAccent else MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp).testTag("payment_status"),
            )
        }
    }
    if (content.showAutoRenew) {
        FitSwitchRow(
            title = "Автопродление",
            subtitle = content.autoRenewHint,
            checked = content.autoRenew,
            onCheckedChange = { onEvent(PaymentEvent.Ui.AutoRenewChanged(it)) },
            modifier = Modifier.testTag("payment_auto_renew"),
        )
    }
    content.disabledNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
    if (content.isPayVisible) {
        Button(
            onClick = { onEvent(PaymentEvent.Ui.PayClicked) },
            enabled = content.isPayEnabled,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = tokens.emeraldAccent),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("payment_pay"),
        ) {
            Text(content.payButtonLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        }
    }
    Text(content.commissionNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    content.testModeNote?.let { note ->
        Surface(shape = RoundedCornerShape(18.dp), color = tokens.activityAccent.copy(alpha = 0.14f)) {
            Text(
                note,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.activityAccent,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
