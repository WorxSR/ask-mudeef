package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemDetailSheet(
    item: CatalogItem,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
    onAskInChat: (CatalogItem) -> Unit,
    onSelectToCart: (CatalogItem) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val title = item.displayName(preferArabic)
    val priceLabel = DateFormatters.formatPrice(item.effectivePrice, item.currency)
    val originalPriceLabel = if (item.discountedPrice != null && item.price != null && item.discountedPrice < item.price) {
        DateFormatters.formatPrice(item.price, item.currency)
    } else {
        null
    }
    val ratingLabel = DateFormatters.formatRating(item.rating)
    val isIkeaProduct = item.id.startsWith("ikea_")
    val isOrderable = item.id.startsWith("item:") ||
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWideSheet = maxWidth >= 520.dp
            val isNarrow = maxWidth < 380.dp

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isNarrow) 16.dp else 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!item.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.imageUrl,
                        contentDescription = stringResource(R.string.cd_item_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isWideSheet) 220.dp else 180.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (item.isAvailable) {
                            semanticColors.syncContainer
                        } else {
                            semanticColors.priorityHighContainer
                        },
                    ) {
                        Text(
                            text = item.stockLabel.ifBlank {
                                stringResource(
                                    if (item.isAvailable) R.string.badge_available else R.string.badge_unavailable,
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isAvailable) {
                                semanticColors.syncActive
                            } else {
                                semanticColors.priorityHigh
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                )

                val metaParts = listOfNotNull(
                    item.parentName.takeIf { it.isNotBlank() },
                    item.category.takeIf { it.isNotBlank() },
                    item.externalSku.takeIf { it.isNotBlank() }?.let { "SKU: $it" },
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (priceLabel != null) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = priceLabel,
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
                    if (ratingLabel != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = semanticColors.priorityMedium,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = ratingLabel,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    if (item.location.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = item.location,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (item.description.isNotBlank()) {
                    HorizontalDivider(color = semanticColors.hairline)
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (isOrderable && item.isAvailable) {
                    val selectButton: @Composable (Modifier) -> Unit = { btnModifier ->
                        Button(
                            onClick = { onSelectToCart(item) },
                            shape = RoundedCornerShape(50),
                            modifier = btnModifier
                                .height(48.dp)
                                .testTag("sheet_select_to_cart_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddShoppingCart,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (item.type == CatalogType.SERVICE) {
                                        R.string.action_select_service
                                    } else {
                                        R.string.action_select_item
                                    },
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val askButton: @Composable (Modifier) -> Unit = { btnModifier ->
                        OutlinedButton(
                            onClick = { onAskInChat(item) },
                            shape = RoundedCornerShape(50),
                            modifier = btnModifier
                                .height(48.dp)
                                .testTag("ask_about_item_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_ask_about_item),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (isWideSheet) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            selectButton(Modifier.weight(1f))
                            askButton(Modifier.weight(1f))
                        }
                    } else {
                        selectButton(Modifier.fillMaxWidth())
                        askButton(Modifier.fillMaxWidth())
                    }
                } else {
                    Button(
                        onClick = { onAskInChat(item) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ask_about_item_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_ask_about_item),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
