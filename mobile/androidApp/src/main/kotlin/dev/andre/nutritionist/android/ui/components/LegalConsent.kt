package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.domain.model.LegalDocuments
import dev.andre.nutritionist.presentation.legal.LegalEvent
import dev.andre.nutritionist.presentation.legal.LegalUiState

/**
 * Один компактный блок: одна отметка («мне от 12 лет, принимаю условия и даю согласие»), меню документов и,
 * если сбор статистики настроен, переключатель аналитики. Внутри по-прежнему три отдельных ответа
 * (возраст, соглашение, согласие на обработку данных), как требует закон, но человек видит одну строку.
 */
@Composable
fun LegalChecks(state: LegalUiState, onEvent: (LegalEvent.Ui) -> Unit, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    val open: (String) -> Unit = { url -> runCatching { uriHandler.openUri(url) } }
    val telemetry = LocalTelemetryChoice.current
    var isMenuOpen by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegalCheck(R.string.legal_all, state.isComplete, "legal_all") { checked ->
            onEvent(LegalEvent.Ui.AdultChanged(checked))
            onEvent(LegalEvent.Ui.TermsChanged(checked))
            onEvent(LegalEvent.Ui.ConsentChanged(checked))
            // Ответ на вопрос о статистике уже дан этим блоком: отдельное окно потом не появится.
            if (checked) telemetry?.let { it.onChange(it.allowed) }
        }
        Box {
            TextButton(onClick = { isMenuOpen = true }, modifier = Modifier.testTag("legal_documents")) {
                Text(stringResource(R.string.legal_documents))
            }
            DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                DocumentItem(R.string.legal_open_terms) { isMenuOpen = false; open(LegalDocuments.TERMS_URL) }
                DocumentItem(R.string.settings_privacy) { isMenuOpen = false; open(LegalDocuments.PRIVACY_URL) }
                DocumentItem(R.string.legal_open_consent) { isMenuOpen = false; open(LegalDocuments.CONSENT_URL) }
            }
        }
        if (telemetry != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.legal_analytics),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = telemetry.allowed,
                    onCheckedChange = telemetry.onChange,
                    modifier = Modifier.testTag("legal_analytics"),
                )
            }
        }
    }
}

@Composable
private fun DocumentItem(label: Int, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick)
}

@Composable
private fun LegalCheck(label: Int, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Список документов одним окном: условия, политика и согласие открываются по ссылкам на сайте. */
@Composable
fun LegalDocumentsDialog(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val open: (String) -> Unit = { url ->
        onDismiss()
        runCatching { uriHandler.openUri(url) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_section_legal)) },
        text = {
            Column {
                TextButton(onClick = { open(LegalDocuments.TERMS_URL) }) { Text(stringResource(R.string.legal_open_terms)) }
                TextButton(onClick = { open(LegalDocuments.PRIVACY_URL) }) { Text(stringResource(R.string.settings_privacy)) }
                TextButton(onClick = { open(LegalDocuments.CONSENT_URL) }) { Text(stringResource(R.string.legal_open_consent)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_close)) } },
    )
}

/** Вошедший без согласия пользуется приложением только после ответа: закрыть окно нельзя. */
@Composable
fun LegalGateDialog(state: LegalUiState, onEvent: (LegalEvent.Ui) -> Unit, onLogout: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.legal_gate_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.legal_gate_text), style = MaterialTheme.typography.bodyMedium)
                LegalChecks(state, onEvent)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(LegalEvent.Ui.AcceptClicked) },
                enabled = state.canAccept,
                modifier = Modifier.testTag("legal_accept"),
            ) { Text(stringResource(R.string.legal_accept)) }
        },
        dismissButton = {
            TextButton(onClick = onLogout, modifier = Modifier.testTag("legal_logout")) {
                Text(stringResource(R.string.profile_logout_button))
            }
        },
    )
}
