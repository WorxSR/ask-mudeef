package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ArchivedOrder
import com.example.data.model.PaymentMethodOption
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import com.example.data.model.formatCurrencyAmount
import com.example.ui.theme.LocalMudeefColors

@Composable
fun MudeefCustomerVerificationSection(
    preferArabic: Boolean,
    currentUser: UserSession?,
    editingContact: Boolean,
    contactName: String,
    contactPhone: String,
    guestEmail: String,
    onToggleEditContact: () -> Unit,
    onContactNameChange: (String) -> Unit,
    onContactPhoneChange: (String) -> Unit,
    onGuestEmailChange: (String) -> Unit,
    onSaveRegisteredContact: () -> Unit,
    onSignInClick: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val textHintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar")

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (currentUser != null) {
            semanticColors.syncContainer.copy(alpha = 0.28f)
        } else {
            semanticColors.priorityMediumContainer.copy(alpha = 0.35f)
        },
        border = BorderStroke(
            1.dp,
            if (currentUser != null) {
                semanticColors.syncActive.copy(alpha = 0.45f)
            } else {
                semanticColors.priorityMedium.copy(alpha = 0.45f)
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mudeef_customer_verification_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (currentUser != null) Icons.Outlined.VerifiedUser else Icons.Outlined.Person,
                        contentDescription = null,
                        tint = if (currentUser != null) semanticColors.syncActive else semanticColors.priorityMedium,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (preferArabic) {
                            "فحص مُضيف لحالة العميل"
                        } else {
                            "Mudeef Customer Verification"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (currentUser != null) {
                        semanticColors.syncContainer
                    } else {
                        semanticColors.priorityMediumContainer
                    },
                ) {
                    Text(
                        text = if (currentUser != null) {
                            if (preferArabic) "عميل مسجل ✓" else "Registered ✓"
                        } else {
                            if (preferArabic) "زائر" else "Guest"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (currentUser != null) semanticColors.syncActive else semanticColors.priorityMedium,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("customer_status_badge"),
                    )
                }
            }

            if (currentUser != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = currentUser.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    }
                    TextButton(
                        onClick = onToggleEditContact,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("checkout_edit_contact_button"),
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (editingContact) {
                                if (preferArabic) "إغلاق" else "Done"
                            } else {
                                if (preferArabic) "تعديل" else "Edit"
                            },
                        )
                    }
                }

                if (editingContact) {
                    OutlinedTextField(
                        value = contactName,
                        onValueChange = onContactNameChange,
                        label = { Text(if (preferArabic) "الاسم" else "Full name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = contactPhone,
                        onValueChange = onContactPhoneChange,
                        label = { Text(if (preferArabic) "رقم الهاتف *" else "Phone number *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_phone_input"),
                    )
                    OutlinedButton(
                        onClick = onSaveRegisteredContact,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.End)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(if (preferArabic) "حفظ البيانات" else "Save Contact")
                    }
                }
            } else {
                Text(
                    text = if (preferArabic) {
                        "أنت تتصفح كزائر. يمكنك تسجيل الدخول أو إنشاء حساب لتحميل بياناتك وعناوينك المسجلة تلقائياً، أو إدخال بيانات التواصل أدناه لإتمام الطلب مباشرة."
                    } else {
                        "You are checking out as a guest. Sign in to load your saved profile & addresses, or enter your contact details below to complete your order."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedButton(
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
                        if (preferArabic) {
                            "تسجيل الدخول / إنشاء حساب (إيميل أو جوجل)"
                        } else {
                            "Sign In / Create Account (Email or Google)"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                HorizontalDivider(color = semanticColors.hairline)

                Text(
                    text = if (preferArabic) "أو أكمل الطلب كزائر:" else "Or continue as guest:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedTextField(
                    value = contactName,
                    onValueChange = onContactNameChange,
                    label = { Text(if (preferArabic) "الاسم الكامل *" else "Full name *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guest_name_input"),
                )
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = onContactPhoneChange,
                    label = { Text(if (preferArabic) "رقم الهاتف للتواصل *" else "Contact phone *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_phone_input"),
                )
                OutlinedTextField(
                    value = guestEmail,
                    onValueChange = onGuestEmailChange,
                    label = { Text(if (preferArabic) "البريد الإلكتروني (اختياري)" else "Email (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guest_email_input"),
                )
            }
        }
    }
}

@Composable
fun DeliveryAddressCheckoutSection(
    preferArabic: Boolean,
    isRegisteredUser: Boolean,
    savedAddresses: List<SavedAddress>,
    selectedAddressId: String,
    showNewAddressForm: Boolean,
    newLabel: String,
    newArea: String,
    newBlock: String,
    newStreet: String,
    newHouse: String,
    onToggleNewAddressForm: () -> Unit,
    onSelectSavedAddress: (String) -> Unit,
    onLabelChange: (String) -> Unit,
    onAreaChange: (String) -> Unit,
    onBlockChange: (String) -> Unit,
    onStreetChange: (String) -> Unit,
    onHouseChange: (String) -> Unit,
    onSaveAddressToAccount: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val textHintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar")

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                    modifier = Modifier.weight(1f),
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
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (isRegisteredUser) {
                    TextButton(
                        onClick = onToggleNewAddressForm,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("add_another_address_button"),
                    ) {
                        Icon(Icons.Outlined.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (showNewAddressForm && savedAddresses.isNotEmpty()) {
                                if (preferArabic) "العناوين المسجلة" else "Use Saved"
                            } else {
                                if (preferArabic) "تسجيل عنوان آخر" else "Register Another Address"
                            },
                        )
                    }
                }
            }

            if (isRegisteredUser && savedAddresses.isNotEmpty() && !showNewAddressForm) {
                savedAddresses.forEach { addr ->
                    val isSelected = addr.id == selectedAddressId
                    Surface(
                        onClick = { onSelectSavedAddress(addr.id) },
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
                            .defaultMinSize(minHeight = 48.dp)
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

            if (!isRegisteredUser || showNewAddressForm || savedAddresses.isEmpty()) {
                if (isRegisteredUser) {
                    OutlinedTextField(
                        value = newLabel,
                        onValueChange = onLabelChange,
                        placeholder = { Text(if (preferArabic) "تسمية العنوان (مثلاً: المنزل، العمل)" else "Label (e.g. Home, Work)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_address_label_input"),
                    )
                }
                OutlinedTextField(
                    value = newArea,
                    onValueChange = onAreaChange,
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
                        onValueChange = onBlockChange,
                        placeholder = { Text(if (preferArabic) "القطعة" else "Block") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cart_block_input"),
                    )
                    OutlinedTextField(
                        value = newStreet,
                        onValueChange = onStreetChange,
                        placeholder = { Text(if (preferArabic) "الشارع" else "Street") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cart_street_input"),
                    )
                }
                OutlinedTextField(
                    value = newHouse,
                    onValueChange = onHouseChange,
                    placeholder = { Text(stringResource(R.string.cart_address_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cart_address_input"),
                )
                if (isRegisteredUser) {
                    OutlinedButton(
                        onClick = onSaveAddressToAccount,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_new_address_button"),
                    ) {
                        Text(if (preferArabic) "حفظ العنوان في الحساب" else "Save Address to Account")
                    }
                }
            }
        }
    }
}

@Composable
fun PaymentMethodSelectorCard(
    preferArabic: Boolean,
    methods: List<PaymentMethodOption>,
    selectedMethodId: String,
    onSelectMethod: (String) -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Payments,
                    contentDescription = null,
                    tint = semanticColors.syncActive,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (preferArabic) "طريقة الدفع" else "Payment Method",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            methods.forEach { method ->
                val isSelected = method.id == selectedMethodId
                val icon = when (method.id) {
                    "cash" -> Icons.Outlined.Payments
                    "apple_pay", "instapay", "benefit", "thawani" -> Icons.Outlined.AccountBalanceWallet
                    else -> Icons.Outlined.CreditCard
                }
                Surface(
                    onClick = { onSelectMethod(method.id) },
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
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("payment_method_${method.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectMethod(method.id) },
                        )
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) semanticColors.syncActive else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = method.label(preferArabic),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = method.description(preferArabic),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OrderConfirmationReceiptCard(
    order: ArchivedOrder,
    preferArabic: Boolean,
    currencyDecimals: Int,
    etaMins: Int,
    onOpenArchive: () -> Unit,
    onStartNewOrder: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val methodLabel = PaymentMethodOption.forCode(order.paymentMethod).label(preferArabic)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = semanticColors.syncContainer.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_confirmation_receipt_card"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = semanticColors.syncActive,
                    modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (preferArabic) "تم تأكيد طلبك بنجاح!" else "Your Order is Confirmed!",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (preferArabic) {
                            "تم تفريغ السلة وحفظ الطلب في الأرشيف وطلبات الشراء السابقة."
                        } else {
                            "Your cart is cleared and the order has been saved to your Order Archive."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semanticColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (order.trackingNumber.isNotBlank()) {
                        ReceiptRow(
                            label = if (preferArabic) "رقم التتبع" else "Tracking #",
                            value = "#${order.trackingNumber}",
                            highlight = true,
                        )
                    }
                    ReceiptRow(
                        label = if (preferArabic) "المتجر / الجهة" else "Provider",
                        value = order.storeName.ifBlank { "Mudeef" },
                    )
                    ReceiptRow(
                        label = if (preferArabic) "الإجمالي" else "Total",
                        value = formatCurrencyAmount(order.totalAmount, currencyDecimals, order.currency),
                        highlight = true,
                    )
                    ReceiptRow(
                        label = if (preferArabic) "طريقة الدفع" else "Payment",
                        value = methodLabel,
                    )
                    ReceiptRow(
                        label = if (preferArabic) "التوصيل المتوقع" else "Est. Delivery",
                        value = if (preferArabic) "~$etaMins دقيقة" else "~$etaMins mins",
                    )
                    if (order.customerAddress.isNotBlank()) {
                        ReceiptRow(
                            label = if (preferArabic) "العنوان" else "Address",
                            value = order.customerAddress,
                        )
                    }
                }
            }

            Button(
                onClick = onOpenArchive,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("receipt_open_archive_button"),
            ) {
                Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (preferArabic) {
                        "إدارة الطلب في الأرشيف والطلبات السابقة"
                    } else {
                        "Manage in Order Archive & Past Orders"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = onStartNewOrder,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("receipt_new_order_button"),
            ) {
                Text(if (preferArabic) "بدء طلب جديد" else "Start New Order")
            }
        }
    }
}

@Composable
private fun ReceiptRow(
    label: String,
    value: String,
    highlight: Boolean = false,
) {
    val semanticColors = LocalMudeefColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlight) semanticColors.syncActive else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
