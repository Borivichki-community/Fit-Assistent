package dev.andre.nutritionist.android.ui.screens.statistics

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.ui.festive.FestiveEmoji
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.StatisticsPeriod
import dev.andre.nutritionist.presentation.statistics.StatisticsEvent
import dev.andre.nutritionist.presentation.statistics.StatisticsUiState

@Composable
fun StatisticsScreen(
    state: StatisticsUiState,
    onEvent: (StatisticsEvent.Ui) -> Unit,
    onDestinationSelected: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
    /** «Мой прогресс»: календарь, выбранный день, фото и динамика. */
    progress: (LazyListScope.() -> Unit)? = null,
    /** Вкладка «Упражнения». */
    exercises: (LazyListScope.() -> Unit)? = null,
    section: StatisticsSection = StatisticsSection.MEALS,
    onSectionSelected: (StatisticsSection) -> Unit = {},
    /** Экспорт всех данных в PDF; null — кнопки нет. */
    onExportClick: (() -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            FitBottomNavigationBar(
                currentDestination = AppDestination.Statistics,
                onDestinationSelected = onDestinationSelected,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("statistics_list"),
            contentPadding = PaddingValues(horizontal = Spacing.medium, vertical = Spacing.small),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item("header") {
                StatisticsHeader(
                    hasNotifications = state.hasNotifications,
                    onNotificationsClick = { onEvent(StatisticsEvent.Ui.NotificationsClicked) },
                    onExportClick = onExportClick,
                )
            }
            item("sections") {
                StatisticsSegments(
                    options = listOf(
                        StatisticsSection.MEALS to stringResource(R.string.statistics_section_meals),
                        StatisticsSection.EXERCISES to stringResource(R.string.statistics_section_exercises),
                        StatisticsSection.PROGRESS to stringResource(R.string.statistics_progress_title),
                    ),
                    selected = section,
                    onSelected = onSectionSelected,
                    accent = FitThemeTokens.colors.emeraldAccent,
                    tagPrefix = "statistics_section",
                )
            }
            when (section) {
                StatisticsSection.MEALS -> mealItems(state, onEvent)
                StatisticsSection.EXERCISES -> exercises?.invoke(this)
                StatisticsSection.PROGRESS -> progress?.invoke(this)
            }
        }
    }
}

/** Вкладки статистики: питание, упражнения и «Мой прогресс». */
enum class StatisticsSection { MEALS, EXERCISES, PROGRESS }

private fun LazyListScope.mealItems(state: StatisticsUiState, onEvent: (StatisticsEvent.Ui) -> Unit) {
            item("range") { RangeNavigator(state, onEvent) }
            item("periods") {
                PeriodTabs(
                    selected = state.period,
                    onSelected = { onEvent(StatisticsEvent.Ui.PeriodSelected(it)) },
                )
            }
            when (val content = state.content) {
                StatisticsUiState.Content.Loading -> item("loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(240.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = FitThemeTokens.colors.emeraldAccent)
                    }
                }

                is StatisticsUiState.Content.Error -> item("error") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.extraLarge),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
                    ) {
                        Text(
                            text = content.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = { onEvent(StatisticsEvent.Ui.Retry) }) {
                            Text(stringResource(R.string.retry_button))
                        }
                    }
                }

                is StatisticsUiState.Content.Success -> {
                    item("kpi") {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StatisticsKpiCard(
                                icon = FitIcons.Flame,
                                accent = FitThemeTokens.colors.activityAccent,
                                caption = stringResource(R.string.statistics_avg_calories),
                                kpi = content.calorieKpi,
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("statistics_kpi_calories"),
                            )
                            StatisticsKpiCard(
                                icon = FitIcons.Wallet,
                                accent = FitThemeTokens.colors.emeraldAccent,
                                caption = stringResource(R.string.statistics_avg_spending),
                                kpi = content.spendingKpi,
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("statistics_kpi_spending"),
                            )
                        }
                    }
                    item("chart") { CalorieChartCard(content.chart, onEvent) }
                    item("expenses") { ExpensesCard(content.expenses) }
                    item("macros") {
                        MacrosCard(content.macros, onToggle = { onEvent(StatisticsEvent.Ui.MacrosToggled) })
                    }
                }
            }
}

