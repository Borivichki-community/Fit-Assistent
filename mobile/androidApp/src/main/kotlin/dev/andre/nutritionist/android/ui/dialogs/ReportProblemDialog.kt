package dev.andre.nutritionist.android.ui.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.presentation.report.ReportProblemEvent
import dev.andre.nutritionist.presentation.report.ReportProblemViewModel
import org.koin.androidx.compose.koinViewModel

/**
 * Подключает «Сообщить об ошибке» к экрану карточки.
 *
 * @return действие, открывающее диалог о карточке с названным предметом.
 */
@Composable
fun rememberProblemReporter(
    onMessage: suspend (String) -> Unit,
    viewModel: ReportProblemViewModel = koinViewModel(),
): (String) -> Unit {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnMessage by rememberUpdatedState(onMessage)
    LaunchedEffect(viewModel) {
        viewModel.news.collect { currentOnMessage(it.message) }
    }
    if (state.subject != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dispatch(ReportProblemEvent.Ui.Dismissed) },
            title = { Text(stringResource(R.string.detail_report_issue)) },
            text = {
                Column {
                    Text(stringResource(R.string.report_problem_hint))
                    OutlinedTextField(
                        value = state.comment,
                        onValueChange = { viewModel.dispatch(ReportProblemEvent.Ui.CommentChanged(it)) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("report_comment"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.dispatch(ReportProblemEvent.Ui.SendClicked) },
                    enabled = state.canSend,
                    modifier = Modifier.testTag("report_send"),
                ) {
                    Text(stringResource(R.string.publications_trust_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dispatch(ReportProblemEvent.Ui.Dismissed) }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
    return { subject -> viewModel.dispatch(ReportProblemEvent.Ui.Opened(subject)) }
}
