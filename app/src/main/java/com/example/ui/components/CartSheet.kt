package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ArchivedOrder
import com.example.data.model.CartItem
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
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
    defaultCurrency: String = "KWD",
    currentUser: UserSession?,
    savedAddresses: List<SavedAddress>,
    onSelectTab: (CartSheetTab) -> Unit,
    onDismiss: () -> Unit,
    onUpdateQuantity: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearCart: () -> Unit,
    onArchiveCart: () -> Unit,
    onRequireAuthForCheckout: () -> Unit,
    onUpdateContactInfo: (fullName: String, phone: String) -> Unit,
    onAddSavedAddress: (label: String, area: String, block: String, street: String, house: String, phone: String) -> Unit,
    onSelectSavedAddress: (String) -> Unit,
    onSubmitOrder: (area: String, addressSummary: String, phone: String) -> Unit,
    onRestoreOrder: (ArchivedOrder) -> Unit,
    onDeleteOrder: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedAddressId by remember(savedAddresses) {
        mutableStateOf(
            savedAddresses.firstOrNull { it.isDefault }?.id ?: savedAddresses.firstOrNull()?.id.orEmpty(),
        )
    }
    LaunchedEffect(savedAddresses) {
        if (savedAddresses.none { it.id == selectedAddressId }) {
            selectedAddressId = savedAddresses.firstOrNull { it.isDefault }?.id
                ?: savedAddresses.firstOrNull()?.id.orEmpty()
        }
    }

    var editingContact by remember(currentUser?.userId) {
        mutableStateOf(currentUser != null && currentUser.phone.isBlank())
    }
    var contactName by remember(currentUser?.fullName) { mutableStateOf(currentUser?.fullName.orEmpty()) }
    var contactPhone by remember(currentUser?.phone) { mutableStateOf(currentUser?.phone.orEmpty()) }

    var showNewAddressForm by remember(savedAddresses.size) { mutableStateOf(savedAddresses.isEmpty()) }
    var newLabel by remember { mutableStateOf("") }
    var newArea by remember { mutableStateOf("") }
    var newBlock by remember { mutableStateOf("") }
    var newStreet by remember { mutableStateOf("") }
    var newHouse by remember { mutableStateOf("") }
    var validationMessage by remember { mutableStateOf<String?>(null) }

    val subtotal = cartItems.sumOf { it.lineTotal }
    val currency = cartItems.firstOrNull()?.currency ?: defaultCurrency
    val subtotalLabel = String.format(Locale.US, "%.3f %s", subtotal, currency)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 380.dp
            val bodyMaxHeight = (maxHeight * 0.62f).coerceAtLeast(220.dp)
            val archiveMaxHeight = (maxHeight * 0.58f).coerceAtLeast(200.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isNarrow) 14.dp else 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = bodyMaxHeight)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val storeName = cartItems.firstOrNull()?.storeName.orEmpty()
                            if (storeName.isNotBlank()) {
                                Text(
                                    text = storeName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = semanticColors.syncActive,
                                )
                            }

                            cartItems.forEach { cartItem ->
                                CartLineItemCard(
                                    cartItem = cartItem,
                                    preferArabic = preferArabic,
                                    compact = isNarrow,
                                    onUpdateQuantity = onUpdateQuantity,
                                    onRemoveItem = onRemoveItem,
                                )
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

                            if (currentUser == null) {
                                GuestCheckoutAuthCard(
                                    preferArabic = preferArabic,
                                    onSignInClick = onRequireAuthForCheckout,
                                )
                            } else {
                                // 1. Registered Contact Info
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, semanticColors.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Person,
                                                    contentDescription = null,
                                                    tint = semanticColors.syncActive,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = if (preferArabic) "بيانات الاتصال المسجلة" else "Saved Contact Info",
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                            }
                                            TextButton(
                                                onClick = { editingContact = !editingContact },
                                                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                                            ) {
                                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(if (editingContact) (if (preferArabic) "إغلاق" else "Done") else (if (preferArabic) "تعديل" else "Edit"))
                                            }
                                        }

                                        if (!editingContact) {
                                            Text(
                                                text = "${currentUser.displayName} · ${currentUser.email}",
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                            Text(
                                                text = if (currentUser.phone.isNotBlank()) {
                                                    if (preferArabic) "الهاتف: ${currentUser.phone}" else "Phone: ${currentUser.phone}"
                                                } else {
                                                    if (preferArabic) "يرجى إضافة رقم هاتف للتوصيل" else "Please add a contact phone number"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (currentUser.phone.isBlank()) {
                                                    semanticColors.priorityHigh
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        } else {
                                            OutlinedTextField(
                                                value = contactName,
                                                onValueChange = { contactName = it },
                                                label = { Text(if (preferArabic) "الاسم" else "Full name") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(
                                                    hintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar"),
                                                ),
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            OutlinedTextField(
                                                value = contactPhone,
                                                onValueChange = { contactPhone = it },
                                                label = { Text(if (preferArabic) "رقم الهاتف *" else "Phone number *") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("checkout_phone_input"),
                                            )
                                            OutlinedButton(
                                                onClick = {
                                                    onUpdateContactInfo(contactName, contactPhone)
                                                    if (contactPhone.isNotBlank()) editingContact = false
                                                },
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.align(Alignment.End),
                                            ) {
                                                Text(if (preferArabic) "حفظ البيانات" else "Save Contact")
                                            }
                                        }
                                    }
                                }

                                // 2. Saved Addresses + Add Another Address
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, semanticColors.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.LocationOn,
                                                    contentDescription = null,
                                                    tint = semanticColors.syncActive,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = if (preferArabic) "عنوان التوصيل" else "Delivery Address",
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                            }
                                            TextButton(
                                                onClick = { showNewAddressForm = !showNewAddressForm },
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 40.dp)
                                                    .testTag("add_another_address_button"),
                                            ) {
                                                Icon(Icons.Outlined.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    if (showNewAddressForm && savedAddresses.isNotEmpty()) {
                                                        if (preferArabic) "استخدام مسجل" else "Use Saved"
                                                    } else {
                                                        if (preferArabic) "إضافة عنوان آخر" else "Add Another"
                                                    },
                                                )
                                            }
                                        }

                                        if (savedAddresses.isNotEmpty() && !showNewAddressForm) {
                                            savedAddresses.forEach { addr ->
                                                val isSelected = addr.id == selectedAddressId
                                                Surface(
                                                    onClick = {
                                                        selectedAddressId = addr.id
                                                        onSelectSavedAddress(addr.id)
                                                        validationMessage = null
                                                    },
                                                    shape = MaterialTheme.shapes.small,
                                                    color = if (isSelected) {
                                                        semanticColors.syncContainer.copy(alpha = 0.45f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surface
                                                    },
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isSelected) semanticColors.syncActive else semanticColors.hairline,
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("saved_address_card_${addr.id}"),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.LocationOn,
                                                            contentDescription = null,
                                                            tint = if (isSelected) semanticColors.syncActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = addr.label.ifBlank { addr.area },
                                                                style = MaterialTheme.typography.labelLarge,
                                                            )
                                                            Text(
                                                                text = addr.summary(),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (showNewAddressForm) {
                                            val textHintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar")
                                            OutlinedTextField(
                                                value = newLabel,
                                                onValueChange = { newLabel = it },
                                                placeholder = { Text(if (preferArabic) "تسمية العنوان (مثلاً: المنزل، العمل)" else "Label (e.g. Home, Work)") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("new_address_label_input"),
                                            )
                                            OutlinedTextField(
                                                value = newArea,
                                                onValueChange = { newArea = it; validationMessage = null },
                                                placeholder = { Text(stringResource(R.string.cart_area_hint)) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("cart_area_input"),
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = newBlock,
                                                    onValueChange = { newBlock = it },
                                                    placeholder = { Text(if (preferArabic) "القطعة" else "Block") },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                                    modifier = Modifier.weight(1f),
                                                )
                                                OutlinedTextField(
                                                    value = newStreet,
                                                    onValueChange = { newStreet = it },
                                                    placeholder = { Text(if (preferArabic) "الشارع" else "Street") },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            OutlinedTextField(
                                                value = newHouse,
                                                onValueChange = { newHouse = it },
                                                placeholder = { Text(stringResource(R.string.cart_address_hint)) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("cart_address_input"),
                                            )
                                            OutlinedButton(
                                                onClick = {
                                                    if (newArea.isNotBlank()) {
                                                        onAddSavedAddress(newLabel, newArea, newBlock, newStreet, newHouse, contactPhone)
                                                        newLabel = ""; newArea = ""; newBlock = ""; newStreet = ""; newHouse = ""
                                                        showNewAddressForm = false
                                                        validationMessage = null
                                                    } else {
                                                        validationMessage = if (preferArabic) {
                                                            "يرجى كتابة اسم المنطقة أولاً."
                                                        } else {
                                                            "Please enter the area first."
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(44.dp)
                                                    .testTag("save_new_address_button"),
                                            ) {
                                                Text(if (preferArabic) "حفظ العنوان في الحساب" else "Save Address to Account")
                                            }
                                        }
                                    }
                                }

                                if (!validationMessage.isNullOrBlank()) {
                                    Text(
                                        text = validationMessage!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semanticColors.priorityHigh,
                                    )
                                }

                                Button(
                                    onClick = {
                                        val effectivePhone = contactPhone.trim().ifBlank { currentUser.phone }
                                        if (effectivePhone.isBlank()) {
                                            editingContact = true
                                            validationMessage = if (preferArabic) {
                                                "يرجى إدخال رقم هاتف للتواصل قبل تأكيد الطلب."
                                            } else {
                                                "Please add a contact phone number before confirming."
                                            }
                                            return@Button
                                        }
                                        if (contactPhone.trim() != currentUser.phone || contactName.trim() != currentUser.fullName) {
                                            onUpdateContactInfo(contactName, effectivePhone)
                                        }
                                        if (showNewAddressForm) {
                                            if (newArea.isBlank()) {
                                                validationMessage = if (preferArabic) {
                                                    "يرجى إدخال المنطقة أو اختيار عنوان مسجل."
                                                } else {
                                                    "Please enter delivery area or select a saved address."
                                                }
                                                return@Button
                                            }
                                            onAddSavedAddress(newLabel, newArea, newBlock, newStreet, newHouse, effectivePhone)
                                            val summary = listOf(newArea, newBlock, newStreet, newHouse)
                                                .map { it.trim() }
                                                .filter { it.isNotBlank() }
                                                .joinToString(", ")
                                            onSubmitOrder(newArea.trim(), summary, effectivePhone)
                                        } else {
                                            val chosen = savedAddresses.firstOrNull { it.id == selectedAddressId }
                                                ?: savedAddresses.firstOrNull()
                                            if (chosen == null) {
                                                showNewAddressForm = true
                                                return@Button
                                            }
                                            onSubmitOrder(chosen.area, chosen.summary(), effectivePhone)
                                        }
                                    },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("cart_submit_order_button"),
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.cart_submit_order))
                                }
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
                                    Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.cart_archive),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                OutlinedButton(
                                    onClick = onClearCart,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("cart_clear_button"),
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.cart_clear),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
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
                                .heightIn(max = archiveMaxHeight),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(archivedOrders, key = { it.id }) { order ->
                                ArchivedOrderCard(
                                    order = order,
                                    preferArabic = preferArabic,
                                    onRestoreOrder = onRestoreOrder,
                                    onDeleteOrder = onDeleteOrder,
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
private fun GuestCheckoutAuthCard(
    preferArabic: Boolean,
    onSignInClick: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = semanticColors.syncContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (preferArabic) {
                    "سجّل الدخول لإتمام الطلب"
                } else {
                    "Sign in to complete your order"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (preferArabic) {
                    "عند الدخول بالإيميل أو حساب جوجل، تظهر بيانات اتصالك وعناوينك المسجلة مع خيار إضافة عنوان جديد."
                } else {
                    "Sign in with Email/Password or Google to access your saved contact details & delivery addresses or add a new address."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onSignInClick,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cart_signin_to_checkout_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Login,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (preferArabic) "تسجيل الدخول أو إنشاء حساب" else "Sign In / Create Account",
                )
            }
        }
    }
}

@Composable
private fun CartLineItemCard(
    cartItem: CartItem,
    preferArabic: Boolean,
    compact: Boolean = false,
    onUpdateQuantity: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val actionBtnSize = if (compact) 40.dp else 48.dp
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
                    text = String.format(Locale.US, "%.3f %s", cartItem.lineTotal, cartItem.currency),
                    style = MaterialTheme.typography.labelMedium,
                    color = semanticColors.syncActive,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onUpdateQuantity(cartItem.itemId, -1) },
                    modifier = Modifier
                        .size(actionBtnSize)
                        .testTag("cart_dec_${cartItem.itemId}"),
                ) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Decrease quantity")
                }
                Text(cartItem.qty.toString(), style = MaterialTheme.typography.titleMedium)
                IconButton(
                    onClick = { onUpdateQuantity(cartItem.itemId, 1) },
                    modifier = Modifier
                        .size(actionBtnSize)
                        .testTag("cart_inc_${cartItem.itemId}"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Increase quantity")
                }
                IconButton(
                    onClick = { onRemoveItem(cartItem.itemId) },
                    modifier = Modifier
                        .size(actionBtnSize)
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

@Composable
private fun ArchivedOrderCard(
    order: ArchivedOrder,
    preferArabic: Boolean,
    onRestoreOrder: (ArchivedOrder) -> Unit,
    onDeleteOrder: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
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
                    text = String.format(Locale.US, "%.3f %s", order.totalAmount, order.currency),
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
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
