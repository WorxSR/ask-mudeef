package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.RoomService
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.DateFormatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogItemCard(
    item: CatalogItem,
    preferArabic: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectToCart: ((CatalogItem) -> Unit)? = null,
) {
    val semanticColors = LocalMudeefColors.current
    val title = item.displayName(preferArabic)
    val effectivePriceLabel = DateFormatters.formatPrice(item.effectivePrice, item.currency)
    val originalPriceLabel = if (item.discountedPrice != null && item.price != null && item.discountedPrice < item.price) {
        DateFormatters.formatPrice(item.price, item.currency)
    } else {
        null
    }
    val ratingLabel = DateFormatters.formatRating(item.rating)
    val isIkeaProduct = item.id.startsWith("ikea_")
    val isOrderableItem = item.id.startsWith("item:") ||
        isIkeaProduct ||
        item.type == CatalogType.PRODUCT ||
        item.type == CatalogType.MEAL ||
        item.type == CatalogType.SERVICE

    val typeLabel = when {
        item.type == CatalogType.PRODUCT || isIkeaProduct -> stringResource(R.string.badge_product)
        item.type == CatalogType.RESTAURANT -> stringResource(R.string.badge_restaurant)
        item.type == CatalogType.STORE -> stringResource(R.string.badge_store)
        item.type == CatalogType.MEAL -> stringResource(R.string.badge_meal)
        else -> stringResource(R.string.badge_service)
    }
    val typeIcon = when (item.type) {
        CatalogType.RESTAURANT -> Icons.Outlined.Storefront
        CatalogType.STORE -> Icons.Outlined.Storefront
        CatalogType.PRODUCT -> Icons.Outlined.Inventory2
        CatalogType.MEAL -> Icons.Outlined.Restaurant
        CatalogType.SERVICE -> Icons.Outlined.RoomService
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("catalog_card_${item.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (!item.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.imageUrl,
                        contentDescription = stringResource(R.string.cd_item_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = typeIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )

                        if (effectivePriceLabel != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = effectivePriceLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = semanticColors.syncActive,
                                )
                                if (originalPriceLabel != null) {
                                    Text(
                                        text = originalPriceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        textDecoration = TextDecoration.LineThrough,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    val subtitle = listOfNotNull(
                        item.parentName.takeIf { it.isNotBlank() },
                        item.category.takeIf { it.isNotBlank() },
                        item.externalSku.takeIf { it.isNotBlank() }?.let { "#$it" },
                    ).joinToString(" · ")

                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (item.description.isNotBlank()) {
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SmallTag(
                            text = typeLabel,
                            container = MaterialTheme.colorScheme.surfaceVariant,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        val availabilityText = item.stockLabel.ifBlank {
                            stringResource(
                                if (item.isAvailable) R.string.badge_available else R.string.badge_unavailable,
                            )
                        }
                        SmallTag(
                            text = availabilityText,
                            container = if (item.isAvailable) {
                                semanticColors.syncContainer
                            } else {
                                semanticColors.priorityHighContainer
                            },
                            content = if (item.isAvailable) {
                                semanticColors.syncActive
                            } else {
                                semanticColors.priorityHigh
                            },
                        )

                        if (item.calories != null && item.calories > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(semanticColors.priorityMediumContainer)
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = semanticColors.priorityMedium,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "${item.calories} kcal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semanticColors.priorityMedium,
                                )
                            }
                        }

                        if (ratingLabel != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(semanticColors.priorityMediumContainer)
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = semanticColors.priorityMedium,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = ratingLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semanticColors.priorityMedium,
                                )
                            }
                        }

                        if (item.location.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = item.location,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (isOrderableItem && onSelectToCart != null && item.isAvailable) {
                FilledTonalButton(
                    onClick = { onSelectToCart(item) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("select_to_cart_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (item.type == CatalogType.SERVICE) {
                                R.string.action_select_service
                            } else {
                                R.string.action_select_item
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallTag(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(container)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
        )
    }
}
