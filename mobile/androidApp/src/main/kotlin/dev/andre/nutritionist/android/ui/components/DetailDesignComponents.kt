package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.model.DetailNutritionMatrixUiModel

@Composable
internal fun DetailTopBar(
    title: String,
    isFavorite: Boolean = false,
    showMiniAvatarBadge: Boolean,
    favoriteButtonTag: String = "",
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleFavorite: () -> Unit = {},
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = FitIcons.ChevronLeft,
                        contentDescription = stringResource(R.string.common_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(onClick = onShareClick) {
                    Icon(
                        imageVector = FitIcons.Share,
                        contentDescription = stringResource(R.string.detail_share),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (showMiniAvatarBadge) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FitIcons.Bowl,
                                contentDescription = null,
                                tint = extendedColors.emeraldAccent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailHeroCard(
    primaryBadgeText: String,
    primaryBadgeHighlight: Boolean,
    secondaryBadgeText: String?,
    statusBadgeText: String,
    isRecipe: Boolean,
    showCameraButton: Boolean,
    onCameraClick: () -> Unit = {},
) {
    val extendedColors = FitThemeTokens.colors
    val accent = if (isRecipe) extendedColors.emeraldAccent else extendedColors.infoAccent

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.surfaceContainerLowest,
                        ),
                    ),
                ),
        ) {
            // Центрированный визуальный знак блюда / продукта
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .size(104.dp)
                    .align(Alignment.Center),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isRecipe) FitIcons.Bowl else FitIcons.MealForkKnife,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }

            // Нижний тёмный градиент для контраста подписи
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                            ),
                        ),
                    ),
            )

            // Верхние плавающие бейджи
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroFloatingPill(
                        text = primaryBadgeText,
                        textColor = if (primaryBadgeHighlight) {
                            extendedColors.emeraldAccent
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        leadingIcon = if (isRecipe) FitIcons.WeightScale else null,
                        leadingTint = extendedColors.emeraldAccent,
                    )
                    if (secondaryBadgeText != null) {
                        HeroFloatingPill(
                            text = secondaryBadgeText,
                            textColor = extendedColors.emeraldAccent,
                        )
                    }
                }

                if (showCameraButton) {
                    Surface(
                        onClick = onCameraClick,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FitIcons.Camera,
                                contentDescription = stringResource(R.string.btn_quick_camera),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Нижний бейдж верификации / статуса
            Surface(
                shape = CircleShape,
                color = extendedColors.emeraldAccent.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                        text = statusBadgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = extendedColors.emeraldAccent,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroFloatingPill(
    text: String,
    textColor: Color,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = textColor,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = leadingTint,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                ),
                color = textColor,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailTitleAndTagsHeader(
    overline: String,
    title: String,
    isFavorite: Boolean,
    tags: List<String>,
    onToggleFavorite: () -> Unit,
    favoriteButtonTag: String = "",
    isEditable: Boolean = false,
    isEditingTitle: Boolean = false,
    onEditTitleClick: (() -> Unit)? = null,
    editTitleTag: String = "",
    editableTitleContent: (@Composable () -> Unit)? = null,
) {
    val extendedColors = FitThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = overline,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isEditable && onEditTitleClick != null) {
                    Surface(
                        onClick = onEditTitleClick,
                        shape = RoundedCornerShape(14.dp),
                        color = if (isEditingTitle) {
                            extendedColors.emeraldAccent.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isEditingTitle) extendedColors.emeraldAccent.copy(alpha = 0.5f) else extendedColors.glassBorderLevel1,
                        ),
                        modifier = Modifier
                            .size(42.dp)
                            .let { if (editTitleTag.isNotEmpty()) it.testTag(editTitleTag) else it },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FitIcons.Edit,
                                contentDescription = stringResource(R.string.detail_edit_mini),
                                tint = extendedColors.emeraldAccent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Surface(
                    onClick = onToggleFavorite,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                    modifier = Modifier
                        .size(42.dp)
                        .let { if (favoriteButtonTag.isNotEmpty()) it.testTag(favoriteButtonTag) else it },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isFavorite) FitIcons.Heart else FitIcons.HeartOutline,
                            contentDescription = stringResource(R.string.detail_favorite_add),
                            tint = if (isFavorite) {
                                extendedColors.emeraldAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        if (isEditingTitle && editableTitleContent != null) {
            editableTitleContent()
        }

        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tags.forEachIndexed { index, tag ->
                    val isAccent = index == 1
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (isAccent) {
                                extendedColors.emeraldAccent.copy(alpha = 0.35f)
                            } else {
                                extendedColors.glassBorderLevel1
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (isAccent) {
                                Icon(
                                    imageVector = FitIcons.Lightning,
                                    contentDescription = null,
                                    tint = extendedColors.emeraldAccent,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = if (isAccent) {
                                    extendedColors.emeraldAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailNutritionMatrixSection(
    matrix: DetailNutritionMatrixUiModel,
    actionButtonLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    val extendedColors = FitThemeTokens.colors
    val lightEmerald = Color(0xFFB4FFCB)
    val warmGold = extendedColors.budgetAccent

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = FitIcons.Statistics,
                    contentDescription = null,
                    tint = extendedColors.emeraldAccent,
                    modifier = Modifier.size(19.dp),
                )
                Text(
                    text = stringResource(R.string.detail_kbju_section),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (actionButtonLabel != null && onActionClick != null) {
                Surface(
                    onClick = onActionClick,
                    shape = CircleShape,
                    color = extendedColors.emeraldAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = FitIcons.Edit,
                            contentDescription = null,
                            tint = extendedColors.emeraldAccent,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = actionButtonLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            ),
                            color = extendedColors.emeraldAccent,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        // 2x2 сетка КБЖУ
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NutritionStatTile(
                title = stringResource(R.string.detail_calories_title),
                value = matrix.caloriesValue,
                unit = "ккал",
                subtitle = matrix.caloriesShareLabel,
                progress = matrix.caloriesProgress,
                accentColor = extendedColors.emeraldAccent,
                valueColor = MaterialTheme.colorScheme.onSurface,
                icon = FitIcons.Flame,
                modifier = Modifier.weight(1f),
            )
            NutritionStatTile(
                title = stringResource(R.string.detail_proteins_title),
                value = matrix.proteinsValue,
                unit = "г",
                subtitle = matrix.proteinsGoalLabel,
                progress = matrix.proteinsProgress,
                accentColor = lightEmerald,
                valueColor = lightEmerald,
                icon = FitIcons.Exercise,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NutritionStatTile(
                title = stringResource(R.string.detail_fats_title),
                value = matrix.fatsValue,
                unit = "г",
                subtitle = matrix.fatsGoalLabel,
                progress = matrix.fatsProgress,
                accentColor = warmGold,
                valueColor = MaterialTheme.colorScheme.onSurface,
                icon = FitIcons.Bowl,
                modifier = Modifier.weight(1f),
            )
            NutritionStatTile(
                title = stringResource(R.string.detail_carbs_title),
                value = matrix.carbsValue,
                unit = "г",
                subtitle = matrix.carbsGoalLabel,
                progress = matrix.carbsProgress,
                accentColor = extendedColors.emeraldAccent,
                valueColor = MaterialTheme.colorScheme.onSurface,
                icon = FitIcons.Sparkle,
                modifier = Modifier.weight(1f),
            )
        }

        // Плашка «Баланс в дневном рационе»
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.Target,
                            contentDescription = null,
                            tint = extendedColors.emeraldAccent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.detail_daily_balance_title),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = matrix.balanceSummaryLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun NutritionStatTile(
    title: String,
    value: String,
    unit: String,
    subtitle: String,
    progress: Float,
    accentColor: Color,
    valueColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                    ),
                    color = valueColor,
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                color = accentColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
            )

            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun DetailBottomActionsStack(
    primaryLabel: String,
    primaryTag: String,
    primaryEnabled: Boolean,
    onPrimaryClick: () -> Unit,
    secondaryLeftLabel: String,
    secondaryLeftIcon: ImageVector,
    secondaryLeftTag: String,
    secondaryLeftEnabled: Boolean,
    onSecondaryLeftClick: () -> Unit,
    secondaryMidLabel: String,
    secondaryMidIcon: ImageVector,
    secondaryMidTag: String?,
    secondaryMidEnabled: Boolean,
    onSecondaryMidClick: () -> Unit,
    secondaryRightLabel: String,
    secondaryRightIcon: ImageVector,
    onSecondaryRightClick: () -> Unit,
    footerLabel: String,
    footerIsDanger: Boolean,
    footerIcon: ImageVector,
    onFooterClick: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onPrimaryClick,
            enabled = primaryEnabled,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = extendedColors.emeraldAccent,
                contentColor = Color(0xFF00391E),
            ),
            contentPadding = PaddingValues(vertical = 15.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag(primaryTag),
        ) {
            Icon(
                imageVector = FitIcons.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF00391E),
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = primaryLabel,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                ),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SecondaryQuickActionTile(
                label = secondaryLeftLabel,
                icon = secondaryLeftIcon,
                iconTint = extendedColors.emeraldAccent,
                enabled = secondaryLeftEnabled,
                onClick = onSecondaryLeftClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag(secondaryLeftTag),
            )
            SecondaryQuickActionTile(
                label = secondaryMidLabel,
                icon = secondaryMidIcon,
                iconTint = extendedColors.budgetAccent,
                enabled = secondaryMidEnabled,
                onClick = onSecondaryMidClick,
                modifier = Modifier
                    .weight(1f)
                    .let { base -> if (secondaryMidTag != null) base.testTag(secondaryMidTag) else base },
            )
            SecondaryQuickActionTile(
                label = secondaryRightLabel,
                icon = secondaryRightIcon,
                iconTint = MaterialTheme.colorScheme.onSurface,
                enabled = true,
                onClick = onSecondaryRightClick,
                modifier = Modifier.weight(1f),
            )
        }

        TextButton(
            onClick = onFooterClick,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = footerIcon,
                contentDescription = null,
                tint = if (footerIsDanger) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = footerLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                color = if (footerIsDanger) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SecondaryQuickActionTile(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        modifier = modifier.height(56.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) iconTint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                ),
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
