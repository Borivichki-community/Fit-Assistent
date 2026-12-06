package dev.andre.nutritionist.android.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import dev.andre.nutritionist.presentation.addmeal.NewCardKind
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.addmeal.AddMealEvent
import dev.andre.nutritionist.presentation.addmeal.AddMealUiState

/**
 * Модальная шторка выбора способа добавления приёма пищи по макету fitapp_4 (без локального поиска).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMealBottomSheet(
    uiState: AddMealUiState,
    onEvent: (AddMealEvent.Ui) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extendedColors = FitThemeTokens.colors

    ModalBottomSheet(
        onDismissRequest = { onEvent(AddMealEvent.Ui.Dismiss) },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = null,
        modifier = modifier.testTag("add_meal_bottom_sheet"),
    ) {
        AddMealBottomSheetContent(
            uiState = uiState,
            onEvent = onEvent,
            borderColor = extendedColors.glassBorderLevel2,
        )
    }
}

@Composable
internal fun AddMealBottomSheetContent(
    uiState: AddMealUiState,
    onEvent: (AddMealEvent.Ui) -> Unit,
    borderColor: Color = FitThemeTokens.colors.glassBorderLevel2,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Drag handle по центру + заголовок слота + круглая кнопка закрытия справа
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
        ) {
            Text(
                text = uiState.mealTypeTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.CenterStart),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(width = 40.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
            )

            Surface(
                onClick = { onEvent(AddMealEvent.Ui.Dismiss) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(32.dp)
                    .testTag("add_meal_close_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FitIcons.Close,
                        contentDescription = stringResource(R.string.add_meal_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Главная кнопка перехода в Каталог (@fitapp_3 «Все блюда» в режиме PickForDiary)
        Surface(
            onClick = { onEvent(AddMealEvent.Ui.OpenCatalogAllClicked) },
            shape = RoundedCornerShape(16.dp),
            color = extendedColors.emeraldAccent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.36f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("add_meal_open_catalog"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extendedColors.emeraldAccent.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.32f)),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.Search,
                            contentDescription = null,
                            tint = extendedColors.emeraldAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.add_meal_open_catalog_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.add_meal_open_catalog_subtitle),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = extendedColors.emeraldAccent.copy(alpha = 0.18f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.ChevronRight,
                            contentDescription = null,
                            tint = extendedColors.emeraldAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // Веер способов генерации раскрывается над плитками
        var isGenerateFanOpen by rememberSaveable { mutableStateOf(false) }
        AnimatedVisibility(visible = isGenerateFanOpen) {
            GenerateFan(onEvent = onEvent)
        }

        // 3 колонки быстрых действий: генерация, свой рецепт, свой продукт
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickActionTile(
                title = stringResource(R.string.add_meal_action_ai),
                icon = FitIcons.Sparkle,
                containerBrush = Brush.verticalGradient(
                    colors = listOf(
                        extendedColors.emeraldAccent.copy(alpha = 0.14f),
                        extendedColors.emeraldAccent.copy(alpha = 0.05f),
                    ),
                ),
                borderColor = extendedColors.emeraldAccent.copy(alpha = 0.30f),
                iconBoxColor = extendedColors.emeraldAccent.copy(alpha = 0.16f),
                iconBoxBorderColor = extendedColors.emeraldAccent.copy(alpha = 0.30f),
                iconTint = extendedColors.emeraldAccent,
                textColor = MaterialTheme.colorScheme.onSurface,
                isBold = true,
                onClick = { isGenerateFanOpen = !isGenerateFanOpen },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("add_meal_stub_ai"),
            )

            listOf(
                Triple(NewCardKind.RECIPE, R.string.add_meal_action_create_recipe, FitIcons.Bowl),
                Triple(NewCardKind.PRODUCT, R.string.add_meal_action_create_product, FitIcons.MealForkKnife),
            ).forEach { (kind, title, icon) ->
                QuickActionTile(
                    title = stringResource(title),
                    icon = icon,
                    containerBrush = Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ),
                    borderColor = extendedColors.glassBorderLevel1,
                    iconBoxColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                    iconBoxBorderColor = extendedColors.glassBorderLevel1,
                    iconTint = extendedColors.emeraldAccent,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    isBold = false,
                    onClick = { onEvent(AddMealEvent.Ui.CreateCardClicked(kind)) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("add_meal_create_${kind.name.lowercase()}"),
                )
            }
        }

        // Нижняя широкая кнопка «Моя сохранённая еда» -> Каталог (@fitapp_5 «Избранное»)
        Surface(
            onClick = { onEvent(AddMealEvent.Ui.SavedFoodClicked) },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("add_meal_stub_saved_food"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extendedColors.emeraldAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.24f)),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.SavedFoodBox,
                            contentDescription = null,
                            tint = extendedColors.emeraldAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.add_meal_saved_food_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.add_meal_saved_food_subtitle),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Три способа генерации веером: средний поднят выше крайних. Пока работает только текст. */
@Composable
private fun GenerateFan(onEvent: (AddMealEvent.Ui) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("add_meal_generate_fan"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom,
    ) {
        FanButton(
            title = stringResource(R.string.add_meal_generate_camera),
            icon = FitIcons.Camera,
            isLocked = true,
            lift = 0.dp,
            tag = "add_meal_generate_camera",
            onClick = { onEvent(AddMealEvent.Ui.TakePhotoClicked) },
        )
        FanButton(
            title = stringResource(R.string.add_meal_generate_text),
            icon = FitIcons.Sparkle,
            isLocked = false,
            lift = 18.dp,
            tag = "add_meal_generate_text",
            onClick = { onEvent(AddMealEvent.Ui.AiGenerateClicked) },
        )
        FanButton(
            title = stringResource(R.string.add_meal_generate_voice),
            icon = FitIcons.Mic,
            isLocked = true,
            lift = 0.dp,
            tag = "add_meal_generate_voice",
            onClick = { onEvent(AddMealEvent.Ui.VoiceAssistantClicked) },
        )
    }
}

@Composable
private fun FanButton(
    title: String,
    icon: ImageVector,
    isLocked: Boolean,
    lift: Dp,
    tag: String,
    onClick: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    val lockedDescription = stringResource(R.string.add_meal_locked)
    Column(
        modifier = Modifier.padding(bottom = lift),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            onClick = onClick,
            enabled = !isLocked,
            shape = CircleShape,
            color = if (isLocked) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                extendedColors.emeraldAccent
            },
            border = BorderStroke(1.dp, extendedColors.glassBorderLevel2),
            modifier = Modifier.size(56.dp).testTag(tag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (isLocked) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = if (isLocked) "$title 🔒" else title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = if (isLocked) Modifier.semantics { contentDescription = lockedDescription } else Modifier,
        )
    }
}

@Composable
internal fun QuickActionTile(
    title: String,
    icon: ImageVector,
    containerBrush: Brush,
    borderColor: Color,
    iconBoxColor: Color,
    iconBoxBorderColor: Color,
    iconTint: Color,
    textColor: Color,
    isBold: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(containerBrush)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = iconBoxColor,
                border = BorderStroke(1.dp, iconBoxBorderColor),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = 14.sp,
                ),
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )        }
    }
}
