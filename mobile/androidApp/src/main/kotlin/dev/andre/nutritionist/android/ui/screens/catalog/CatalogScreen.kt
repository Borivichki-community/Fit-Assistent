package dev.andre.nutritionist.android.ui.screens.catalog

import androidx.compose.ui.semantics.Role
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.screens.exercises.CatalogSectionToggle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.catalog.CatalogEvent
import dev.andre.nutritionist.domain.model.CatalogNutritionFilter
import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.presentation.catalog.CatalogFilterSheet
import dev.andre.nutritionist.presentation.catalog.CatalogFilterType
import dev.andre.nutritionist.presentation.catalog.CatalogLaunchMode
import dev.andre.nutritionist.presentation.catalog.CatalogMealFilter
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.presentation.catalog.CatalogUiState

@Composable
fun CatalogScreen(
    uiState: CatalogUiState,
    onEvent: (CatalogEvent.Ui) -> Unit,
    onBackClick: (() -> Unit)? = null,
    onDestinationSelected: (AppDestination) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
    /** В каталоге заголовок — переключатель «Блюда | Упражнения»; null — обычный заголовок. */
    onExercisesClick: (() -> Unit)? = null,
) {
    val extendedColors = FitThemeTokens.colors
    val isBrowseMode = uiState.mode is CatalogLaunchMode.Browse
    val filtersExpanded = uiState.filterSheet is CatalogFilterSheet.Editing

    CatalogNutritionFilterDialog(
        sheet = uiState.filterSheet,
        mealFilter = uiState.mealFilter,
        // Каталог пока не получает приём пищи блюд, и этот фильтр всегда давал пустой список.
        showMealFilter = false,
        onEvent = onEvent,
        summaryLabel = uiState.filterSummaryLabel,
        filters = {
            CatalogFilterStrip(
                filterType = uiState.filterType,
                sources = uiState.sources,
                allowTypeSelection = !uiState.isPickIngredientMode,
                onEvent = onEvent,
            )
        },
    )

    val screenTitle = when (uiState.mode) {
        CatalogLaunchMode.Browse -> stringResource(R.string.catalog_title)
        is CatalogLaunchMode.PickForDiary -> stringResource(R.string.catalog_pick_diary_title)
        is CatalogLaunchMode.PickForPlan -> stringResource(R.string.add_to_plan_confirm)
        CatalogLaunchMode.PickIngredient -> stringResource(R.string.catalog_pick_ingredient_title)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isBrowseMode) {
                FitBottomNavigationBar(
                    currentDestination = AppDestination.Recipes,
                    onDestinationSelected = onDestinationSelected,
                )
            }
        },
        modifier = modifier,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                CatalogHeader(
                    screenTitle = screenTitle,
                    query = uiState.query,
                    isBrowseMode = isBrowseMode,
                    hasActiveFilter = uiState.selectedTypes.isNotEmpty() || uiState.sources.isNotEmpty() ||
                        uiState.nutritionFilter != CatalogNutritionFilter() || uiState.mealFilter != CatalogMealFilter.ALL,
                    filtersExpanded = filtersExpanded,
                    onBackClick = onBackClick,
                    onQueryChanged = { onEvent(CatalogEvent.Ui.QueryChanged(it)) },
                    onClearQuery = { onEvent(CatalogEvent.Ui.ClearQuery) },
                    onToggleFilters = { onEvent(CatalogEvent.Ui.OpenFilters) },
                    onExercisesClick = onExercisesClick,
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Spacer(modifier = Modifier.height(2.dp))

                    // Большие кнопки вкладок «Все блюда», «Избранное» и «Мои» — как вкладки каталога упражнений.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CatalogBigTabButton(
                            title = stringResource(R.string.catalog_tab_all),
                            selected = uiState.activeTab == CatalogTab.ALL_DISHES,
                            isFavoritesTab = false,
                            badgeCount = null,
                            onClick = { onEvent(CatalogEvent.Ui.TabSelected(CatalogTab.ALL_DISHES)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("catalog_tab_all"),
                        )
                        CatalogBigTabButton(
                            title = stringResource(R.string.catalog_tab_favorites),
                            selected = uiState.activeTab == CatalogTab.FAVORITES,
                            isFavoritesTab = true,
                            // Счётчик не помещается рядом с «Избранное», когда вкладок три.
                            badgeCount = null,
                            onClick = { onEvent(CatalogEvent.Ui.TabSelected(CatalogTab.FAVORITES)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("catalog_tab_favorites"),
                        )
                        CatalogBigTabButton(
                            title = stringResource(R.string.catalog_tab_mine),
                            selected = uiState.activeTab == CatalogTab.MINE,
                            isFavoritesTab = false,
                            badgeCount = null,
                            onClick = { onEvent(CatalogEvent.Ui.TabSelected(CatalogTab.MINE)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("catalog_tab_mine"),
                        )
                    }

                    uiState.offlineNotice?.let { notice ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).testTag("catalog_offline_notice"),
                            )
                            TextButton(onClick = { onEvent(CatalogEvent.Ui.Retry) }) {
                                Text(stringResource(R.string.retry_button))
                            }
                        }
                    }

                    when (val content = uiState.content) {
                        CatalogUiState.Content.Loading -> {
                            LoadingContent(modifier = Modifier.fillMaxSize())
                        }

                        CatalogUiState.Content.Offline -> {
                            CatalogOfflineCard(
                                onSwitchToFavorites = { onEvent(CatalogEvent.Ui.SwitchToFavoritesClicked) },
                            )
                        }

                        CatalogUiState.Content.Empty -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp)
                                    .testTag("catalog_empty_state"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (uiState.isEmptyWithDietTags) {
                                        stringResource(R.string.catalog_empty_diet_tags)
                                    } else {
                                        when (uiState.activeTab) {
                                            CatalogTab.ALL_DISHES -> stringResource(R.string.catalog_empty_all)
                                            CatalogTab.FAVORITES -> stringResource(R.string.catalog_empty_favorites)
                                            CatalogTab.MINE -> stringResource(R.string.catalog_empty_mine)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        is CatalogUiState.Content.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = content.message,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                )
                                TextButton(onClick = { onEvent(CatalogEvent.Ui.Retry) }) {
                                    Text(stringResource(R.string.retry_button))
                                }
                            }
                        }

                        CatalogUiState.Content.Success -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("catalog_items_list"),
                                contentPadding = PaddingValues(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = uiState.items,
                                    key = { "${it.kind.name}:${it.id}" },
                                ) { item ->
                                    CatalogItemCard(
                                        item = item,
                                        showFavoriteToggle = !uiState.isPickIngredientMode,
                                        compact = uiState.activeTab != CatalogTab.ALL_DISHES,
                                        onClick = { onEvent(CatalogEvent.Ui.ItemClicked(item.id, item.kind)) },
                                        onToggleFavorite = { onEvent(CatalogEvent.Ui.ToggleFavorite(item.id, item.kind)) },
                                        onAuthorClick = {
                                            item.authorId?.let { onEvent(CatalogEvent.Ui.AuthorClicked(it)) }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogHeader(
    screenTitle: String,
    query: String,
    isBrowseMode: Boolean,
    hasActiveFilter: Boolean,
    filtersExpanded: Boolean,
    onBackClick: (() -> Unit)?,
    onQueryChanged: (String) -> Unit,
    onClearQuery: () -> Unit,
    onToggleFilters: () -> Unit,
    onExercisesClick: (() -> Unit)? = null,
) {
    val extendedColors = FitThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (onBackClick != null) {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = FitIcons.ChevronLeft,
                            contentDescription = stringResource(R.string.common_back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(extendedColors.emeraldAccent),
                        )
                        Text(
                            text = stringResource(R.string.catalog_brand_subtitle),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = extendedColors.emeraldAccent.copy(alpha = 0.85f),
                        )
                    }
                    if (onExercisesClick != null) {
                        CatalogSectionToggle(showExercises = false, onSelect = { if (it) onExercisesClick() })
                    } else {
                        Text(
                            text = screenTitle,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 24.sp,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }

        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChanged,
            placeholder = {
                Text(
                    text = stringResource(R.string.catalog_search_placeholder),
                    fontSize = 13.sp,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = FitIcons.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = onClearQuery,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = FitIcons.Close,
                                contentDescription = stringResource(R.string.add_meal_clear_search),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = onToggleFilters,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (filtersExpanded || hasActiveFilter) {
                                extendedColors.emeraldAccent.copy(alpha = 0.55f)
                            } else {
                                extendedColors.glassBorderLevel1
                            },
                        ),
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("catalog_filters_toggle"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FitIcons.Sliders,
                                contentDescription = stringResource(R.string.catalog_nutrition_filters),
                                tint = if (filtersExpanded || hasActiveFilter) {
                                    extendedColors.emeraldAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedBorderColor = extendedColors.emeraldAccent.copy(alpha = 0.7f),
                unfocusedBorderColor = extendedColors.glassBorderLevel1,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("catalog_search_input"),
        )
    }
    HorizontalDivider(color = extendedColors.glassBorderLevel1.copy(alpha = 0.5f))
}

@Composable
private fun CatalogBigTabButton(
    title: String,
    selected: Boolean,
    isFavoritesTab: Boolean,
    badgeCount: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    val activeBg = extendedColors.emeraldAccent
    val inactiveBg = MaterialTheme.colorScheme.surfaceContainerLow
    val darkContent = Color(0xFF04140C)
    val roseColor = Color(0xFFF43F5E)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) activeBg else inactiveBg,
        border = if (selected) null else BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        shadowElevation = if (selected) 8.dp else 0.dp,
        modifier = modifier.height(48.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isFavoritesTab) {
                Icon(
                    imageVector = FitIcons.Heart,
                    contentDescription = null,
                    tint = if (selected) darkContent else roseColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.size(4.dp))
            } else if (selected) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(darkContent),
                )
                Spacer(modifier = Modifier.size(6.dp))
            }

            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 13.sp,
                ),
                color = if (selected) darkContent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )

            if (isFavoritesTab && badgeCount != null) {
                Spacer(modifier = Modifier.size(6.dp))
                Surface(
                    shape = CircleShape,
                    color = if (selected) {
                        darkContent.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                        ),
                        color = if (selected) darkContent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CatalogFilterStrip(
    filterType: CatalogFilterType,
    sources: Set<CatalogSearchSource>,
    allowTypeSelection: Boolean,
    onEvent: (CatalogEvent.Ui) -> Unit,
) {
    val accent = FitThemeTokens.colors.emeraldAccent
    Column(
        modifier = Modifier.fillMaxWidth().testTag("catalog_filter_row"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (allowTypeSelection) {
            FilterSectionLabel(stringResource(R.string.catalog_filter_section_type))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                listOf(
                    Triple(CatalogFilterType.ALL, R.string.catalog_filter_all, "catalog_filter_all"),
                    Triple(CatalogFilterType.RECIPES, R.string.catalog_filter_recipes_plural, "catalog_filter_recipes"),
                    Triple(CatalogFilterType.PRODUCTS, R.string.catalog_filter_products_plural, "catalog_filter_products"),
                ).forEach { (type, label, tag) ->
                    val selected = type == filterType
                    Surface(
                        onClick = { onEvent(CatalogEvent.Ui.FilterTypeChosen(type)) },
                        shape = RoundedCornerShape(13.dp),
                        color = if (selected) accent else Color.Transparent,
                        modifier = Modifier.weight(1f).height(44.dp).testTag(tag),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) Color(0xFF04140C) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        FilterSectionLabel(stringResource(R.string.catalog_filter_section_source))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CatalogSearchSource.entries.filterNot { it == CatalogSearchSource.ALL }.forEach { option ->
                val label = when (option) {
                    CatalogSearchSource.ALL -> R.string.catalog_source_all
                    CatalogSearchSource.SYSTEM -> R.string.catalog_source_system
                    CatalogSearchSource.MINE -> R.string.catalog_source_mine
                    CatalogSearchSource.COMMUNITY -> R.string.catalog_source_community
                }
                FitChoiceChip(
                    label = stringResource(label),
                    selected = option in sources,
                    onClick = { onEvent(CatalogEvent.Ui.SourceSelected(option)) },
                    role = Role.Checkbox,
                    modifier = Modifier.testTag("catalog_source_${option.name}"),
                )
            }
        }
    }
}

@Composable
private fun CatalogOfflineCard(
    onSwitchToFavorites: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("catalog_offline_state"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.catalog_offline_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.catalog_offline_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onSwitchToFavorites,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extendedColors.emeraldAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("catalog_switch_favorites_btn"),
                ) {
                    Text(stringResource(R.string.catalog_offline_switch_favorites))
                }
            }
        }
    }
}
