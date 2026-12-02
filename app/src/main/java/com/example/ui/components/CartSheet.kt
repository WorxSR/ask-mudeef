package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ArchivedOrder
import com.example.data.model.CartItem
import com.example.ui.CartSheetTab
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.DateFormatters
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartSheet(
    cartItems: List<CartItem>,
    archivedOrders: List<ArchivedOrder>,
    selectedTab: CartSheetTab,
    preferArabic: Boolean,
    onSelectTab: (CartSheetTab) -> Unit,
    onDismiss: () -> Unit,
    onUpdateQuantity: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearCart: () -> Unit,
    onArchiveCart: () -> Unit,
    onSubmitOrder: (String, String) -> Unit,
    onRestoreOrder: (ArchivedOrder) -> Unit,
    onDeleteOrder: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customerArea by remember { mutableStateOf("") }
    var customerAddress by remember { mutableStateOf("") }

    val subtotal = cartItems.sumOf { it.lineTotal }
    val currency = cartItems.firstOrNull()?.currency ?: "KWD"
    val subtotalLabel = String.format(Locale.US, "%.3f %s", subtotal, currency)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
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
                        imageVector = Icons.Outlined.ShoppingCart,
                        contentDescription = null,
                        tint = semanticColors.syncActive,
                    )
                    Text(
                        text = stringResource(R.string.cart_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }

            // Tab switcher: Cart vs Archive
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CartTabPill(
                    label = "${stringResource(R.string.cart_tab_current)} (${cartItems.sumOf { it.qty }})",
                    selected = selectedTab == CartSheetTab.CART,
                    onClick = { onSelectTab(CartSheetTab.CART) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cart_tab_current"),
                )
                CartTabPill(
                    label = "${stringResource(R.string.cart_tab_archive)} (${archivedOrders.size})",
                    selected = selectedTab == CartSheetTab.ARCHIVE,
                    onClick = { onSelectTab(CartSheetTab.ARCHIVE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cart_tab_archive"),
                )
            }

            when (selectedTab) {
                CartSheetTab.CART -> {
                    if (cartItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.cart_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        val storeName = cartItems.firstOrNull()?.storeName.orEmpty()
                        if (storeName.isNotBlank()) {
                            Text(
                                text = storeName,
                                style = MaterialTheme.typography.labelLarge,
                                color = semanticColors.syncActive,
                            )
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(cartItems, key = { it.itemId }) { cartItem ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, semanticColors.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cartItem.displayName(preferArabic),
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = String.format(
                                                    Locale.US,
                                                    "%.3f %s",
                                                    cartItem.lineTotal,
                                                    cartItem.currency,
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = semanticColors.syncActive,
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onUpdateQuantity(cartItem.itemId, -1) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("cart_dec_${cartItem.itemId}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Remove,
                                                    contentDescription = "Decrease quantity",
                                                )
                                            }
                                            Text(
                                                text = cartItem.qty.toString(),
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            IconButton(
                                                onClick = { onUpdateQuantity(cartItem.itemId, 1) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("cart_inc_${cartItem.itemId}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Add,
                                                    contentDescription = "Increase quantity",
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveItem(cartItem.itemId) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("cart_remove_${cartItem.itemId}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Remove item",
                                                    tint = semanticColors.priorityHigh,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = semanticColors.hairline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.cart_subtotal),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = subtotalLabel,
                                style = MaterialTheme.typography.titleLarge,
                                color = semanticColors.syncActive,
                            )
                        }

                        OutlinedTextField(
                            value = customerArea,
                            onValueChange = { customerArea = it },
                            placeholder = { Text(stringResource(R.string.cart_area_hint)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cart_area_input"),
                        )

                        OutlinedTextField(
                            value = customerAddress,
                            onValueChange = { customerAddress = it },
                            placeholder = { Text(stringResource(R.string.cart_address_hint)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cart_address_input"),
                        )

                        Button(
                            onClick = { onSubmitOrder(customerArea, customerAddress) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cart_submit_order_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.cart_submit_order))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onArchiveCart,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("cart_archive_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Archive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.cart_archive))
                            }

                            OutlinedButton(
                                onClick = onClearCart,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("cart_clear_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.cart_clear))
                            }
                        }
                    }
                }

                CartSheetTab.ARCHIVE -> {
                    if (archivedOrders.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.archive_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(archivedOrders, key = { it.id }) { order ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, semanticColors.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = order.storeName.ifBlank { "Mudeef" },
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            Text(
                                                text = String.format(
                                                    Locale.US,
                                                    "%.3f %s",
                                                    order.totalAmount,
                                                    order.currency,
                                                ),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = semanticColors.syncActive,
                                            )
                                        }

                                        Text(
                                            text = DateFormatters.formatSyncTime(order.createdAt) +
                                                (order.customerArea.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )

                                        order.items.forEach { item ->
                                            Text(
                                                text = "• ${item.displayName(preferArabic)} × ${item.qty}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = { onRestoreOrder(order) },
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Restore,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(stringResource(R.string.archive_reorder))
                                            }

                                            OutlinedButton(
                                                onClick = { onDeleteOrder(order.id) },
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = stringResource(R.string.archive_delete),
                                                    tint = semanticColors.priorityHigh,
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
        }
    }
}

@Composable
private fun CartTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else semanticColors.hairline,
        ),
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
