package dev.andre.nutritionist.android.ui.screens.catalog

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.LoadingContent
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.catalog.CatalogEvent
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
) {
    val extendedColors = FitThemeTokens.colors
    val isBrowseMode = uiState.mode is CatalogLaunchMode.Browse
    var filtersExpanded by remember { mutableStateOf(false) }

    val screenTitle = when (uiState.mode) {
        CatalogLaunchMode.Browse -> stringResource(R.string.catalog_title)
        is CatalogLaunchMode.PickForDiary -> stringResource(R.string.catalog_pick_diary_title)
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
                    isPickIngredientMode = uiState.isPickIngredientMode,
                    hasActiveFilter = uiState.filterType != CatalogFilterType.ALL || uiState.mealFilter != CatalogMealFilter.ALL,
                    filtersExpanded = filtersExpanded,
                    onBackClick = onBackClick,
                    onQueryChanged = { onEvent(CatalogEvent.Ui.QueryChanged(it)) },
                    onClearQuery = { onEvent(CatalogEvent.Ui.ClearQuery) },
                    onToggleFilters = { filtersExpanded = !filtersExpanded },
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Spacer(modifier = Modifier.height(2.dp))

                    // Две большие кнопки вкладок «Все блюда» и «Избранное» по макету fitapp_3 / fitapp_5
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                            badgeCount = uiState.favoriteCount.takeIf { it > 0 },
                            onClick = { onEvent(CatalogEvent.Ui.TabSelected(CatalogTab.FAVORITES)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("catalog_tab_favorites"),
                        )
                    }

                    if (isBrowseMode) {
                        Spacer(modifier = Modifier.height(0.dp))
                    }

                    if (filtersExpanded && !uiState.isPickIngredientMode) {
                        CatalogFilterStrip(
                            filterType = uiState.filterType,
                            mealFilter = uiState.mealFilter,
                            onEvent = onEvent,
                        )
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
                                    text = if (uiState.activeTab == CatalogTab.FAVORITES) {
                                        stringResource(R.string.catalog_empty_favorites)
                                    } else {
                                        stringResource(R.string.catalog_empty_all)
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

                        is CatalogUiState.Content.Success -> {
                            if (content.isSubmitting) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = extendedColors.emeraldAccent,
                                )
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("catalog_items_list"),
                                contentPadding = PaddingValues(bottom = if (isBrowseMode) 84.dp else 18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = uiState.items,
                                    key = { "${it.kind.name}:${it.id}" },
                                ) { item ->
                                    CatalogItemCard(
                                        item = item,
                                        showFavoriteToggle = !uiState.isPickIngredientMode,
                                        showDailyBalanceBar = uiState.activeTab == CatalogTab.FAVORITES,
                                        showFavoritesQuickActions = uiState.activeTab == CatalogTab.FAVORITES && isBrowseMode,
                                        onClick = { onEvent(CatalogEvent.Ui.ItemClicked(item.id, item.kind)) },
                                        onToggleFavorite = { onEvent(CatalogEvent.Ui.ToggleFavorite(item.id, item.kind)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isBrowseMode) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { onEvent(CatalogEvent.Ui.CreateProductClicked) },
                        shape = CircleShape,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("catalog_create_product_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.catalog_add_product),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = { onEvent(CatalogEvent.Ui.AddCustomDishClicked) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extendedColors.emeraldAccent,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("catalog_create_recipe_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.catalog_add_custom_dish),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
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
    isPickIngredientMode: Boolean,
    hasActiveFilter: Boolean,
    filtersExpanded: Boolean,
    onBackClick: (() -> Unit)?,
    onQueryChanged: (String) -> Unit,
    onClearQuery: () -> Unit,
    onToggleFilters: () -> Unit,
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

            if (isBrowseMode) {
                Surface(
                    onClick = onToggleFilters,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(extendedColors.emeraldAccent),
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
                    if (!isPickIngredientMode) {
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
                                    contentDescription = null,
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
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isFavoritesTab) {
                Icon(
                    imageVector = FitIcons.Heart,
                    contentDescription = null,
                    tint = if (selected) darkContent else roseColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
            } else if (selected) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(darkContent),
                )
                Spacer(modifier = Modifier.size(8.dp))
            }

            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 14.sp,
                ),
                color = if (selected) darkContent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )

            if (isFavoritesTab && badgeCount != null) {
                Spacer(modifier = Modifier.size(8.dp))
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
private fun CatalogFilterStrip(
    filterType: CatalogFilterType,
    mealFilter: CatalogMealFilter,
    onEvent: (CatalogEvent.Ui) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = filterType == CatalogFilterType.ALL,
            onClick = { onEvent(CatalogEvent.Ui.FilterTypeSelected(CatalogFilterType.ALL)) },
            label = { Text(stringResource(R.string.catalog_filter_all)) },
            modifier = Modifier.testTag("catalog_filter_all"),
        )
        FilterChip(
            selected = filterType == CatalogFilterType.RECIPES,
            onClick = { onEvent(CatalogEvent.Ui.FilterTypeSelected(CatalogFilterType.RECIPES)) },
            label = { Text(stringResource(R.string.catalog_filter_recipes)) },
            modifier = Modifier.testTag("catalog_filter_recipes"),
        )
        FilterChip(
            selected = filterType == CatalogFilterType.PRODUCTS,
            onClick = { onEvent(CatalogEvent.Ui.FilterTypeSelected(CatalogFilterType.PRODUCTS)) },
            label = { Text(stringResource(R.string.catalog_filter_products)) },
            modifier = Modifier.testTag("catalog_filter_products"),
        )
        FilterChip(
            selected = mealFilter == CatalogMealFilter.ALL,
            onClick = { onEvent(CatalogEvent.Ui.MealFilterSelected(CatalogMealFilter.ALL)) },
            label = { Text(stringResource(R.string.catalog_meal_all)) },
        )
        FilterChip(
            selected = mealFilter == CatalogMealFilter.BREAKFAST,
            onClick = { onEvent(CatalogEvent.Ui.MealFilterSelected(CatalogMealFilter.BREAKFAST)) },
            label = { Text(stringResource(R.string.section_breakfast)) },
        )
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
