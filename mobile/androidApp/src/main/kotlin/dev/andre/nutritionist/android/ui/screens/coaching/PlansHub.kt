package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.andre.nutritionist.domain.model.PlanKind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.Spacing

/**
 * «Мои планы» с переключателем «Питание | Упражнения»: планы питания и планы тренировок живут раздельно.
 * Планы клиентов открываются из карточки клиента, планы своего тренера — нажатием на тренера.
 */
@Composable
fun PlansHub(
    onDestinationSelected: (AppDestination) -> Unit,
    content: @Composable (Modifier, PlanKind) -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(PlanKind.MEAL) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { FitBottomNavigationBar(AppDestination.MealPlans(), onDestinationSelected) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            PlanKindTabs(kind, onSelect = { kind = it })
            Box(modifier = Modifier.weight(1f)) { content(Modifier.fillMaxSize(), kind) }
        }
    }
}

/** Две кнопки сверху: планы питания и планы упражнений. */
@Composable
fun PlanKindTabs(kind: PlanKind, onSelect: (PlanKind) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.medium, vertical = Spacing.small)
            .testTag("plans_hub_tabs"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        FitChoiceChip(
            label = stringResource(R.string.plans_tab_meals),
            selected = kind == PlanKind.MEAL,
            onClick = { onSelect(PlanKind.MEAL) },
            modifier = Modifier.weight(1f).testTag("plans_tab_meals"),
        )
        FitChoiceChip(
            label = stringResource(R.string.plans_tab_workouts),
            selected = kind == PlanKind.WORKOUT,
            onClick = { onSelect(PlanKind.WORKOUT) },
            modifier = Modifier.weight(1f).testTag("plans_tab_workouts"),
        )
    }
}
