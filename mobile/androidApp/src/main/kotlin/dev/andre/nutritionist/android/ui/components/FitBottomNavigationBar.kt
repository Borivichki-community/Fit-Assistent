package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens

/** Роль вошедшего: первая кнопка панели ведёт тренера к клиентам, клиента — к тренеру. */
val LocalIsCoach = staticCompositionLocalOf { false }

/**
 * Нижняя плавающая панель навигации приложения в стиле Aether Glass / Precision Mint.
 */
@Composable
fun FitBottomNavigationBar(
    currentDestination: AppDestination,
    onDestinationSelected: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    val shadowElevation = if (extendedColors.isDark) 0.dp else 6.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.medium, vertical = Spacing.extraSmall),
        shape = RoundedCornerShape(Spacing.buttonRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel2),
        shadowElevation = shadowElevation,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.extraSmall, horizontal = Spacing.small)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Рацион открывается поиском в дневнике и при добавлении блюда; здесь — работа с тренером.
            val isCoach = LocalIsCoach.current
            val coachingTab = if (isCoach) AppDestination.CoachStudents else AppDestination.StudentCoaching
            BottomNavItem(
                icon = FitIcons.Coach,
                contentDescription = stringResource(if (isCoach) R.string.nav_clients else R.string.nav_coach),
                isSelected = currentDestination == AppDestination.CoachStudents ||
                    currentDestination == AppDestination.StudentCoaching,
                onClick = { onDestinationSelected(coachingTab) },
                modifier = Modifier.weight(1f).testTag("bottom_nav_coaching"),
            )
            BottomNavItem(
                icon = FitIcons.MenuLines,
                contentDescription = stringResource(R.string.nav_meal_plans),
                isSelected = currentDestination is AppDestination.MealPlans,
                onClick = { onDestinationSelected(AppDestination.MealPlans()) },
                modifier = Modifier.weight(1f).testTag("bottom_nav_meal_plans"),
            )
            BottomNavItem(
                icon = FitIcons.Document,
                contentDescription = stringResource(R.string.nav_diary),
                isSelected = currentDestination == AppDestination.Dashboard || currentDestination == AppDestination.Diary,
                onClick = { onDestinationSelected(AppDestination.Dashboard) },
                modifier = Modifier.weight(1f).testTag("bottom_nav_dashboard"),
                emphasized = true,
            )
            BottomNavItem(
                icon = FitIcons.Statistics,
                contentDescription = stringResource(R.string.nav_statistics),
                isSelected = currentDestination == AppDestination.Statistics,
                onClick = { onDestinationSelected(AppDestination.Statistics) },
                modifier = Modifier.weight(1f).testTag("bottom_nav_statistics"),
            )
            BottomNavItem(
                icon = FitIcons.Profile,
                contentDescription = stringResource(R.string.nav_profile),
                isSelected = currentDestination == AppDestination.Profile,
                onClick = { onDestinationSelected(AppDestination.Profile) },
                modifier = Modifier.weight(1f).testTag("bottom_nav_profile"),
            )
        }
    }
}
