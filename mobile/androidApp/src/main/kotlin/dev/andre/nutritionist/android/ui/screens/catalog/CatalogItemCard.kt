package dev.andre.nutritionist.android.ui.screens.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.presentation.catalog.CatalogCardUiModel
import dev.andre.nutritionist.presentation.catalog.CatalogItemKind
import dev.andre.nutritionist.android.ui.components.NutritionWarning

@Composable
internal fun CatalogItemCard(
    item: CatalogCardUiModel,
    showFavoriteToggle: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAuthorClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    val shadowElevation = if (extendedColors.isDark) 0.dp else 2.dp

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        shadowElevation = shadowElevation,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("catalog_item_${item.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (showFavoriteToggle) {
                            Icon(
                                imageVector = if (item.isFavorite) FitIcons.Heart else FitIcons.HeartOutline,
                                contentDescription = item.title,
                                tint = if (item.isFavorite) {
                                    extendedColors.emeraldAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                },
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable(onClick = onToggleFavorite)
                                    .testTag("catalog_fav_${item.id}"),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.caloriesShortLabel,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            ),
                            color = extendedColors.emeraldAccent,
                            maxLines = 1,
                        )
                        val priceLabel = item.priceLabel
                        if (priceLabel != null) {
                            MetaDot()
                            Text(
                                text = priceLabel,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (item.durationOrBasisLabel.isNotBlank()) {
                            MetaDot()
                            Text(
                                text = item.durationOrBasisLabel,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }

                    Text(
                        text = item.macrosLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                CatalogDishAvatar(
                    kind = item.kind,
                    isFavorite = item.isFavorite,
                    compact = compact,
                    photo = item.photo,
                )
            }

            if (!compact) HorizontalDivider(color = extendedColors.glassBorderLevel1)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CatalogTagPill(
                        label = item.secondaryMetaLabel,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        borderColor = extendedColors.glassBorderLevel1,
                    )
                    val secondTag = item.tags.firstOrNull() ?: item.badgeLabel
                    CatalogTagPill(
                        label = secondTag,
                        containerColor = extendedColors.emeraldAccent.copy(alpha = 0.12f),
                        contentColor = extendedColors.emeraldAccent,
                        borderColor = extendedColors.emeraldAccent.copy(alpha = 0.25f),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showFavoriteToggle && !compact) {
                        val borderColor = if (item.isFavorite) {
                            extendedColors.emeraldAccent.copy(alpha = 0.4f)
                        } else {
                            extendedColors.glassBorderLevel1
                        }
                        val tintColor = if (item.isFavorite) {
                            extendedColors.emeraldAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            onClick = onToggleFavorite,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier.testTag("catalog_bookmark_${item.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (item.isFavorite) FitIcons.Bookmark else FitIcons.BookmarkOutline,
                                    contentDescription = null,
                                    tint = tintColor,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = stringResource(
                                        if (item.isFavorite) R.string.detail_favorite_added else R.string.detail_favorite_add,
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = tintColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            item.warningLabel?.let { NutritionWarning(it, Modifier.padding(top = 4.dp)) }

            item.authorLabel?.let { author ->
                Text(
                    text = author + " ›",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = extendedColors.emeraldAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onAuthorClick)
                        .padding(vertical = 4.dp)
                        .testTag("catalog_author_${item.id}"),
                )
            }
        }
    }
}

@Composable
private fun MetaDot() {
    Box(
        modifier = Modifier
            .size(3.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun CatalogTagPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}


@Composable
private fun CatalogDishAvatar(
    kind: CatalogItemKind,
    isFavorite: Boolean,
    compact: Boolean,
    photo: PhotoRef?,
) {
    val extendedColors = FitThemeTokens.colors
    val accent = if (kind == CatalogItemKind.RECIPE) {
        extendedColors.emeraldAccent
    } else {
        extendedColors.infoAccent
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isFavorite) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f),
        ),
        shadowElevation = 6.dp,
        modifier = Modifier.size(if (compact) 52.dp else 78.dp),
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.24f),
                            MaterialTheme.colorScheme.surfaceContainerLowest,
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            RemotePhoto(ref = photo, contentDescription = null, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = if (kind == CatalogItemKind.RECIPE) FitIcons.Bowl else FitIcons.MealForkKnife,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}
