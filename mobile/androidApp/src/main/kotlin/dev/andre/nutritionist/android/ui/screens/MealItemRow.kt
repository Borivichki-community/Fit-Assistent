package dev.andre.nutritionist.android.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.model.MealRecordUiModel

/**
 * Карточка добавленного блюда/товара в слоте приёма пищи по макету fitapp_1.
 * Отображает реальные расчёты из [MealRecordUiModel]: КБЖУ, стоимость, время и долю в дневном балансе.
 * Поддерживает перетаскивание в другой приём пищи после долгого зажатия.
 */
@Composable
fun MealItemRow(
    entry: MealRecordUiModel,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit = {},
    onFavoriteClick: () -> Unit = {},
    onScalePortion: (Double) -> Unit = {},
    showDeleteHint: Boolean = false,
    isDragging: Boolean = false,
    onDragStart: (Offset) -> Unit = {},
    onDragDelta: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    canDelete: Boolean = true,
    modifier: Modifier = Modifier,
    /** Только просмотр: без удаления, перетаскивания, избранного и изменения порций (дневник клиента у тренера). */
    readOnly: Boolean = false,
) {
    val extendedColors = FitThemeTokens.colors
    val shadowElevation = if (extendedColors.isDark) 0.dp else 2.dp
    val haptics = LocalHapticFeedback.current
    var boundsInWindow by remember { mutableStateOf(Rect.Zero) }
    val currentDragStart by rememberUpdatedState(onDragStart)
    val currentDragDelta by rememberUpdatedState(onDragDelta)
    val currentDragEnd by rememberUpdatedState(onDragEnd)
    val currentDragCancel by rememberUpdatedState(onDragCancel)

    val dismissState = rememberSwipeToDismissBoxState()
    val deleteLabel = stringResource(R.string.diary_delete_meal)
    val currentDelete by rememberUpdatedState(onDeleteClick)
    val hintOffset = remember { Animatable(0f) }
    val hintDistance = with(LocalDensity.current) { 52.dp.toPx() }
    var hintPlayed by rememberSaveable(entry.id.raw) { mutableStateOf(false) }

    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            currentDelete()
            dismissState.reset()
        }
    }
    LaunchedEffect(showDeleteHint, dismissState.targetValue) {
        if (showDeleteHint && !hintPlayed && dismissState.targetValue == SwipeToDismissBoxValue.Settled) {
            delay(380)
            hintPlayed = true
            hintOffset.animateTo(-hintDistance, tween(260))
            delay(350)
            hintOffset.animateTo(0f, tween(260))
        } else {
            hintOffset.snapTo(0f)
        }
    }

    val shape = RoundedCornerShape(20.dp)
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.clip(shape),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = canDelete && !readOnly,
        gesturesEnabled = !isDragging && !readOnly,
        backgroundContent = {
            if (hintOffset.value != 0f || dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error).padding(end = 15.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(FitIcons.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.onError)
                }
            }
        },
    ) {
        Surface(
            modifier = Modifier.graphicsLayer { translationX = hintOffset.value }
                .fillMaxWidth()
                .onGloballyPositioned { coords -> boundsInWindow = coords.boundsInWindow() }
                .pointerInput(entry.id, readOnly) {
                    if (readOnly) return@pointerInput
                    detectDragGesturesAfterLongPress(
                        onDragStart = { localOffset ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentDragStart(boundsInWindow.topLeft + localOffset)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            currentDragDelta(dragAmount)
                        },
                        onDragEnd = { currentDragEnd() },
                        onDragCancel = { currentDragCancel() },
                    )
                }
                .alpha(if (isDragging) 0.35f else 1f)
                .clickable(onClick = onClick)
                .semantics {
                    if (canDelete && !readOnly) {
                        customActions = listOf(CustomAccessibilityAction(deleteLabel) { currentDelete(); true })
                    }
                }
                .testTag("meal_item_${entry.id.raw}"),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                width = if (isDragging) 1.5.dp else 1.dp,
                color = if (isDragging) extendedColors.emeraldAccent else extendedColors.glassBorderLevel1,
            ),
            shadowElevation = shadowElevation,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (!readOnly) {
                                Icon(
                                    imageVector = FitIcons.Heart,
                                    contentDescription = stringResource(R.string.diary_favorite),
                                    tint = if (entry.isFavorite) {
                                        extendedColors.emeraldAccent
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                    },
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable(onClick = onFavoriteClick)
                                        .testTag("meal_favorite_heart_${entry.id.raw}"),
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = entry.caloriesLabel,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                ),
                                color = extendedColors.emeraldAccent,
                            )
                            val costLabel = entry.costLabel
                            if (costLabel != null) {
                                DotSeparator()
                                Text(
                                    text = costLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            // Времени готовки в записи дневника нет: тренеру его не показываем.
                            if (!readOnly) {
                                DotSeparator()
                                Text(
                                    text = entry.durationLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Text(
                            text = entry.compactMacrosLabel,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    DishThumbnailCircle(photo = entry.photo)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.portionsLabel,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        text = entry.dailyBalanceShareLabel,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = extendedColors.emeraldAccent,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (entry.canScalePortions && !readOnly) {
                        TextButton(
                            onClick = { onScalePortion(-0.5) },
                            modifier = Modifier.width(44.dp).testTag("decrease_portions_${entry.id.raw}"),
                        ) { Text("−") }
                        TextButton(
                            onClick = { onScalePortion(0.5) },
                            modifier = Modifier.width(44.dp).testTag("increase_portions_${entry.id.raw}"),
                        ) { Text("+") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DotSeparator() {
    Box(
        modifier = Modifier
            .size(3.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun DishThumbnailCircle(photo: PhotoRef?) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.5.dp, extendedColors.glassBorderLevel2),
        modifier = Modifier.size(42.dp),
    ) {
        Box(
            modifier = Modifier.background(
                Brush.radialGradient(
                    colors = listOf(
                        extendedColors.emeraldAccent.copy(alpha = 0.22f),
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ),
            ),
            contentAlignment = Alignment.Center,
        ) {
            RemotePhoto(ref = photo, contentDescription = null, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = FitIcons.Bowl,
                    contentDescription = null,
                    tint = extendedColors.emeraldAccent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
