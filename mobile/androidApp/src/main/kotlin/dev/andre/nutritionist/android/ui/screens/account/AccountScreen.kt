package dev.andre.nutritionist.android.ui.screens.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.presentation.account.AccountEvent
import dev.andre.nutritionist.presentation.account.AccountNews
import dev.andre.nutritionist.presentation.account.AccountUiState
import dev.andre.nutritionist.presentation.account.AccountViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun AccountRoute(onBackClick: () -> Unit, viewModel: AccountViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.dispatch(AccountEvent.Ui.Opened) }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                AccountNews.Leave -> onBackClick()
                // Показ сообщения не задерживает следующий уход с экрана.
                is AccountNews.ShowMessage -> launch { snackbar.showSnackbar(news.message) }
            }
        }
    }
    BackHandler { viewModel.dispatch(AccountEvent.Ui.BackRequested) }
    AccountScreen(state, viewModel::dispatch, snackbar)
}

/** Имя и фамилия редактируются и сохраняются при уходе; имя пользователя и почту поменять нельзя. */
@Composable
fun AccountScreen(
    state: AccountUiState,
    onEvent: (AccountEvent.Ui) -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(
                title = stringResource(R.string.account_title),
                onBackClick = { onEvent(AccountEvent.Ui.BackRequested) },
            )
            if (state.isSaving) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.medium),
            ) {
                if (state.isLoading) CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!state.isLoading && state.errorMessage == null) {
                    OutlinedTextField(
                        value = state.firstName,
                        onValueChange = { onEvent(AccountEvent.Ui.FirstNameChanged(it)) },
                        label = { Text(stringResource(R.string.account_first_name)) },
                        singleLine = true,
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth().testTag("account_first_name"),
                    )
                    OutlinedTextField(
                        value = state.lastName,
                        onValueChange = { onEvent(AccountEvent.Ui.LastNameChanged(it)) },
                        label = { Text(stringResource(R.string.account_last_name)) },
                        singleLine = true,
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth().testTag("account_last_name"),
                    )
                    OutlinedTextField(
                        value = state.username,
                        onValueChange = {},
                        label = { Text(stringResource(R.string.account_username)) },
                        supportingText = { Text(stringResource(R.string.account_read_only)) },
                        enabled = false,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("account_username"),
                    )
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = {},
                        label = { Text(stringResource(R.string.account_email)) },
                        supportingText = { Text(stringResource(R.string.account_read_only)) },
                        enabled = false,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("account_email"),
                    )
                    Text(
                        stringResource(R.string.account_autosave_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