/** Переключатель-сегменты: выбранный закрашен цветом раздела. */
@Composable
internal fun <T> StatisticsSegments(
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    accent: androidx.compose.ui.graphics.Color,
    tagPrefix: String,
) {
    StatisticsCard(radius = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEachIndexed { index, (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) accent else MaterialTheme.colorScheme.surfaceContainerLow)
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelected(value) })
                        .padding(vertical = 10.dp)
                        .testTag("${tagPrefix}_$index"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                        color = if (isSelected) androidx.compose.ui.graphics.Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatisticsHeader(
    hasNotifications: Boolean,
    onNotificationsClick: () -> Unit,
    onExportClick: (() -> Unit)? = null,
) {
    val accent = FitThemeTokens.colors.emeraldAccent
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.small),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
                Text(
                    text = stringResource(R.string.statistics_overline),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = accent,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.statistics_title),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                FestiveEmoji("🎄")
            }
        }
        if (onExportClick != null) {
            Surface(
                onClick = onExportClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel2),
                modifier = Modifier.padding(end = 8.dp).size(44.dp).testTag("statistics_export"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FitIcons.Share,
                        contentDescription = stringResource(R.string.settings_export),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Box {
            Surface(
                onClick = onNotificationsClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel2),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FitIcons.Notifications,
                        contentDescription = stringResource(R.string.profile_menu_notifications),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (hasNotifications) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 11.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .testTag("statistics_notification_badge"),
                )
            }
        }
    }
}

@Composable
private fun RangeNavigator(
    state: StatisticsUiState,
    onEvent: (StatisticsEvent.Ui) -> Unit,
) {
    StatisticsCard(radius = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.isNavigationVisible) {
                RangeArrow(
                    isNext = false,
                    enabled = state.canGoBack,
                    onClick = { onEvent(StatisticsEvent.Ui.PreviousClicked) },
                )
            }
            Row(
                modifier = Modifier.weight(1f).height(36.dp),
                horizontalArrangement = Arrangement.spacedBy(Spacing.small, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = FitIcons.Calendar,
                    contentDescription = null,
                    tint = FitThemeTokens.colors.emeraldAccent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = state.rangeLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.isNavigationVisible) {
                RangeArrow(
                    isNext = true,
                    enabled = state.canGoForward,
                    onClick = { onEvent(StatisticsEvent.Ui.NextClicked) },
                )
            }
        }
    }
}

@Composable
private fun RangeArrow(
    isNext: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .testTag(if (isNext) "statistics_next" else "statistics_previous"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isNext) FitIcons.ChevronRight else FitIcons.ChevronLeft,
                contentDescription = stringResource(
                    if (isNext) R.string.statistics_next else R.string.statistics_previous,
                ),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PeriodTabs(
    selected: StatisticsPeriod,
    onSelected: (StatisticsPeriod) -> Unit,
) {
    StatisticsCard(radius = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatisticsPeriod.entries.forEach { period ->
                val isSelected = period == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) {
                                FitThemeTokens.colors.emeraldAccent
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                        )
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelected(period) })
                        .padding(vertical = 10.dp)
                        .testTag("statistics_period_${period.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(periodTitle(period)),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun periodTitle(period: StatisticsPeriod): Int = when (period) {
    StatisticsPeriod.WEEK -> R.string.statistics_period_week
    StatisticsPeriod.MONTH -> R.string.statistics_period_month
    StatisticsPeriod.ALL_TIME -> R.string.statistics_period_all
}

private const val DISABLED_ALPHA = 0.35f
