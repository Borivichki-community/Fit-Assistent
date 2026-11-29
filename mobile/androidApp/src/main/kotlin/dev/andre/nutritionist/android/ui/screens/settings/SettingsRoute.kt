package dev.andre.nutritionist.android.ui.screens.settings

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
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.auth.AuthConfig
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.settings.AppLocale
import dev.andre.nutritionist.android.ui.openLink
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.presentation.settings.SettingsEvent
import dev.andre.nutritionist.presentation.settings.SettingsNews
import dev.andre.nutritionist.presentation.settings.SettingsViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun SettingsRoute(
    onBackClick: () -> Unit,
    onLogoutClick: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
    authConfig: AuthConfig = koinInject(),
    dispatchers: CoroutineDispatchers = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // Переживает пересоздание экрана, пока открыт системный выбор файла.
    var pendingExport by rememberSaveable { mutableStateOf<String?>(null) }
    val noBrowserMessage = stringResource(R.string.link_open_failed)

    val saveFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val content = pendingExport
        pendingExport = null
        if (uri != null && content != null) {
            scope.launch {
                val saved = withContext(dispatchers.io) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")?.use {
                            it.write(content.encodeToByteArray())
                        } != null
                    }.getOrDefault(false)
                }
                viewModel.dispatch(SettingsEvent.Ui.ExportFinished(saved))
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
                    pendingExport = news.content
                    saveFile.launch(news.fileName)
                }
                is SettingsNews.ApplyLanguage ->
                    context.findActivity()?.let { AppLocale.apply(it, news.language) }
            }
        }
    }

    SettingsScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onBackClick = onBackClick,
        onManageSessionsClick = {
            if (!context.openLink(authConfig.accountConsoleUri())) {
                scope.launch { snackbarHostState.showSnackbar(noBrowserMessage) }
            }
        },
        onLogoutClick = onLogoutClick,
        snackbarHostState = snackbarHostState,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
