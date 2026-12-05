package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessType
import com.example.data.model.CountrySetting
import com.example.data.model.NationalIdRule
import com.example.data.model.PosConnectionTestResult
import com.example.data.model.PosProviderCatalog
import com.example.data.model.PosProviderMeta
import com.example.data.model.TenantRecord
import com.example.ui.theme.LocalMudeefColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderEntitySection(
    preferArabic: Boolean,
    countries: List<CountrySetting>,
    selectedCountry: CountrySetting,
    businessType: BusinessType,
    businessName: String,
    managerName: String,
    managerCivilId: String,
    commercialRegistration: String,
    idRule: NationalIdRule,
    existingTenant: TenantRecord?,
    onSelectCountry: (String) -> Unit,
    onSelectBusinessType: (BusinessType) -> Unit,
    onBusinessNameChange: (String) -> Unit,
    onManagerNameChange: (String) -> Unit,
    onManagerCivilIdChange: (String) -> Unit,
    onCommercialRegChange: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val hintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar")
    var countryMenuExpanded by remember { mutableStateOf(false) }

    SectionCard(
        title = if (preferArabic) "١. بيانات المنشأة والمسؤول المفوّض" else "1. Legal Entity & Authorized Manager",
        subtitle = if (preferArabic) {
            "تُستخدم للتحقق النظامي وربط فواتير ونشاط المنشأة بالدولة."
        } else {
            "Used for merchant verification and regional compliance."
        },
        tag = "provider_section_entity",
    ) {
        Text(
            text = if (preferArabic) "نوع النشاط" else "Business Type",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            BusinessType.entries.forEach { type ->
                val selected = businessType == type
                Surface(
                    onClick = { onSelectBusinessType(type) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else semanticColors.hairline,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("provider_business_type_${type.code}"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = type.label(preferArabic),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Country dropdown selector
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { countryMenuExpanded = true },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semanticColors.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("provider_country_selector"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (preferArabic) "الدولة" else "Country",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${selectedCountry.flagEmoji} ${selectedCountry.displayName(preferArabic)} (${selectedCountry.countryCode})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                }
            }

            DropdownMenu(
                expanded = countryMenuExpanded,
                onDismissRequest = { countryMenuExpanded = false },
            ) {
                countries.forEach { c ->
                    DropdownMenuItem(
                        text = {
                            Text("${c.flagEmoji} ${c.displayName(preferArabic)} (${c.countryCode})")
                        },
                        onClick = {
                            countryMenuExpanded = false
                            onSelectCountry(c.countryCode)
                        },
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompact = maxWidth < 540.dp
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val maskedSuffix = existingTenant?.managerCivilId
                    ?.takeIf { it.contains("•") }
                    ?.let { " ($it)" }
                    .orEmpty()

                if (isCompact) {
                    OutlinedTextField(
                        value = businessName,
                        onValueChange = onBusinessNameChange,
                        label = { Text(if (preferArabic) "الاسم التجاري للمنشأة *" else "Business Name *") },
                        placeholder = { Text(if (preferArabic) "مثال: مطعم دار مُضيف" else "e.g. Mudeef Kitchen") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(hintLocales = hintLocales),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_business_name_input"),
                    )
                    OutlinedTextField(
                        value = managerName,
                        onValueChange = onManagerNameChange,
                        label = { Text(if (preferArabic) "اسم المدير / المفوض *" else "Manager Name *") },
                        placeholder = { Text(if (preferArabic) "الاسم الثلاثي" else "Full name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(hintLocales = hintLocales),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_manager_name_input"),
                    )
                    OutlinedTextField(
                        value = managerCivilId,
                        onValueChange = onManagerCivilIdChange,
                        label = { Text("${idRule.fieldLabel(preferArabic)}$maskedSuffix") },
                        placeholder = { Text(idRule.placeholder(preferArabic)) },
                        supportingText = { Text(idRule.hint(preferArabic)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (idRule.isNumericOnly) KeyboardType.Number else KeyboardType.Text,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_civil_id_input"),
                    )
                    OutlinedTextField(
                        value = commercialRegistration,
                        onValueChange = onCommercialRegChange,
                        label = { Text(if (preferArabic) "السجل التجاري / الرخصة *" else "Commercial Registration *") },
                        placeholder = { Text(if (preferArabic) "مثال: CR-482910" else "e.g. CR-482910") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_cr_input"),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = businessName,
                            onValueChange = onBusinessNameChange,
                            label = { Text(if (preferArabic) "الاسم التجاري للمنشأة *" else "Business Name *") },
                            placeholder = { Text(if (preferArabic) "مثال: مطعم دار مُضيف" else "e.g. Mudeef Kitchen") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(hintLocales = hintLocales),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_business_name_input"),
                        )
                        OutlinedTextField(
                            value = managerName,
                            onValueChange = onManagerNameChange,
                            label = { Text(if (preferArabic) "اسم المدير / المفوض *" else "Manager Name *") },
                            placeholder = { Text(if (preferArabic) "الاسم الثلاثي" else "Full name") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(hintLocales = hintLocales),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_manager_name_input"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = managerCivilId,
                            onValueChange = onManagerCivilIdChange,
                            label = { Text("${idRule.fieldLabel(preferArabic)}$maskedSuffix") },
                            placeholder = { Text(idRule.placeholder(preferArabic)) },
                            supportingText = { Text(idRule.hint(preferArabic)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (idRule.isNumericOnly) KeyboardType.Number else KeyboardType.Text,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_civil_id_input"),
                        )
                        OutlinedTextField(
                            value = commercialRegistration,
                            onValueChange = onCommercialRegChange,
                            label = { Text(if (preferArabic) "السجل التجاري / الرخصة *" else "Commercial Registration *") },
                            placeholder = { Text(if (preferArabic) "مثال: CR-482910" else "e.g. CR-482910") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_cr_input"),
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = semanticColors.syncContainer.copy(alpha = 0.25f),
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (preferArabic) {
                    "ملاحظة: يتم ضبط إعدادات الفروع ونظام نقاط البيع (POS) وصلاحيات الكتالوج والوكيل الذكي من داخل لوحة تحكم المنشأة فور التفعيل."
                } else {
                    "Note: Branch, POS integration, catalog permissions, and AI agent credentials are configured inside your Provider Dashboard after activation."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderPosSection(
    preferArabic: Boolean,
    posProvider: String,
    posMeta: PosProviderMeta,
    posStoreId: String,
    posEndpointUrl: String,
    posApiKey: String,
    existingTenant: TenantRecord?,
    isTestingPos: Boolean,
    posTestResult: PosConnectionTestResult?,
    allowReadProducts: Boolean,
    allowReadCategories: Boolean,
    allowReadOffers: Boolean,
    onPosProviderChange: (String) -> Unit,
    onPosStoreIdChange: (String) -> Unit,
    onPosEndpointChange: (String) -> Unit,
    onPosApiKeyChange: (String) -> Unit,
    onTestPosClick: () -> Unit,
    onAllowProductsChange: (Boolean) -> Unit,
    onAllowCategoriesChange: (Boolean) -> Unit,
    onAllowOffersChange: (Boolean) -> Unit,
    isInspectingPosCatalog: Boolean = false,
    onInspectPosCatalogClick: (() -> Unit)? = null,
    onOpenLivePosReviewClick: (() -> Unit)? = null,
) {
    val semanticColors = LocalMudeefColors.current
    var posMenuExpanded by remember { mutableStateOf(false) }

    SectionCard(
        title = if (preferArabic) "٢. التكامل التقني ونقطة البيع (POS)" else "2. POS Technical Integration",
        subtitle = if (preferArabic) {
            "اختر نظام نقاط البيع وحدد صلاحيات قراءة المنتجات والتصنيفات والعروض."
        } else {
            "Connect your POS provider and configure catalog read permissions."
        },
        tag = "provider_section_pos",
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompact = maxWidth < 540.dp
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val posSelectorBox: @Composable (Modifier) -> Unit = { boxMod ->
                    Box(modifier = boxMod) {
                        Surface(
                            onClick = { posMenuExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .testTag("provider_pos_selector"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (preferArabic) "مزود نظام نقاط البيع" else "POS Provider",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = posMeta.label(preferArabic),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                            }
                        }

                        DropdownMenu(
                            expanded = posMenuExpanded,
                            onDismissRequest = { posMenuExpanded = false },
                        ) {
                            PosProviderCatalog.providers.forEach { provider ->
                                DropdownMenuItem(
                                    text = { Text(provider.label(preferArabic)) },
                                    onClick = {
                                        posMenuExpanded = false
                                        onPosProviderChange(provider.displayName)
                                    },
                                )
                            }
                        }
                    }
                }

                if (isCompact) {
                    posSelectorBox(Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = posStoreId,
                        onValueChange = onPosStoreIdChange,
                        label = { Text(posMeta.branchIdLabel(preferArabic)) },
                        placeholder = { Text(posMeta.branchIdPlaceholder) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_pos_store_id_input"),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        posSelectorBox(Modifier.weight(1f))
                        OutlinedTextField(
                            value = posStoreId,
                            onValueChange = onPosStoreIdChange,
                            label = { Text(posMeta.branchIdLabel(preferArabic)) },
                            placeholder = { Text(posMeta.branchIdPlaceholder) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_pos_store_id_input"),
                        )
                    }
                }

                OutlinedTextField(
                    value = posEndpointUrl,
                    onValueChange = onPosEndpointChange,
                    label = { Text(if (preferArabic) "رابط نقطة النهاية البرمجية (API Endpoint) *" else "POS API Endpoint URL *") },
                    placeholder = { Text(posMeta.endpointPlaceholder) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("provider_pos_endpoint_input"),
                )

                val existingKeyHint = existingTenant?.posApiKeyMasked
                    ?.takeIf { it.isNotBlank() }
                    ?.let { " ($it)" }
                    .orEmpty()

                val testPosBtn: @Composable (Modifier) -> Unit = { btnMod ->
                    OutlinedButton(
                        onClick = onTestPosClick,
                        enabled = !isTestingPos && posEndpointUrl.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = btnMod
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("provider_pos_test_button"),
                    ) {
                        if (isTestingPos) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Power, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTestingPos) {
                                if (preferArabic) "جاري الاختبار..." else "Testing..."
                            } else {
                                if (preferArabic) "اختبار الاتصال" else "Test Connection"
                            },
                            maxLines = 1,
                        )
                    }
                }

                if (isCompact) {
                    OutlinedTextField(
                        value = posApiKey,
                        onValueChange = onPosApiKeyChange,
                        label = {
                            Text(
                                (if (preferArabic) "مفتاح ربط POS" else "POS API Key") +
                                    " (${posMeta.authHeaderHint})$existingKeyHint",
                            )
                        },
                        placeholder = { Text(if (preferArabic) "أدخل مفتاح API عند الإضافة أو التحديث" else "Enter API key to add or rotate") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_pos_apikey_input"),
                    )
                    testPosBtn(Modifier.fillMaxWidth())
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = posApiKey,
                            onValueChange = onPosApiKeyChange,
                            label = {
                                Text(
                                    (if (preferArabic) "مفتاح ربط POS" else "POS API Key") +
                                        " (${posMeta.authHeaderHint})$existingKeyHint",
                                )
                            },
                            placeholder = { Text(if (preferArabic) "أدخل مفتاح API عند الإضافة أو التحديث" else "Enter API key to add or rotate") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_pos_apikey_input"),
                        )
                        testPosBtn(Modifier)
                    }
                }

                if (onInspectPosCatalogClick != null) {
                    OutlinedButton(
                        onClick = onInspectPosCatalogClick,
                        enabled = !isInspectingPosCatalog && !isTestingPos && posEndpointUrl.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("provider_pos_inspect_button"),
                    ) {
                        if (isInspectingPosCatalog) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isInspectingPosCatalog) {
                                if (preferArabic) "جاري فحص وسحب المنتجات الحية..." else "Inspecting live library..."
                            } else {
                                if (preferArabic) "فحص ومعاينة منتجات الرابط (العدد والبيان الحي)" else "Verify & Preview Live Library Products"
                            },
                        )
                    }
                }

                if (posTestResult != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (posTestResult.ok) {
                            semanticColors.syncContainer.copy(alpha = 0.45f)
                        } else {
                            semanticColors.priorityHighContainer.copy(alpha = 0.6f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_pos_test_result"),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (posTestResult.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (posTestResult.ok) semanticColors.syncActive else semanticColors.priorityHigh,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = posTestResult.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (posTestResult.ok) semanticColors.syncActive else semanticColors.priorityHigh,
                                )
                            }
                            if (posTestResult.previewSummary.isNotBlank()) {
                                Text(
                                    text = if (preferArabic) {
                                        "عينة حية من الرابط: ${posTestResult.previewSummary}"
                                    } else {
                                        "Live sample: ${posTestResult.previewSummary}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (posTestResult.ok && (posTestResult.itemCount ?: 0) > 0 && onOpenLivePosReviewClick != null) {
                                Button(
                                    onClick = onOpenLivePosReviewClick,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("setup_open_live_review_button"),
                                ) {
                                    Text(
                                        if (preferArabic) {
                                            "مراجعة ونشر (${posTestResult.itemCount}) منتج"
                                        } else {
                                            "Review & Publish (${posTestResult.itemCount})"
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = semanticColors.hairline)

                Text(
                    text = if (preferArabic) "صلاحيات قراءة الكتالوج:" else "POS Read Scope:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OnboardingCheckTile(
                            checked = allowReadProducts,
                            label = if (preferArabic) "قراءة المنتجات والوجبات" else "Read Products",
                            onCheckedChange = onAllowProductsChange,
                            modifier = Modifier.fillMaxWidth(),
                            tag = "provider_scope_products",
                        )
                        OnboardingCheckTile(
                            checked = allowReadCategories,
                            label = if (preferArabic) "قراءة التصنيفات" else "Read Categories",
                            onCheckedChange = onAllowCategoriesChange,
                            modifier = Modifier.fillMaxWidth(),
                            tag = "provider_scope_categories",
                        )
                        OnboardingCheckTile(
                            checked = allowReadOffers,
                            label = if (preferArabic) "قراءة العروض" else "Read Offers",
                            onCheckedChange = onAllowOffersChange,
                            modifier = Modifier.fillMaxWidth(),
                            tag = "provider_scope_offers",
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OnboardingCheckTile(
                            checked = allowReadProducts,
                            label = if (preferArabic) "قراءة المنتجات والوجبات" else "Read Products",
                            onCheckedChange = onAllowProductsChange,
                            modifier = Modifier.weight(1f),
                            tag = "provider_scope_products",
                        )
                        OnboardingCheckTile(
                            checked = allowReadCategories,
                            label = if (preferArabic) "قراءة التصنيفات" else "Read Categories",
                            onCheckedChange = onAllowCategoriesChange,
                            modifier = Modifier.weight(1f),
                            tag = "provider_scope_categories",
                        )
                        OnboardingCheckTile(
                            checked = allowReadOffers,
                            label = if (preferArabic) "قراءة العروض" else "Read Offers",
                            onCheckedChange = onAllowOffersChange,
                            modifier = Modifier.weight(1f),
                            tag = "provider_scope_offers",
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProviderAgentSection(
    preferArabic: Boolean,
    selectedCountry: CountrySetting,
    whatsappBusinessNumber: String,
    notificationEmail: String,
    paymentMerchantId: String,
    agentApiToken: String,
    existingTenant: TenantRecord?,
    capReceiveOrders: Boolean,
    capHandleReturns: Boolean,
    capCollectPayments: Boolean,
    capResolveComplaints: Boolean,
    capNotifyCustomer: Boolean,
    onWhatsappChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onMerchantIdChange: (String) -> Unit,
    onAgentTokenChange: (String) -> Unit,
    onCapReceiveOrdersChange: (Boolean) -> Unit,
    onCapHandleReturnsChange: (Boolean) -> Unit,
    onCapCollectPaymentsChange: (Boolean) -> Unit,
    onCapResolveComplaintsChange: (Boolean) -> Unit,
    onCapNotifyCustomerChange: (Boolean) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val gatewayCode = selectedCountry.resolvedPaymentGateway()
    val gatewayLabel = selectedCountry.resolvedPaymentGatewayLabel(preferArabic)

    SectionCard(
        title = if (preferArabic) "٣. الوكيل الذكي وصلاحيات خدمة العملاء" else "3. AI Agent & Automated Service Capabilities",
        subtitle = if (preferArabic) {
            "بيانات التواصل مع المنشأة وبوابة الدفع وصلاحيات التشغيل الآلي."
        } else {
            "Business contact channels, payment merchant ID, and automated agent permissions."
        },
        tag = "provider_section_agent",
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompact = maxWidth < 540.dp
            val tokenMaskSuffix = existingTenant?.agentTokenMasked
                ?.takeIf { it.isNotBlank() }
                ?.let { " ($it)" }
                .orEmpty()

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isCompact) {
                    OutlinedTextField(
                        value = whatsappBusinessNumber,
                        onValueChange = onWhatsappChange,
                        label = { Text(if (preferArabic) "رقم واتساب الأعمال *" else "WhatsApp Business Number *") },
                        placeholder = { Text("${selectedCountry.dialCode}5xxxxxxx") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_whatsapp_input"),
                    )
                    OutlinedTextField(
                        value = notificationEmail,
                        onValueChange = onEmailChange,
                        label = { Text(if (preferArabic) "بريد إشعارات الطلبات *" else "Notification Email *") },
                        placeholder = { Text("orders@yourbusiness.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_email_input"),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = whatsappBusinessNumber,
                            onValueChange = onWhatsappChange,
                            label = { Text(if (preferArabic) "رقم واتساب الأعمال *" else "WhatsApp Business Number *") },
                            placeholder = { Text("${selectedCountry.dialCode}5xxxxxxx") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_whatsapp_input"),
                        )
                        OutlinedTextField(
                            value = notificationEmail,
                            onValueChange = onEmailChange,
                            label = { Text(if (preferArabic) "بريد إشعارات الطلبات *" else "Notification Email *") },
                            placeholder = { Text("orders@yourbusiness.com") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_email_input"),
                        )
                    }
                }

                val merchantFieldBlock: @Composable (Modifier) -> Unit = { colMod ->
                    Column(modifier = colMod) {
                        OutlinedTextField(
                            value = paymentMerchantId,
                            onValueChange = onMerchantIdChange,
                            label = {
                                Text(
                                    if (preferArabic) {
                                        "معرّف التاجر لبوابة الدفع ($gatewayLabel)"
                                    } else {
                                        "Payment Merchant ID ($gatewayLabel)"
                                    },
                                )
                            },
                            placeholder = {
                                Text(
                                    if (gatewayCode == "instapay") {
                                        "instapay_ipa / mobile_or_bank"
                                    } else {
                                        "${gatewayCode}_merchant_id"
                                    },
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("provider_merchant_id_input"),
                        )
                        if (gatewayCode == "instapay") {
                            Text(
                                text = if (preferArabic) {
                                    "ملاحظة: التحويل عبر إنستاباي (InstaPay) مفعّل لحساب بنكي أو محفظة برقم الموبايل — ويدعم نظام التقسيط حسب المتاح في إعدادات الدولة."
                                } else {
                                    "Note: InstaPay (bank or mobile wallet transfer) is active — installment options follow country settings."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = semanticColors.priorityMedium,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }

                if (isCompact) {
                    merchantFieldBlock(Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = agentApiToken,
                        onValueChange = onAgentTokenChange,
                        label = {
                            Text(
                                (if (preferArabic) "رمز ربط الوكيل (اختياري)" else "Agent API Token (optional)") +
                                    tokenMaskSuffix,
                            )
                        },
                        placeholder = { Text(if (preferArabic) "يُحفظ مشفراً عند الإدخال" else "Stored masked if provided") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_agent_token_input"),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        merchantFieldBlock(Modifier.weight(1f))
                        OutlinedTextField(
                            value = agentApiToken,
                            onValueChange = onAgentTokenChange,
                            label = {
                                Text(
                                    (if (preferArabic) "رمز ربط الوكيل (اختياري)" else "Agent API Token (optional)") +
                                        tokenMaskSuffix,
                                )
                            },
                            placeholder = { Text(if (preferArabic) "يُحفظ مشفراً عند الإدخال" else "Stored masked if provided") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("provider_agent_token_input"),
                        )
                    }
                }

                HorizontalDivider(color = semanticColors.hairline)

                Text(
                    text = if (preferArabic) "صلاحيات وكيل مُضيف الآلي (اختر واحدة على الأقل):" else "Automated Agent Capabilities:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )

                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OnboardingCheckTile(
                            checked = capReceiveOrders,
                            label = if (preferArabic) "استلام وتأكيد الطلبات" else "Receive & Confirm Orders",
                            onCheckedChange = onCapReceiveOrdersChange,
                            modifier = Modifier.fillMaxWidth(),
                            tag = "provider_cap_orders",
                        )
                        OnboardingCheckTile(
                            checked = capHandleReturns,
                            label = if (preferArabic) "معالجة المرتجعات والإلغاء" else "Handle Returns",
                            onCheckedChange = onCapHandleReturnsChange,
                            modifier = Modifier.fillMaxWidth(),
                            tag = "provider_cap_returns",
                        )
                        OnboardingCheckTile(
                            checked = capCollectPayments,
                            label = if (preferArabic) "تحصيل المدفوعات" else "Collect Payments",
                            onCheckedChange = onCapCollectPaymentsChange,
                            modifier = Modifier.fillMaxWidth(),
                            tag = "provider_cap_payments",
                        )
                        OnboardingCheckTile(
                            checked = capResolveComplaints,
                            label = if (preferArabic) "حل شكاوى العملاء" else "Resolve Complaints",
                            onCheckedChange = onCapResolveComplaintsChange,
                            modifier = Modifier.fillMaxWidth(),
                            tag = "provider_cap_complaints",
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OnboardingCheckTile(
                            checked = capReceiveOrders,
                            label = if (preferArabic) "استلام وتأكيد الطلبات" else "Receive & Confirm Orders",
                            onCheckedChange = onCapReceiveOrdersChange,
                            modifier = Modifier.weight(1f),
                            tag = "provider_cap_orders",
                        )
                        OnboardingCheckTile(
                            checked = capHandleReturns,
                            label = if (preferArabic) "معالجة المرتجعات والإلغاء" else "Handle Returns",
                            onCheckedChange = onCapHandleReturnsChange,
                            modifier = Modifier.weight(1f),
                            tag = "provider_cap_returns",
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OnboardingCheckTile(
                            checked = capCollectPayments,
                            label = if (preferArabic) "تحصيل المدفوعات" else "Collect Payments",
                            onCheckedChange = onCapCollectPaymentsChange,
                            modifier = Modifier.weight(1f),
                            tag = "provider_cap_payments",
                        )
                        OnboardingCheckTile(
                            checked = capResolveComplaints,
                            label = if (preferArabic) "حل شكاوى العملاء" else "Resolve Complaints",
                            onCheckedChange = onCapResolveComplaintsChange,
                            modifier = Modifier.weight(1f),
                            tag = "provider_cap_complaints",
                        )
                    }
                }
                OnboardingCheckTile(
                    checked = capNotifyCustomer,
                    label = if (preferArabic) "إرسال تحديثات حالة الطلب للعميل" else "Notify Customer of Order Status",
                    onCheckedChange = onCapNotifyCustomerChange,
                    modifier = Modifier.fillMaxWidth(),
                    tag = "provider_cap_notify",
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (preferArabic) {
                    "تُشفّر بيانات المفاتيح والرقم المدني وتظهر بصورة مقنّعة لحماية منشأتك."
                } else {
                    "API keys and national ID numbers are securely masked for your establishment's protection."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    tag: String,
    content: @Composable () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}

@Composable
private fun OnboardingCheckTile(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tag: String,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (checked) semanticColors.syncContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, if (checked) semanticColors.syncActive.copy(alpha = 0.45f) else semanticColors.hairline),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .testTag(tag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
