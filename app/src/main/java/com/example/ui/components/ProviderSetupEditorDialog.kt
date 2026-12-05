package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BillingCycle
import com.example.data.model.CountrySetting
import com.example.data.model.NationalIdRules
import com.example.data.model.PosConnectionTestResult
import com.example.data.model.PosProviderCatalog
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantOnboardingPayload
import com.example.data.model.TenantRecord
import com.example.ui.theme.LocalMudeefColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderSetupEditorDialog(
    tenant: TenantRecord,
    activeCountry: CountrySetting,
    availableCountries: List<CountrySetting>,
    preferArabic: Boolean,
    isSaving: Boolean,
    isTestingPos: Boolean,
    posTestResult: PosConnectionTestResult?,
    onTestPosConnection: (provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit,
    onSaveSetup: (TenantOnboardingPayload) -> Unit,
    onDismiss: () -> Unit,
    isInspectingPosCatalog: Boolean = false,
    onInspectPosCatalog: ((provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit)? = null,
    onOpenLivePosReview: (() -> Unit)? = null,
) {
    val semanticColors = LocalMudeefColors.current
    val countriesList = remember(availableCountries, activeCountry) {
        availableCountries.ifEmpty { listOf(activeCountry) }
    }

    var countryCode by remember(tenant.id) { mutableStateOf(tenant.countryCode.ifBlank { activeCountry.countryCode }) }
    val selectedCountry = remember(countriesList, countryCode, activeCountry) {
        countriesList.firstOrNull { it.countryCode.equals(countryCode, ignoreCase = true) } ?: activeCountry
    }
    val idRule = remember(selectedCountry) { NationalIdRules.getRuleForCountry(selectedCountry) }

    var businessType by remember(tenant.id) { mutableStateOf(tenant.businessType) }
    var businessName by remember(tenant.id) { mutableStateOf(tenant.businessName) }
    var managerName by remember(tenant.id) { mutableStateOf(tenant.managerName) }
    var managerCivilId by remember(tenant.id) {
        mutableStateOf(tenant.managerCivilId.takeIf { !it.contains("•") }.orEmpty())
    }
    var commercialRegistration by remember(tenant.id) { mutableStateOf(tenant.commercialRegistration) }

    var posProvider by remember(tenant.id) { mutableStateOf(tenant.posProvider) }
    val posMeta = remember(posProvider) { PosProviderCatalog.getMeta(posProvider) }
    var posStoreId by remember(tenant.id) { mutableStateOf(tenant.posStoreId) }
    var posEndpointUrl by remember(tenant.id) { mutableStateOf(tenant.posEndpointUrl) }
    var posApiKey by remember(tenant.id) { mutableStateOf("") }
    var allowReadProducts by remember(tenant.id) { mutableStateOf(tenant.allowReadProducts) }
    var allowReadCategories by remember(tenant.id) { mutableStateOf(tenant.allowReadCategories) }
    var allowReadOffers by remember(tenant.id) { mutableStateOf(tenant.allowReadOffers) }

    var whatsappBusinessNumber by remember(tenant.id) { mutableStateOf(tenant.whatsappBusinessNumber) }
    var notificationEmail by remember(tenant.id) { mutableStateOf(tenant.notificationEmail) }
    var paymentMerchantId by remember(tenant.id) { mutableStateOf(tenant.paymentMerchantId) }
    var agentApiToken by remember(tenant.id) { mutableStateOf("") }
    var capReceiveOrders by remember(tenant.id) { mutableStateOf(tenant.capReceiveOrders) }
    var capHandleReturns by remember(tenant.id) { mutableStateOf(tenant.capHandleReturns) }
    var capCollectPayments by remember(tenant.id) { mutableStateOf(tenant.capCollectPayments) }
    var capResolveComplaints by remember(tenant.id) { mutableStateOf(tenant.capResolveComplaints) }
    var capNotifyCustomer by remember(tenant.id) { mutableStateOf(tenant.capNotifyCustomer) }

    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 600.dp
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isCompact) 0.dp else 20.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(if (isCompact) 0.dp else 24.dp),
                    color = MaterialTheme.colorScheme.background,
                    tonalElevation = 4.dp,
                    border = if (isCompact) null else BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier
                        .widthIn(max = 1020.dp)
                        .fillMaxSize()
                        .testTag("provider_setup_editor_dialog"),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = if (isCompact) 8.dp else 16.dp, vertical = 10.dp),
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = if (preferArabic) "رجوع" else "Back",
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (preferArabic) "إعدادات المنشأة والربط والوكيل" else "Entity, POS & AI Agent Settings",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = tenant.businessName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Outlined.Close, contentDescription = if (preferArabic) "إغلاق" else "Close")
                                }
                            }
                        }

                        HorizontalDivider(color = semanticColors.hairline)

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .imePadding()
                                .padding(horizontal = if (isCompact) 14.dp else 24.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (!validationError.isNullOrBlank()) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = semanticColors.priorityHighContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(12.dp),
                                    ) {
                                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = semanticColors.priorityHigh)
                                        Text(
                                            text = validationError.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = semanticColors.priorityHigh,
                                        )
                                    }
                                }
                            }

                            ProviderEntitySection(
                                preferArabic = preferArabic,
                                countries = countriesList,
                                selectedCountry = selectedCountry,
                                businessType = businessType,
                                businessName = businessName,
                                managerName = managerName,
                                managerCivilId = managerCivilId,
                                commercialRegistration = commercialRegistration,
                                idRule = idRule,
                                existingTenant = tenant,
                                onSelectCountry = { countryCode = it },
                                onSelectBusinessType = { businessType = it },
                                onBusinessNameChange = { businessName = it },
                                onManagerNameChange = { managerName = it },
                                onManagerCivilIdChange = { managerCivilId = it },
                                onCommercialRegChange = { commercialRegistration = it },
                            )

                            ProviderPosSection(
                                preferArabic = preferArabic,
                                posProvider = posProvider,
                                posMeta = posMeta,
                                posStoreId = posStoreId,
                                posEndpointUrl = posEndpointUrl,
                                posApiKey = posApiKey,
                                existingTenant = tenant,
                                isTestingPos = isTestingPos,
                                posTestResult = posTestResult,
                                allowReadProducts = allowReadProducts,
                                allowReadCategories = allowReadCategories,
                                allowReadOffers = allowReadOffers,
                                onPosProviderChange = { next ->
                                    posProvider = next
                                    val meta = PosProviderCatalog.getMeta(next)
                                    if (posEndpointUrl.isBlank() || PosProviderCatalog.providers.any { it.defaultBaseUrl == posEndpointUrl }) {
                                        posEndpointUrl = meta.defaultBaseUrl
                                    }
                                },
                                onPosStoreIdChange = { posStoreId = it },
                                onPosEndpointChange = { posEndpointUrl = it },
                                onPosApiKeyChange = { posApiKey = it },
                                onTestPosClick = {
                                    onTestPosConnection(posProvider, posEndpointUrl, posStoreId, posApiKey)
                                },
                                onAllowProductsChange = { allowReadProducts = it },
                                onAllowCategoriesChange = { allowReadCategories = it },
                                onAllowOffersChange = { allowReadOffers = it },
                                isInspectingPosCatalog = isInspectingPosCatalog,
                                onInspectPosCatalogClick = onInspectPosCatalog?.let { inspectFn ->
                                    { inspectFn(posProvider, posEndpointUrl, posStoreId, posApiKey) }
                                },
                                onOpenLivePosReviewClick = onOpenLivePosReview?.let { openFn ->
                                    {
                                        onDismiss()
                                        openFn()
                                    }
                                },
                            )

                            ProviderAgentSection(
                                preferArabic = preferArabic,
                                selectedCountry = selectedCountry,
                                whatsappBusinessNumber = whatsappBusinessNumber,
                                notificationEmail = notificationEmail,
                                paymentMerchantId = paymentMerchantId,
                                agentApiToken = agentApiToken,
                                existingTenant = tenant,
                                capReceiveOrders = capReceiveOrders,
                                capHandleReturns = capHandleReturns,
                                capCollectPayments = capCollectPayments,
                                capResolveComplaints = capResolveComplaints,
                                capNotifyCustomer = capNotifyCustomer,
                                onWhatsappChange = { whatsappBusinessNumber = it },
                                onEmailChange = { notificationEmail = it },
                                onMerchantIdChange = { paymentMerchantId = it },
                                onAgentTokenChange = { agentApiToken = it },
                                onCapReceiveOrdersChange = { capReceiveOrders = it },
                                onCapHandleReturnsChange = { capHandleReturns = it },
                                onCapCollectPaymentsChange = { capCollectPayments = it },
                                onCapResolveComplaintsChange = { capResolveComplaints = it },
                                onCapNotifyCustomerChange = { capNotifyCustomer = it },
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text(if (preferArabic) "إلغاء" else "Cancel")
                                }
                                Button(
                                    onClick = {
                                        validationError = null
                                        if (businessName.trim().length < 2) {
                                            validationError = if (preferArabic) "يرجى إدخال الاسم التجاري." else "Business name is required."
                                            return@Button
                                        }
                                        val cleanId = NationalIdRules.cleanId(managerCivilId)
                                        val keepingExistingId = tenant.managerCivilId.isNotBlank() && managerCivilId.isBlank()
                                        if (!keepingExistingId && managerCivilId.isNotBlank() && !NationalIdRules.validateNationalId(managerCivilId, selectedCountry)) {
                                            validationError = "${idRule.fieldLabel(preferArabic)}: ${idRule.hint(preferArabic)}"
                                            return@Button
                                        }
                                        onSaveSetup(
                                            TenantOnboardingPayload(
                                                countryCode = countryCode,
                                                businessType = businessType,
                                                businessName = businessName.trim(),
                                                managerName = managerName.trim().ifBlank { tenant.managerName },
                                                managerCivilId = if (keepingExistingId) "" else cleanId,
                                                commercialRegistration = commercialRegistration.trim().ifBlank { tenant.commercialRegistration },
                                                posProvider = posProvider,
                                                posEndpointUrl = posEndpointUrl.trim().ifBlank { posMeta.defaultBaseUrl },
                                                posStoreId = posStoreId.trim(),
                                                posApiKey = posApiKey.trim(),
                                                allowReadProducts = allowReadProducts,
                                                allowReadCategories = allowReadCategories,
                                                allowReadOffers = allowReadOffers,
                                                whatsappBusinessNumber = whatsappBusinessNumber.trim(),
                                                notificationEmail = notificationEmail.trim(),
                                                paymentMerchantId = paymentMerchantId.trim(),
                                                agentApiToken = agentApiToken.trim(),
                                                capReceiveOrders = capReceiveOrders,
                                                capHandleReturns = capHandleReturns,
                                                capCollectPayments = capCollectPayments,
                                                capResolveComplaints = capResolveComplaints,
                                                capNotifyCustomer = capNotifyCustomer,
                                                planTier = tenant.planTier,
                                                billingCycle = BillingCycle.MONTHLY,
                                                paymentMethod = SubscriptionPaymentMethod.PAYMENT_LINK,
                                                activateImmediately = tenant.isActive,
                                            ),
                                        )
                                        onDismiss()
                                    },
                                    enabled = !isSaving,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("dashboard_setup_save_button"),
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(if (preferArabic) "حفظ الإعدادات" else "Save Settings")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
