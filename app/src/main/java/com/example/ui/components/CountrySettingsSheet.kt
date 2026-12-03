package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextDecoration
import com.example.data.model.CountryResolution
import com.example.data.model.CountrySetting
import com.example.data.model.LegalDocumentType
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.CountryLocationHelper
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CountrySettingsSheet(
    resolution: CountryResolution,
    availableCountries: List<CountrySetting>,
    preferArabic: Boolean,
    isDetecting: Boolean,
    onDetectLocation: () -> Unit,
    onSelectCountry: (String) -> Unit,
    onToggleLanguage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val active = resolution.activeCountry
    var permissionDeniedNote by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionDeniedNote = !granted
        onDetectLocation()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 380.dp
            val maxBodyHeight = (maxHeight * 0.72f).coerceAtLeast(260.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxBodyHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isNarrow) 14.dp else 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
                    .testTag("country_settings_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header: Flag + Country Name + Settings badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = active.flagEmoji,
                        fontSize = 30.sp,
                        modifier = Modifier.testTag("country_sheet_flag"),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (preferArabic) {
                                "${active.displayName(true)} (${active.countryCode})"
                            } else {
                                "${active.displayName(false)} (${active.countryCode})"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("country_sheet_title"),
                        )
                        Text(
                            text = if (preferArabic) {
                                "إعدادات الدولة والعملة الحالية"
                            } else {
                                "Active country & currency settings"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = semanticColors.syncContainer,
                        border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = semanticColors.syncActive,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = active.currencyCode,
                                style = MaterialTheme.typography.labelMedium,
                                color = semanticColors.syncActive,
                            )
                        }
                    }
                }

                // Location detection status banner
                val detectedDisplay = resolution.detectedCountryName
                    ?.takeIf { it.isNotBlank() }
                    ?: resolution.detectedCountryCode
                val statusBannerText = when {
                    resolution.locationSource == "manual" -> if (preferArabic) {
                        "تم اختيار الدولة يدوياً من القائمة: ${active.flagEmoji} ${active.displayName(true)}"
                    } else {
                        "Manually selected: ${active.flagEmoji} ${active.displayName(false)}"
                    }

                    resolution.matchedInTable -> if (preferArabic) {
                        "تم تحديد موقعك الحالي (${detectedDisplay ?: active.countryCode}) وتطبيق إعدادات ${active.displayName(true)}."
                    } else {
                        "Current location (${detectedDisplay ?: active.countryCode}) detected — ${active.displayName(false)} active."
                    }

                    !resolution.detectedCountryCode.isNullOrBlank() -> if (preferArabic) {
                        "موقعك المرصود (${detectedDisplay} / ${resolution.detectedCountryCode}) غير متاح ضمن الدول المدعومة — تم اعتماد الكويت ${active.flagEmoji} كإعداد افتراضي."
                    } else {
                        "Detected location (${detectedDisplay} / ${resolution.detectedCountryCode}) is not currently supported — defaulted to Kuwait ${active.flagEmoji}."
                    }

                    else -> if (preferArabic) {
                        "الإعداد الافتراضي الحالي: الكويت ${active.flagEmoji} (${active.currencyCode})."
                    } else {
                        "Default active country: Kuwait ${active.flagEmoji} (${active.currencyCode})."
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = semanticColors.syncContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = statusBannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("country_resolution_status"),
                        )
                        if (permissionDeniedNote) {
                            Text(
                                text = if (preferArabic) {
                                    "لم يُمنح إذن الموقع الجغرافي؛ تم استخدام الشبكة/المنطقة كبديل."
                                } else {
                                    "GPS permission was declined; using network/locale fallback."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = semanticColors.priorityHigh,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Button(
                                onClick = {
                                    if (CountryLocationHelper.hasLocationPermission(context)) {
                                        permissionDeniedNote = false
                                        onDetectLocation()
                                    } else {
                                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                },
                                enabled = !isDetecting,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("country_detect_location_button"),
                            ) {
                                if (isDetecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.MyLocation,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (preferArabic) "تحديد موقعي الحالي" else "Detect Location",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            OutlinedButton(
                                onClick = onToggleLanguage,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("country_sheet_language_toggle"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Translate,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (preferArabic) "English" else "العربية")
                            }
                        }
                    }
                }

                // Active Country Settings Card (from country_setting table)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("country_settings_details_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (preferArabic) "إعدادات الدولة النشطة" else "Active Country Settings",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        SettingRow(
                            label = if (preferArabic) "العملة" else "Currency",
                            value = "${active.currencyCode} (${active.displayCurrencySymbol(preferArabic)}) · ${active.currencyDecimals} ${if (preferArabic) "خانات" else "decimals"}",
                        )
                        if (active.dialCode.isNotBlank()) {
                            SettingRow(
                                label = if (preferArabic) "رمز الاتصال" else "Dial Code",
                                value = active.dialCode,
                            )
                        }
                        if (active.defaultArea.isNotBlank()) {
                            SettingRow(
                                label = if (preferArabic) "المنطقة الافتراضية" else "Default Area",
                                value = active.defaultArea,
                            )
                        }
                        active.defaultDeliveryFee?.let { fee ->
                            SettingRow(
                                label = if (preferArabic) "رسوم التوصيل" else "Delivery Fee",
                                value = String.format(Locale.US, "%.${active.currencyDecimals}f %s", fee, active.currencyCode),
                            )
                        }
                        active.minOrderAmount?.let { minOrder ->
                            SettingRow(
                                label = if (preferArabic) "الحد الأدنى للطلب" else "Min Order",
                                value = String.format(Locale.US, "%.${active.currencyDecimals}f %s", minOrder, active.currencyCode),
                            )
                        }
                        active.vatPercent?.let { vat ->
                            SettingRow(
                                label = if (preferArabic) "الضريبة" else "VAT / Tax",
                                value = "$vat%",
                            )
                        }
                        active.conciergeFeePercent?.let { feePct ->
                            SettingRow(
                                label = if (preferArabic) "رسوم الخدمة" else "Concierge Fee",
                                value = "$feePct%",
                            )
                        }
                        if (active.supportPhone.isNotBlank()) {
                            SettingRow(
                                label = if (preferArabic) "هاتف الدعم" else "Support Phone",
                                value = active.supportPhone,
                            )
                        }

                        if (active.extraSettings.isNotEmpty()) {
                            HorizontalDivider(color = semanticColors.hairline)
                            active.extraSettings.forEach { (key, value) ->
                                SettingRow(
                                    label = key.replace('_', ' ').replaceFirstChar { it.uppercase() },
                                    value = value,
                                )
                            }
                        }

                        if (active.paymentMethods.isNotEmpty()) {
                            HorizontalDivider(color = semanticColors.hairline)
                            Text(
                                text = if (preferArabic) "طرق الدفع المتاحة" else "Payment Methods",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                active.paymentMethods.forEach { method ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = semanticColors.syncContainer,
                                        border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.3f)),
                                    ) {
                                        Text(
                                            text = method.replace('_', ' ').uppercase(Locale.US),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semanticColors.syncActive,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = semanticColors.hairline)
                        Text(
                            text = if (preferArabic) "الشروط والسياسات المعتمدة" else "Terms & Policies",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                LegalDocumentType.TERMS to "country_link_terms",
                                LegalDocumentType.REFUND to "country_link_refund",
                                LegalDocumentType.PRIVACY to "country_link_privacy",
                            ).forEach { (docType, tag) ->
                                Surface(
                                    onClick = { activeLegalDoc = docType },
                                    shape = RoundedCornerShape(50),
                                    color = semanticColors.syncContainer.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag(tag),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = docType.title(preferArabic),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                textDecoration = TextDecoration.Underline,
                                            ),
                                            color = semanticColors.syncActive,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Country Switcher from country_setting table
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = semanticColors.syncActive,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (preferArabic) "الدول المدعومة" else "Supported Countries",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableCountries.forEach { item ->
                        val isSelected = item.countryCode.equals(active.countryCode, ignoreCase = true)
                        Surface(
                            onClick = { onSelectCountry(item.countryCode) },
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) semanticColors.syncContainer else MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) semanticColors.syncActive else semanticColors.hairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("country_option_${item.countryCode}"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(text = item.flagEmoji, fontSize = 22.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.displayName(preferArabic)} (${item.countryCode})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${item.currencyCode} · ${item.displayCurrencySymbol(preferArabic)}${
                                            item.dialCode.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = semanticColors.syncActive,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activeLegalDoc?.let { docType ->
        LegalPolicySheet(
            initialType = docType,
            activeCountry = active,
            preferArabic = preferArabic,
            onDismiss = { activeLegalDoc = null },
        )
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
) {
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
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
