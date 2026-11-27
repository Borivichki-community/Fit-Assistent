package dev.andre.nutritionist.android.ui.screens.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.andre.nutritionist.domain.model.DefaultRegions
import dev.andre.nutritionist.domain.model.OnboardingData
import dev.andre.nutritionist.domain.repository.CatalogRepository
import org.koin.compose.koinInject

/**
 * Stateful Route для пошагового мастера онбординга.
 */
@Composable
fun RegistrationWizardRoute(
    onFinish: (OnboardingData) -> Unit,
    onNavigateBack: () -> Unit = {},
    initialData: OnboardingData = OnboardingData(),
    modifier: Modifier = Modifier,
    catalogRepository: CatalogRepository = koinInject(),
) {
    var regions by remember { mutableStateOf(DefaultRegions.ALL) }
    LaunchedEffect(Unit) {
        catalogRepository.listRegions().onSuccess { loaded ->
            if (loaded.isNotEmpty()) regions = loaded
        }
    }

    RegistrationWizardScreen(
        onFinish = onFinish,
        initialData = initialData,
        regions = regions,
        modifier = modifier,
    )
}
