package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ArchivedOrder
import com.example.data.model.CartItem
import com.example.data.model.CountrySetting
import com.example.data.model.InstallmentVerificationResult
import com.example.data.model.PaymentMethodOption
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import com.example.data.model.formatCurrencyAmount
import com.example.ui.CartSheetTab
import com.example.ui.theme.LocalMudeefColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartSheet(
    cartItems: List<CartItem>,
    archivedOrders: List<ArchivedOrder>,
    lastCompletedOrder: ArchivedOrder?,
    selectedTab: CartSheetTab,
    preferArabic: Boolean,
    activeCountry: CountrySetting,
    deliveryFee: Double,
    etaMins: Int,
    currentUser: UserSession?,
    savedAddresses: List<SavedAddress>,
    installmentVerification: InstallmentVerificationResult,
    onSelectTab: (CartSheetTab) -> Unit,
    onDismiss: () -> Unit,
    onDismissCompletedOrder: () -> Unit,
    onUpdateQuantity: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearCart: () -> Unit,
    onArchiveCart: () -> Unit,
    onRequireAuthForCheckout: () -> Unit,
    onUpdateContactInfo: (fullName: String, phone: String) -> Unit,
    onAddSavedAddress: (label: String, area: String, block: String, street: String, house: String, phone: String) -> Unit,
    onSelectSavedAddress: (String) -> Unit,
    onVerifyInstallment: (phone: String, providerId: String) -> Unit,
    onResetInstallmentVerification: () -> Unit,
    onSubmitOrder: (
        area: String,
        addressSummary: String,
        phone: String,
        customerName: String,
        customerEmail: String,
        paymentMethod: String,
    ) -> Unit,
    onRestoreOrder: (ArchivedOrder) -> Unit,
    onDeleteOrder: (String) -> Unit,
    onClearAllArchive: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val decimals = activeCountry.currencyDecimals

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
    var contactName by remember(currentUser?.userId, currentUser?.fullName) {
        mutableStateOf(currentUser?.fullName.orEmpty())
    }
    var contactPhone by remember(currentUser?.userId, currentUser?.phone) {
        mutableStateOf(currentUser?.phone.orEmpty())
    }
    var installmentPhoneEditedManually by remember(currentUser?.userId) { mutableStateOf(false) }
    var installmentPhone by remember(currentUser?.userId, currentUser?.phone) {
        mutableStateOf(currentUser?.phone.orEmpty())
    }
    var guestEmail by remember(currentUser?.userId) {
        mutableStateOf(currentUser?.email.orEmpty())
    }

    var showNewAddressForm by remember(currentUser?.userId, savedAddresses.size) {
        mutableStateOf(currentUser == null || savedAddresses.isEmpty())
    }
    var newLabel by remember { mutableStateOf("") }
    var newArea by remember { mutableStateOf("") }
    var newBlock by remember { mutableStateOf("") }
    var newStreet by remember { mutableStateOf("") }
    var newHouse by remember { mutableStateOf("") }
    var validationMessage by remember { mutableStateOf<String?>(null) }

    val countryPaymentOptions = remember(
        activeCountry.countryCode,
        activeCountry.paymentMethods,
        activeCountry.installmentProviders,
        activeCountry.installmentsEnabled,
    ) {
        PaymentMethodOption.forCountry(activeCountry)
    }
    var selectedPaymentMethod by remember(countryPaymentOptions) {
        mutableStateOf(countryPaymentOptions.firstOrNull()?.id ?: "cash")
    }

    val subtotal = cartItems.sumOf { it.lineTotal }
    val total = subtotal + deliveryFee
    val currency = cartItems.firstOrNull()?.currency ?: activeCountry.currencyCode

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 380.dp
            val bodyMaxHeight = (maxHeight * 0.68f).coerceAtLeast(240.dp)
            val archiveMaxHeight = (maxHeight * 0.60f).coerceAtLeast(220.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isNarrow) 14.dp else 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ShoppingCart,
                            contentDescription = null,
                            tint = semanticColors.syncActive,
                        )
                        Text(
                            text = stringResource(R.string.cart_title),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    TextButton(
                        onClick = {
                            onDismissCompletedOrder()
                            onSelectTab(
                                if (selectedTab == CartSheetTab.ARCHIVE) {
                                    CartSheetTab.CART
                                } else {
                                    CartSheetTab.ARCHIVE
                                },
                            )
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("cart_header_archive_link"),
                    ) {
                        Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (selectedTab == CartSheetTab.ARCHIVE) {
                                if (preferArabic) "العودة للسلة" else "Back to Cart"
                            } else {
                                if (preferArabic) {
                                    "الأرشيف (${archivedOrders.size})"
                                } else {
                                    "Archive (${archivedOrders.size})"
                                }
                            },
                            maxLines = 1,
                        )
                    }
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
                        onClick = {
                            onDismissCompletedOrder()
                            onSelectTab(CartSheetTab.ARCHIVE)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cart_tab_archive"),
                    )
                }

                when (selectedTab) {
                    CartSheetTab.CART -> {
                        if (lastCompletedOrder != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = bodyMaxHeight)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                OrderConfirmationReceiptCard(
                                    order = lastCompletedOrder,
                                    preferArabic = preferArabic,
                                    currencyDecimals = decimals,
                                    etaMins = etaMins,
                                    onOpenArchive = {
                                        onDismissCompletedOrder()
                                        onSelectTab(CartSheetTab.ARCHIVE)
                                    },
                                    onStartNewOrder = {
                                        onDismissCompletedOrder()
                                        onDismiss()
                                    },
                                )
                            }
                        } else if (cartItems.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ShoppingCart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = stringResource(R.string.cart_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (archivedOrders.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { onSelectTab(CartSheetTab.ARCHIVE) },
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("empty_cart_open_archive_button"),
                                    ) {
                                        Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (preferArabic) {
                                                "عرض الأرشيف وطلبات الشراء السابقة (${archivedOrders.size})"
                                            } else {
                                                "Open Order Archive & Past Orders (${archivedOrders.size})"
                                            },
                                        )
                                    }
                                }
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (storeName.isNotBlank()) {
                                            Text(
                                                text = storeName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = semanticColors.syncActive,
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Schedule,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = if (preferArabic) {
                                                    "التوصيل المتوقع: ~$etaMins دقيقة"
                                                } else {
                                                    "Est. delivery: ~$etaMins mins"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                cartItems.forEach { cartItem ->
                                    CartLineItemCard(
                                        cartItem = cartItem,
                                        preferArabic = preferArabic,
                                        currencyDecimals = decimals,
                                        compact = isNarrow,
                                        onUpdateQuantity = onUpdateQuantity,
                                        onRemoveItem = onRemoveItem,
                                    )
                                }

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, semanticColors.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.cart_subtotal),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = formatCurrencyAmount(subtotal, decimals, currency),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.cart_delivery_fee),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = formatCurrencyAmount(deliveryFee, decimals, currency),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        HorizontalDivider(color = semanticColors.hairline)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.cart_total),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = formatCurrencyAmount(total, decimals, currency),
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = semanticColors.syncActive,
                                            )
                                        }
                                    }
                                }

                                MudeefCustomerVerificationSection(
                                    preferArabic = preferArabic,
                                    currentUser = currentUser,
                                    editingContact = editingContact,
                                    contactName = contactName,
                                    contactPhone = contactPhone,
                                    guestEmail = guestEmail,
                                    onToggleEditContact = { editingContact = !editingContact },
                                    onContactNameChange = { contactName = it; validationMessage = null },
                                    onContactPhoneChange = { newPhone ->
                                        contactPhone = newPhone
                                        if (!installmentPhoneEditedManually || installmentPhone.isBlank()) {
                                            installmentPhone = newPhone
                                        }
                                        validationMessage = null
                                    },
                                    onGuestEmailChange = { guestEmail = it; validationMessage = null },
                                    onSaveRegisteredContact = {
                                        onUpdateContactInfo(contactName, contactPhone)
                                        if (contactPhone.isNotBlank()) editingContact = false
                                    },
                                    onSignInClick = onRequireAuthForCheckout,
                                )

                                DeliveryAddressCheckoutSection(
                                    preferArabic = preferArabic,
                                    isRegisteredUser = currentUser != null,
                                    savedAddresses = savedAddresses,
                                    selectedAddressId = selectedAddressId,
                                    showNewAddressForm = showNewAddressForm,
                                    newLabel = newLabel,
                                    newArea = newArea,
                                    newBlock = newBlock,
                                    newStreet = newStreet,
                                    newHouse = newHouse,
                                    onToggleNewAddressForm = { showNewAddressForm = !showNewAddressForm },
                                    onSelectSavedAddress = { id ->
                                        selectedAddressId = id
                                        onSelectSavedAddress(id)
                                        validationMessage = null
                                    },
                                    onLabelChange = { newLabel = it },
                                    onAreaChange = { newArea = it; validationMessage = null },
                                    onBlockChange = { newBlock = it },
                                    onStreetChange = { newStreet = it },
                                    onHouseChange = { newHouse = it },
                                    onSaveAddressToAccount = {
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
                                )

                                PaymentMethodSelectorCard(
                                    preferArabic = preferArabic,
                                    activeCountry = activeCountry,
                                    methods = countryPaymentOptions,
                                    selectedMethodId = selectedPaymentMethod,
                                    orderTotal = total,
                                    currency = currency,
                                    installmentPhone = installmentPhone,
                                    installmentVerification = installmentVerification,
                                    onSelectMethod = { methodId ->
                                        selectedPaymentMethod = methodId
                                        validationMessage = null
                                        if (PaymentMethodOption.normalizeCode(installmentVerification.providerId) !=
                                            PaymentMethodOption.normalizeCode(methodId)
                                        ) {
                                            onResetInstallmentVerification()
                                        }
                                    },
                                    onInstallmentPhoneChange = { phone ->
                                        installmentPhoneEditedManually = true
                                        installmentPhone = phone
                                        validationMessage = null
                                        onResetInstallmentVerification()
                                    },
                                    onVerifyInstallment = { phone, providerId ->
                                        validationMessage = null
                                        onVerifyInstallment(phone, providerId)
                                    },
                                    onSwitchFallbackPayment = { fallbackId ->
                                        selectedPaymentMethod = fallbackId
                                        validationMessage = null
                                        onResetInstallmentVerification()
                                    },
                                )

                                if (!validationMessage.isNullOrBlank()) {
                                    Text(
                                        text = validationMessage!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semanticColors.priorityHigh,
                                        modifier = Modifier.testTag("cart_validation_error"),
                                    )
                                }

                                Button(
                                    onClick = {
                                        val effectivePhone = contactPhone.trim()
                                            .ifBlank { installmentPhone.trim() }
                                            .ifBlank { currentUser?.phone.orEmpty() }
                                        val effectiveName = contactName.trim().ifBlank { currentUser?.displayName.orEmpty() }
                                        val effectiveEmail = guestEmail.trim().ifBlank { currentUser?.email.orEmpty() }

                                        if (currentUser == null && effectiveName.isBlank()) {
                                            validationMessage = if (preferArabic) {
                                                "يرجى إدخال اسمك الكامل أو تسجيل الدخول أولاً."
                                            } else {
                                                "Please enter your full name or sign in first."
                                            }
                                            return@Button
                                        }
                                        if (effectivePhone.isBlank()) {
                                            if (currentUser != null) editingContact = true
                                            validationMessage = if (preferArabic) {
                                                "يرجى إدخال رقم هاتف للتواصل قبل تأكيد الطلب."
                                            } else {
                                                "Please enter a contact phone number before confirming."
                                            }
                                            return@Button
                                        }
                                        if (PaymentMethodOption.isInstallmentCode(selectedPaymentMethod)) {
                                            val normalizedSelected = PaymentMethodOption.normalizeCode(selectedPaymentMethod)
                                            val normalizedVerified = PaymentMethodOption.normalizeCode(installmentVerification.providerId)
                                            val isVerifiedForMethod = installmentVerification.isApproved &&
                                                normalizedVerified == normalizedSelected
                                            if (!isVerifiedForMethod) {
                                                val methodLabel = PaymentMethodOption.forCode(normalizedSelected).label(preferArabic)
                                                validationMessage = if (preferArabic) {
                                                    "يرجى التحقق من تغطية رصيد $methodLabel برقم الهاتف أولاً، أو اختيار الدفع كاش / إنستاباي / باي موب."
                                                } else {
                                                    "Please verify your $methodLabel phone limit first, or switch to Cash, InstaPay, Paymob, or Card."
                                                }
                                                return@Button
                                            }
                                        }
                                        if (currentUser != null &&
                                            (effectivePhone != currentUser.phone || effectiveName != currentUser.fullName)
                                        ) {
                                            onUpdateContactInfo(effectiveName, effectivePhone)
                                        }

                                        val usingNewForm = currentUser == null || showNewAddressForm || savedAddresses.isEmpty()
                                        if (usingNewForm) {
                                            if (newArea.isBlank()) {
                                                validationMessage = if (preferArabic) {
                                                    "يرجى إدخال منطقة التوصيل أولاً."
                                                } else {
                                                    "Please enter the delivery area first."
                                                }
                                                return@Button
                                            }
                                            if (currentUser != null) {
                                                onAddSavedAddress(newLabel, newArea, newBlock, newStreet, newHouse, effectivePhone)
                                            }
                                            val summary = listOf(newArea, newBlock, newStreet, newHouse)
                                                .map { it.trim() }
                                                .filter { it.isNotBlank() }
                                                .joinToString(", ")
                                            onSubmitOrder(
                                                newArea.trim(),
                                                summary,
                                                effectivePhone,
                                                effectiveName,
                                                effectiveEmail,
                                                selectedPaymentMethod,
                                            )
                                        } else {
                                            val chosen = savedAddresses.firstOrNull { it.id == selectedAddressId }
                                                ?: savedAddresses.firstOrNull()
                                            if (chosen == null) {
                                                showNewAddressForm = true
                                                return@Button
                                            }
                                            onSubmitOrder(
                                                chosen.area,
                                                chosen.summary(),
                                                effectivePhone,
                                                effectiveName,
                                                effectiveEmail,
                                                selectedPaymentMethod,
                                            )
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
                                    Text(
                                        text = stringResource(R.string.cart_submit_order),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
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

                                TextButton(
                                    onClick = { onSelectTab(CartSheetTab.ARCHIVE) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("cart_go_to_archive_link"),
                                ) {
                                    Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (preferArabic) {
                                            "الانتقال إلى الأرشيف وطلبات الشراء السابقة (${archivedOrders.size})"
                                        } else {
                                            "Open Order Archive & Previous Orders (${archivedOrders.size})"
                                        },
                                    )
                                }
                            }
                        }
                    }

                    CartSheetTab.ARCHIVE -> {
                        CartArchiveSection(
                            archivedOrders = archivedOrders,
                            preferArabic = preferArabic,
                            currencyDecimals = decimals,
                            maxHeight = archiveMaxHeight,
                            onRestoreOrder = onRestoreOrder,
                            onDeleteOrder = onDeleteOrder,
                            onClearAllArchive = onClearAllArchive,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CartLineItemCard(
    cartItem: CartItem,
    preferArabic: Boolean,
    currencyDecimals: Int,
    compact: Boolean = false,
    onUpdateQuantity: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val actionBtnSize = 48.dp
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (!cartItem.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = cartItem.imageUrl,
                        contentDescription = cartItem.displayName(preferArabic),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.ShoppingBag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cartItem.displayName(preferArabic),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatCurrencyAmount(cartItem.lineTotal, currencyDecimals, cartItem.currency),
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
