package dev.andre.nutritionist.android.ui.screens.catalog

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    Text(
                        text = screenTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                if (isBrowseMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onEvent(CatalogEvent.Ui.CreateProductClicked) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("catalog_create_product_btn"),
                        ) {
                            Text(
                                text = stringResource(R.string.catalog_add_product),
                                fontSize = 12.sp,
                            )
                        }
                        Button(
                            onClick = { onEvent(CatalogEvent.Ui.AddCustomDishClicked) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extendedColors.emeraldAccent,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("catalog_create_recipe_btn"),
                        ) {
                            Text(
                                text = stringResource(R.string.catalog_add_custom_dish),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Переключатель вкладок «Все блюда» / «Избранное»
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CatalogTabButton(
                        title = stringResource(R.string.catalog_tab_all),
                        selected = uiState.activeTab == CatalogTab.ALL_DISHES,
                        onClick = { onEvent(CatalogEvent.Ui.TabSelected(CatalogTab.ALL_DISHES)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("catalog_tab_all"),
                    )
                    CatalogTabButton(
                        title = stringResource(R.string.catalog_tab_favorites),
                        selected = uiState.activeTab == CatalogTab.FAVORITES,
                        onClick = { onEvent(CatalogEvent.Ui.TabSelected(CatalogTab.FAVORITES)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("catalog_tab_favorites"),
                    )
                }
            }

            // Поисковая строка
            OutlinedTextField(
                value = uiState.query,
                onValueChange = { onEvent(CatalogEvent.Ui.QueryChanged(it)) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.catalog_search_placeholder),
                        fontSize = 14.sp,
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
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { onEvent(CatalogEvent.Ui.ClearQuery) }) {
                            Icon(
                                imageVector = FitIcons.Close,
                                contentDescription = stringResource(R.string.add_meal_clear_search),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = extendedColors.emeraldAccent,
                    unfocusedBorderColor = extendedColors.glassBorderLevel1,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("catalog_search_input"),
            )

            // Фильтры типа (Все / Рецепты / Продукты) + приёма пищи
            if (!uiState.isPickIngredientMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = uiState.filterType == CatalogFilterType.ALL,
                        onClick = { onEvent(CatalogEvent.Ui.FilterTypeSelected(CatalogFilterType.ALL)) },
                        label = { Text(stringResource(R.string.catalog_filter_all)) },
                        modifier = Modifier.testTag("catalog_filter_all"),
                    )
                    FilterChip(
                        selected = uiState.filterType == CatalogFilterType.RECIPES,
                        onClick = { onEvent(CatalogEvent.Ui.FilterTypeSelected(CatalogFilterType.RECIPES)) },
                        label = { Text(stringResource(R.string.catalog_filter_recipes)) },
                        modifier = Modifier.testTag("catalog_filter_recipes"),
                    )
                    FilterChip(
                        selected = uiState.filterType == CatalogFilterType.PRODUCTS,
                        onClick = { onEvent(CatalogEvent.Ui.FilterTypeSelected(CatalogFilterType.PRODUCTS)) },
                        label = { Text(stringResource(R.string.catalog_filter_products)) },
                        modifier = Modifier.testTag("catalog_filter_products"),
                    )
                    FilterChip(
                        selected = uiState.mealFilter == CatalogMealFilter.ALL,
                        onClick = { onEvent(CatalogEvent.Ui.MealFilterSelected(CatalogMealFilter.ALL)) },
                        label = { Text(stringResource(R.string.catalog_meal_all)) },
                    )
                    FilterChip(
                        selected = uiState.mealFilter == CatalogMealFilter.BREAKFAST,
                        onClick = { onEvent(CatalogEvent.Ui.MealFilterSelected(CatalogMealFilter.BREAKFAST)) },
                        label = { Text(stringResource(R.string.section_breakfast)) },
                    )
                }
            }

            when (val content = uiState.content) {
                CatalogUiState.Content.Loading -> {
                    LoadingContent(modifier = Modifier.fillMaxSize())
                }

                CatalogUiState.Content.Offline -> {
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
                                    onClick = { onEvent(CatalogEvent.Ui.SwitchToFavoritesClicked) },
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
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(
                            items = uiState.items,
                            key = { "${it.kind.name}:${it.id}" },
                        ) { item ->
                            CatalogItemCard(
                                item = item,
                                showFavoriteToggle = !uiState.isPickIngredientMode,
                                onClick = { onEvent(CatalogEvent.Ui.ItemClicked(item.id, item.kind)) },
                                onToggleFavorite = { onEvent(CatalogEvent.Ui.ToggleFavorite(item.id, item.kind)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) extendedColors.emeraldAccent else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
            ),
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
        )
    }
}
