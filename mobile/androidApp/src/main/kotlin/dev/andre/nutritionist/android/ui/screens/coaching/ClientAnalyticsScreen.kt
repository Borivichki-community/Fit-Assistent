package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitScreenHeader
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.screens.statistics.KpiGrid
import dev.andre.nutritionist.android.ui.screens.statistics.RankedList
import dev.andre.nutritionist.android.ui.screens.statistics.StrainBars
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.coaching.ClientAnalyticsEvent
import dev.andre.nutritionist.presentation.coaching.ClientAnalyticsUiState
import dev.andre.nutritionist.presentation.coaching.ClientAnalyticsViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun ClientAnalyticsRoute(
    studentId: UserId,
    onBackClick: () -> Unit,
    viewModel: ClientAnalyticsViewModel = koinViewModel(key = "client_analytics_${studentId.raw}"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(studentId) { viewModel.load(studentId) }
    ClientAnalyticsScreen(state, onBackClick, onRetry = { viewModel.dispatch(ClientAnalyticsEvent.Ui.Retry) })
}

/** Аналитика клиента за всё время работы с тренером: сводка, недели, частые блюда и упражнения, замеры. */
@Composable
fun ClientAnalyticsScreen(state: ClientAnalyticsUiState, onBackClick: () -> Unit, onRetry: () -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FitScreenHeader(title = state.title, onBackClick = onBackClick)
            when (val content = state.content) {
                ClientAnalyticsUiState.Content.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FitThemeTokens.colors.emeraldAccent)
                }
                is ClientAnalyticsUiState.Content.Failed -> Column(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.large),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.medium),
                ) {
                    Text(content.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onRetry) { Text(stringResource(R.string.retry_button)) }
                }
                is ClientAnalyticsUiState.Content.Success -> LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("client_analytics"),
                    contentPadding = PaddingValues(Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item("period") {
                        Text(content.periodLabel, style = MaterialTheme.typography.labelLarge, color = FitThemeTokens.colors.emeraldAccent)
                    }
                    item("kpis") { KpiGrid(content.kpis) }
                    item("calories") { StrainBars(content.caloriesTitle, content.calories) }
                    item("workouts") { StrainBars(content.workoutsTitle, content.workouts) }
                    if (content.topDishes.isNotEmpty()) {
                        item("dishes") { RankedList(stringResource(R.string.client_analytics_dishes), content.topDishes, FitThemeTokens.colors.emeraldAccent, "client_analytics_dishes") }
                    }
                    if (content.topExercises.isNotEmpty()) {
                        item("exercises") { RankedList(stringResource(R.string.client_analytics_exercises), content.topExercises, FitThemeTokens.colors.activityAccent, "client_analytics_exercises") }
                    }
                    if (content.progress.isNotEmpty()) {
                        item("progress") { RankedList(stringResource(R.string.statistics_progress_title), content.progress, FitThemeTokens.colors.planAccent, "client_analytics_progress") }
                    }
                    item("bottom") { Box(Modifier.height(Spacing.large)) }
                }
            }
        }
    }
}
