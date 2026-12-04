package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CountrySetting
import com.example.data.model.InstallmentCheckStatus
import com.example.data.model.InstallmentVerificationResult
import com.example.data.model.PaymentMethodOption
import com.example.data.model.formatCurrencyAmount
import com.example.ui.theme.LocalMudeefColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentMethodSelectorCard(
    preferArabic: Boolean,
    activeCountry: CountrySetting,
    methods: List<PaymentMethodOption>,
    selectedMethodId: String,
    orderTotal: Double,
    currency: String,
    installmentPhone: String,
    installmentVerification: InstallmentVerificationResult,
    onSelectMethod: (String) -> Unit,
    onInstallmentPhoneChange: (String) -> Unit,
    onVerifyInstallment: (phone: String, providerId: String) -> Unit,
    onSwitchFallbackPayment: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val directFallbackMethods = methods.filterNot { it.isInstallment }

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
                    text = if (preferArabic) {
                        "طريقة الدفع المتاحة (${activeCountry.displayName(true)})"
                    } else {
                        "Payment Methods (${activeCountry.displayName(false)})"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            methods.forEach { method ->
                val isSelected = method.id == selectedMethodId
                val icon = when {
                    method.id == "cash" -> Icons.Outlined.Payments
                    method.id in setOf("apple_pay", "instapay", "benefit", "thawani") ->
                        Icons.Outlined.AccountBalanceWallet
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
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = method.label(preferArabic),
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (method.isInstallment) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = semanticColors.priorityMediumContainer,
                                        ) {
                                            Text(
                                                text = if (preferArabic) "تقسيط" else "Installments",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = semanticColors.priorityMedium,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = method.description(preferArabic),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (isSelected && method.isInstallment) {
                            InstallmentVerificationPanel(
                                preferArabic = preferArabic,
                                activeCountry = activeCountry,
                                method = method,
                                orderTotal = orderTotal,
                                currency = currency,
                                installmentPhone = installmentPhone,
                                verification = installmentVerification,
                                fallbackMethods = directFallbackMethods,
                                onPhoneChange = onInstallmentPhoneChange,
                                onVerifyClick = { onVerifyInstallment(installmentPhone, method.id) },
                                onSwitchFallback = onSwitchFallbackPayment,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstallmentVerificationPanel(
    preferArabic: Boolean,
    activeCountry: CountrySetting,
    method: PaymentMethodOption,
    orderTotal: Double,
    currency: String,
    installmentPhone: String,
    verification: InstallmentVerificationResult,
    fallbackMethods: List<PaymentMethodOption>,
    onPhoneChange: (String) -> Unit,
    onVerifyClick: () -> Unit,
    onSwitchFallback: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val totalFormatted = formatCurrencyAmount(orderTotal, activeCountry.currencyDecimals, currency)
    val matchesCurrentProvider = PaymentMethodOption.normalizeCode(verification.providerId) == method.id
    val activeResult = verification.takeIf { matchesCurrentProvider && it.status != InstallmentCheckStatus.IDLE }
    val isChecking = activeResult?.status == InstallmentCheckStatus.CHECKING
    val dialHint = activeCountry.dialCode.trim().takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
            .testTag("installment_verification_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhoneAndroid,
                    contentDescription = null,
                    tint = semanticColors.syncActive,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (preferArabic) {
                        "التحقق من حساب ${method.label(true)} لقيمة $totalFormatted"
                    } else {
                        "Verify ${method.label(false)} limit for $totalFormatted"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            OutlinedTextField(
                value = installmentPhone,
                onValueChange = onPhoneChange,
                label = {
                    Text(
                        if (preferArabic) {
                            "رقم الهاتف المسجل في ${method.label(true)} $dialHint"
                        } else {
                            "Phone registered with ${method.label(false)} $dialHint"
                        },
                    )
                },
                placeholder = {
                    val sample = when (activeCountry.countryCode.uppercase()) {
                        "EG" -> "010xxxxxxxx / +2010xxxxxxxx"
                        "JO" -> "079xxxxxxx / +96279xxxxxxx"
                        else -> "${activeCountry.dialCode}xxxxxxxx"
                    }
                    Text(sample)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("installment_phone_input"),
            )

            Button(
                onClick = onVerifyClick,
                enabled = !isChecking && installmentPhone.isNotBlank(),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("verify_installment_button"),
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (preferArabic) "جاري فحص الرصيد والأهلية..." else "Checking limit...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (preferArabic) {
                            "التحقق من الرصيد والأهلية للتقسيط"
                        } else {
                            "Check Installment Eligibility"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (activeResult != null && !isChecking) {
                val approved = activeResult.isApproved
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (approved) {
                        semanticColors.syncContainer.copy(alpha = 0.5f)
                    } else {
                        semanticColors.priorityMediumContainer.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (approved) semanticColors.syncActive else semanticColors.priorityHigh.copy(alpha = 0.55f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("installment_verification_result"),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (approved) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                                contentDescription = null,
                                tint = if (approved) semanticColors.syncActive else semanticColors.priorityHigh,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = activeResult.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        if (activeResult.shouldSuggestFallback && fallbackMethods.isNotEmpty()) {
                            HorizontalDivider(color = semanticColors.hairline)
                            Text(
                                text = if (preferArabic) {
                                    "التحويل السريع لطريقة دفع مباشرة:"
                                } else {
                                    "Switch directly to:"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                fallbackMethods.forEach { alt ->
                                    OutlinedButton(
                                        onClick = { onSwitchFallback(alt.id) },
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("fallback_payment_${alt.id}"),
                                    ) {
                                        Text(
                                            text = alt.label(preferArabic),
                                            style = MaterialTheme.typography.labelMedium,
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
        }
    }
}
