package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.TenantRecord
import com.example.data.model.formatCurrencyAmount
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.ThermalReceiptUtils

@Composable
fun ThermalReceiptDialog(
    doc: FinancialDocumentRow,
    tenant: TenantRecord,
    businessLogoUrl: String,
    decimals: Int,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val semanticColors = LocalMudeefColors.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            tonalElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .testTag("thermal_receipt_dialog"),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (preferArabic) "معاينة ريسيت 58mm" else "58mm Thermal Receipt",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("thermal_receipt_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (preferArabic) "إغلاق" else "Close",
                        )
                    }
                }

                HorizontalDivider(color = semanticColors.hairline)

                // Authentic 57-58mm thermal slip preview card
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (businessLogoUrl.startsWith("http")) {
                            AsyncImage(
                                model = businessLogoUrl,
                                contentDescription = tenant.businessName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(48.dp)
                                    .fillMaxWidth(0.6f),
                            )
                        }

                        Text(
                            text = tenant.businessName.ifBlank { "Mudeef Establishment" },
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        if (tenant.commercialRegistration.isNotBlank()) {
                            Text(
                                text = "CR: ${tenant.commercialRegistration}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        DashedThermalDivider()

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = semanticColors.syncContainer,
                        ) {
                            Text(
                                text = doc.docType.label(preferArabic),
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = semanticColors.syncActive,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        ThermalKeyValue("#", doc.docNumber)
                        if (doc.relatedDocNumber.isNotBlank()) {
                            ThermalKeyValue("Ref", doc.relatedDocNumber)
                        }
                        ThermalKeyValue(
                            if (preferArabic) "التاريخ" else "Date",
                            ThermalReceiptUtils.formatTimestamp(doc.issuedAtMs),
                        )
                        ThermalKeyValue(
                            if (preferArabic) "العميل" else "Customer",
                            doc.customerName.ifBlank { "-" },
                        )
                        if (doc.paymentMethod.isNotBlank()) {
                            ThermalKeyValue(
                                if (preferArabic) "الدفع" else "Pay",
                                doc.paymentMethod,
                            )
                        }

                        DashedThermalDivider()

                        if (doc.items.isNotEmpty()) {
                            doc.items.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${item.name} ×${item.qty}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = formatCurrencyAmount(item.total, decimals, doc.currencyCode),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        DashedThermalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (preferArabic) "الإجمالي" else "TOTAL",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = formatCurrencyAmount(doc.amount, decimals, doc.currencyCode),
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        if (doc.reason.isNotBlank()) {
                            DashedThermalDivider()
                            Text(
                                text = doc.reason,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }

                        DashedThermalDivider()
                        Text(
                            text = "Powered by Mudeef · 58mm",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            ThermalReceiptUtils.sendReceiptEmailOrShare(
                                context = context,
                                doc = doc,
                                tenant = tenant,
                                decimals = decimals,
                                preferArabic = preferArabic,
                            )
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("thermal_receipt_email_button"),
                    ) {
                        Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferArabic) "إيميل / مشاركة" else "Email / Share")
                    }

                    Button(
                        onClick = {
                            ThermalReceiptUtils.print58mmReceipt(
                                context = context,
                                doc = doc,
                                tenant = tenant,
                                businessLogoUrl = businessLogoUrl,
                                decimals = decimals,
                                preferArabic = preferArabic,
                            )
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("thermal_receipt_print_button"),
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferArabic) "طباعة 58mm" else "Print 58mm")
                    }
                }
            }
        }
    }
}

@Composable
private fun DashedThermalDivider() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .height(1.dp)
            .background(LocalMudeefColors.current.hairline),
    )
}

@Composable
private fun ThermalKeyValue(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }
}
