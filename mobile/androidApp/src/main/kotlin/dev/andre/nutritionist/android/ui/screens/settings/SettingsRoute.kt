package dev.andre.nutritionist.android.ui.screens.settings

import dev.andre.nutritionist.android.ui.dialogs.rememberProblemReporter
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.diagnostics.JournalExporter
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.auth.AuthConfig
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.export.DiaryReportPdf
import dev.andre.nutritionist.android.settings.AppLocale
import dev.andre.nutritionist.android.ui.openLink
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.presentation.export.DiaryReportDocument
import dev.andre.nutritionist.presentation.settings.SettingsEvent
import dev.andre.nutritionist.presentation.settings.SettingsNews
import dev.andre.nutritionist.presentation.settings.SettingsViewModel
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun SettingsRoute(
    onBackClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onEditSurvey: () -> Unit = {},
    onOpenBlocked: () -> Unit = {},
    viewModel: SettingsViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
    authConfig: AuthConfig = koinInject(),
    dispatchers: CoroutineDispatchers = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // Путь к готовому отчёту переживает пересоздание экрана, пока открыт системный выбор файла.
    var pendingExport by rememberSaveable { mutableStateOf<String?>(null) }
    val noBrowserMessage = stringResource(R.string.link_open_failed)
    val journalFailedMessage = stringResource(R.string.settings_journal_failed)
    val journalTitle = stringResource(R.string.settings_journal_share)

    val saveFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        val report = pendingExport?.let(::File)
        pendingExport = null
        if (report != null) {
            scope.launch {
                val saved = withContext(dispatchers.io) {
                    runCatching {
                        uri?.let { target ->
                            context.contentResolver.openOutputStream(target, "wt")?.use { output ->
                                report.inputStream().use { it.copyTo(output) }
                            }
                        } != null
                    }.also { report.delete() }.getOrDefault(false)
                }
                if (uri != null) viewModel.dispatch(SettingsEvent.Ui.ExportFinished(saved))
            }
        }
    }

    LaunchedEffect(Unit) {
        val userId = authRepository.getUserId()
        if (userId != null) {
            viewModel.dispatch(
                SettingsEvent.Ui.Load(
                    userId = userId,
                    displayName = authRepository.getUserDisplayName(),
                    email = authRepository.getUserEmail(),
                ),
            )
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is SettingsNews.ShowMessage -> launch { snackbarHostState.showSnackbar(news.message) }
                is SettingsNews.SaveExportFile -> {
                    val report = withContext(dispatchers.io) {
                        runCatching { context.printReport(news.document) }.getOrNull()
                    }
                    if (report == null) {
                        viewModel.dispatch(SettingsEvent.Ui.ExportFinished(saved = false))
                    } else {
                        pendingExport = report.path
                        saveFile.launch(news.document.fileName)
                    }
                }
                SettingsNews.AccountDeletionAccepted -> onLogoutClick()
                SettingsNews.ShareJournal -> launch {
                    if (!JournalExporter.share(context, journalTitle)) snackbarHostState.showSnackbar(journalFailedMessage)
                }
                is SettingsNews.ApplyLanguage ->
                    context.findActivity()?.let { AppLocale.apply(it, news.language) }
            }
        }
    }

    val feedbackSubject = stringResource(R.string.settings_feedback)
    val reportProblem = rememberProblemReporter(onMessage = { snackbarHostState.showSnackbar(it) })

    SettingsScreen(
        state = state,
        onOpenBlocked = onOpenBlocked,
        onWriteUs = { reportProblem("feedback: $feedbackSubject") },
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        onManageSessionsClick = {
            if (!context.openLink(authConfig.accountConsoleUri())) {
                scope.launch { snackbarHostState.showSnackbar(noBrowserMessage) }
            }
        },
        onLogoutClick = onLogoutClick,
        onEditSurvey = onEditSurvey,
        snackbarHostState = snackbarHostState,
    )
}

/** Отчёт сначала печатается во временный файл: выбранное место получит уже готовый PDF. */
private fun Context.printReport(document: DiaryReportDocument): File {
    val folder = File(cacheDir, "export").apply { mkdirs() }
    val file = File(folder, document.fileName)
    file.outputStream().use { DiaryReportPdf.write(document, it) }
    return file
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
