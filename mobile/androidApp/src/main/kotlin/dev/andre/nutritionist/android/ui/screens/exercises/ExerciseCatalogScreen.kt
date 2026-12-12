package dev.andre.nutritionist.android.ui.screens.exercises

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.presentation.exercises.ExerciseCatalogEvent
import dev.andre.nutritionist.presentation.exercises.ExerciseCatalogNews
import dev.andre.nutritionist.presentation.exercises.ExerciseCatalogUiState
import dev.andre.nutritionist.presentation.exercises.ExerciseCatalogViewModel
import dev.andre.nutritionist.presentation.exercises.ExerciseItemUi
import org.koin.androidx.compose.koinViewModel

@Composable
fun ExerciseCatalogRoute(
    onDishesClick: () -> Unit,
    onOpenCard: (ExerciseCardId) -> Unit,
    onCreateCard: () -> Unit,
    onDestinationSelected: ((AppDestination) -> Unit)?,
    onBackClick: (() -> Unit)? = null,
    /** Открыт из дня плана: выбранное упражнение сразу встаёт туда. */
    placement: dev.andre.nutritionist.domain.usecase.MealPlanPlacement? = null,
    viewModel: ExerciseCatalogViewModel = koinViewModel(key = placement?.let { "exercise_pick_${it.plans}_${it.dayNumber}" }),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.dispatch(placement?.let { ExerciseCatalogEvent.Ui.OpenedForPlan(it) } ?: ExerciseCatalogEvent.Ui.Opened)
    }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is ExerciseCatalogNews.OpenCard -> onOpenCard(news.id)
                ExerciseCatalogNews.OpenNewCard -> onCreateCard()
                is ExerciseCatalogNews.ShowMessage -> snackbarHostState.showSnackbar(news.message)
                ExerciseCatalogNews.BackToPlan -> onBackClick?.invoke()
            }
        }
    }
    ExerciseCatalogScreen(
        state = state,
        onEvent = viewModel::dispatch,
        onDishesClick = onDishesClick,
        onDestinationSelected = onDestinationSelected,
        onBackClick = onBackClick,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun ExerciseCatalogScreen(
    state: ExerciseCatalogUiState,
    onEvent: (ExerciseCatalogEvent.Ui) -> Unit,
    onDishesClick: () -> Unit,
    onDestinationSelected: ((AppDestination) -> Unit)?,
    onBackClick: (() -> Unit)? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onEvent(ExerciseCatalogEvent.Ui.CreateClicked) },
                containerColor = FitThemeTokens.colors.activityAccent,
                contentColor = Color.Black,
                shape = CircleShape,
                modifier = Modifier.testTag("exercise_create"),
            ) {
                Icon(FitIcons.Plus, contentDescription = stringResource(R.string.exercise_create))
            }
        },
        bottomBar = {
            onDestinationSelected?.let { FitBottomNavigationBar(AppDestination.Recipes, it) }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBackClick != null) {
                    IconButton(onClick = onBackClick) {
                        Icon(FitIcons.ChevronLeft, contentDescription = stringResource(R.string.common_back))
                    }
                }
                CatalogSectionToggle(showExercises = true, onSelect = { if (!it) onDishesClick() })
            }
            OutlinedTextField(
                value = state.query,
                onValueChange = { onEvent(ExerciseCatalogEvent.Ui.QueryChanged(it)) },
                placeholder = { Text(stringResource(R.string.exercise_search_placeholder)) },
                leadingIcon = { Icon(FitIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(Spacing.buttonRadius),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium).testTag("exercise_search"),
            )
            // Вкладки «Все | Избранное | Мои» — сегменты одной «пилюли», как на макете.
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.medium, vertical = Spacing.small),
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    state.tabs.forEach { (tab, label) ->
                        val selected = tab == state.selectedTab
                        Surface(
                            onClick = { onEvent(ExerciseCatalogEvent.Ui.TabSelected(tab)) },
                            shape = RoundedCornerShape(50),
                            color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                            contentColor = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .semantics { this.selected = selected }
                                .testTag("exercise_tab_${tab.name}"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.medium),
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                state.kinds.forEach { (kind, label) ->
                    FitChoiceChip(
                        label = label,
                        selected = kind == state.selectedKind,
                        onClick = { onEvent(ExerciseCatalogEvent.Ui.KindSelected(kind)) },
                    )
                }
            }
            when (val content = state.content) {
                ExerciseCatalogUiState.Content.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FitThemeTokens.colors.activityAccent)
                }
                is ExerciseCatalogUiState.Content.Error -> Column(
                    modifier = Modifier.fillMaxSize().padding(Spacing.large),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.medium, Alignment.CenterVertically),
                ) {
                    Text(content.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { onEvent(ExerciseCatalogEvent.Ui.Retry) }) { Text(stringResource(R.string.retry_button)) }
                }
                is ExerciseCatalogUiState.Content.Empty -> Box(Modifier.fillMaxSize().padding(Spacing.large), contentAlignment = Alignment.Center) {
                    Text(content.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is ExerciseCatalogUiState.Content.Items -> LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("exercise_list"),
                    contentPadding = PaddingValues(start = Spacing.medium, end = Spacing.medium, top = Spacing.small, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    content.note?.let { note ->
                        item("note") { Text(note, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    items(content.items, key = { it.id.raw }) { item ->
                        ExerciseListCard(
                            item = item,
                            onClick = { onEvent(ExerciseCatalogEvent.Ui.CardClicked(item.id)) },
                            onFavorite = { onEvent(ExerciseCatalogEvent.Ui.FavoriteClicked(item.id)) },
                        )
                    }
                }
            }
        }
    }
}

/** Карточка упражнения в списке: значок вида, название, нагрузка, отметки. */
@Composable
fun ExerciseListCard(
    item: ExerciseItemUi,
    onClick: () -> Unit,
    onFavorite: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tokens = FitThemeTokens.colors
    val accent = tokens.activityAccent
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, tokens.glassBorderLevel1),
        modifier = modifier.fillMaxWidth().testTag("exercise_item_${item.id.raw}"),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Обложка: фото упражнения или значок на тёплом градиенте, как у карточек блюд.
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.32f), tokens.sunsetAccent.copy(alpha = 0.18f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val icon = @Composable { Icon(FitIcons.Exercise, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp)) }
                if (item.photo != null) {
                    dev.andre.nutritionist.android.ui.components.RemotePhoto(item.photo, null, Modifier.matchParentSize(), icon)
                } else {
                    icon()
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tag(item.kindLabel, accent)
                    item.badge?.let { Tag(it, tokens.emeraldAccent) }
                }
            }
            if (onFavorite != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        onClick = onFavorite,
                        shape = CircleShape,
                        color = if (item.isFavorite) tokens.sunsetAccent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(48.dp).testTag("exercise_like_${item.id.raw}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (item.isFavorite) FitIcons.Heart else FitIcons.HeartOutline,
                                contentDescription = stringResource(R.string.exercise_like),
                                tint = if (item.isFavorite) tokens.sunsetAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    item.likesLabel?.let { Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
