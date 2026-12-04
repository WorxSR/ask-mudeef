package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.model.BusinessType
import com.example.data.model.CountrySetting
import com.example.data.model.NationalIdRules
import com.example.data.model.PosProviderCatalog
import com.example.data.model.TenantOnboardingPayload
import com.example.data.model.UserSession
import com.example.ui.TenantOnboardingUiState
import com.example.ui.theme.LocalMudeefColors
import java.net.URI

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderOnboardingDialog(
    activeCountry: CountrySetting,
    availableCountries: List<CountrySetting>,
    preferArabic: Boolean,
    currentUser: UserSession?,
    tenantState: TenantOnboardingUiState,
    onToggleLanguage: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onTestPosConnection: (provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit,
    onClearPosTestResult: () -> Unit,
    onSubmitOnboarding: (TenantOnboardingPayload) -> Unit,
    onRequireAuth: () -> Unit,
    onDismiss: () -> Unit,
    showMobileWebsiteHint: Boolean = false,
) {
    BackHandler(enabled = true) { onDismiss() }

    val semanticColors = LocalMudeefColors.current
    val existing = tenantState.existingTenant
    val countriesList = remember(availableCountries, activeCountry) {
        availableCountries.ifEmpty { listOf(activeCountry) }
    }

    var countryCode by remember(existing?.id, activeCountry.countryCode) {
        mutableStateOf(existing?.countryCode ?: activeCountry.countryCode)
    }
    val selectedCountry = remember(countriesList, countryCode, activeCountry) {
        countriesList.firstOrNull { it.countryCode.equals(countryCode, ignoreCase = true) } ?: activeCountry
    }
    val idRule = remember(selectedCountry) {
        NationalIdRules.getRuleForCountry(selectedCountry)
    }

    var businessType by remember(existing?.id) {
        mutableStateOf(existing?.businessType ?: BusinessType.RESTAURANT)
    }
    var businessName by remember(existing?.id) {
        mutableStateOf(existing?.businessName.orEmpty())
    }
    var managerName by remember(existing?.id, currentUser?.fullName) {
        mutableStateOf(existing?.managerName?.ifBlank { currentUser?.fullName.orEmpty() } ?: currentUser?.fullName.orEmpty())
    }
    var managerCivilId by remember(existing?.id) {
        mutableStateOf(
            existing?.managerCivilId?.takeIf { !it.contains("•") }.orEmpty(),
        )
    }
    var commercialRegistration by remember(existing?.id) {
        mutableStateOf(existing?.commercialRegistration.orEmpty())
    }

    var posProvider by remember(existing?.id) {
        mutableStateOf(existing?.posProvider?.ifBlank { "Foodics" } ?: "Foodics")
    }
    val posMeta = remember(posProvider) { PosProviderCatalog.getMeta(posProvider) }
    var posEndpointUrl by remember(existing?.id) {
        mutableStateOf(
            existing?.posEndpointUrl?.ifBlank { posMeta.defaultBaseUrl } ?: posMeta.defaultBaseUrl,
        )
    }
    var posStoreId by remember(existing?.id) {
        mutableStateOf(existing?.posStoreId.orEmpty())
    }
    var posApiKey by remember { mutableStateOf("") }

    var allowReadProducts by remember(existing?.id) { mutableStateOf(existing?.allowReadProducts ?: true) }
    var allowReadCategories by remember(existing?.id) { mutableStateOf(existing?.allowReadCategories ?: true) }
    var allowReadOffers by remember(existing?.id) { mutableStateOf(existing?.allowReadOffers ?: true) }

    var whatsappBusinessNumber by remember(existing?.id, currentUser?.phone) {
        mutableStateOf(existing?.whatsappBusinessNumber?.ifBlank { currentUser?.phone.orEmpty() } ?: currentUser?.phone.orEmpty())
    }
    var notificationEmail by remember(existing?.id, currentUser?.email) {
        mutableStateOf(existing?.notificationEmail?.ifBlank { currentUser?.email.orEmpty() } ?: currentUser?.email.orEmpty())
    }
    var paymentMerchantId by remember(existing?.id) { mutableStateOf(existing?.paymentMerchantId.orEmpty()) }
    var agentApiToken by remember { mutableStateOf("") }

    var capReceiveOrders by remember(existing?.id) { mutableStateOf(existing?.capReceiveOrders ?: true) }
    var capHandleReturns by remember(existing?.id) { mutableStateOf(existing?.capHandleReturns ?: true) }
    var capCollectPayments by remember(existing?.id) { mutableStateOf(existing?.capCollectPayments ?: true) }
    var capResolveComplaints by remember(existing?.id) { mutableStateOf(existing?.capResolveComplaints ?: true) }
    var capNotifyCustomer by remember(existing?.id) { mutableStateOf(existing?.capNotifyCustomer ?: true) }

    var localError by remember { mutableStateOf<String?>(null) }

    // Clear stale local validation error when country/existing tenant changes
    LaunchedEffect(existing?.id) { localError = null }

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
                        .widthIn(max = 1040.dp)
                        .fillMaxSize()
                        .testTag("establishment_tablet_page_dialog"),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Header toolbar
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = if (isCompact) 8.dp else 16.dp, vertical = 10.dp),
                                ) {
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("establishment_tablet_back_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = if (preferArabic) "رجوع" else "Back",
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (preferArabic) {
                                                "الانضمام كمنشأة · ${selectedCountry.flagEmoji} ${selectedCountry.displayName(true)}"
                                            } else {
                                                "Provider Onboarding · ${selectedCountry.flagEmoji} ${selectedCountry.displayName(false)}"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("establishment_tablet_page_title"),
                                        )
                                        Text(
                                            text = if (preferArabic) {
                                                "ربط المنشأة ونظام نقاط البيع والوكيل الذكي"
                                            } else {
                                                "Connect your legal entity, POS catalog, and AI agent"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!isCompact) {
                                        OutlinedButton(
                                            onClick = onToggleLanguage,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("establishment_tablet_language_button"),
                                        ) {
                                            Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "English" else "العربية")
                                        }
                                        OutlinedButton(
                                            onClick = onOpenInBrowser,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("establishment_tablet_open_browser_button"),
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "المتصفح" else "Browser")
                                        }
                                    }
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("establishment_tablet_close_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = if (preferArabic) "إغلاق" else "Close",
                                        )
                                    }
                                }

                                if (isCompact) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                                    ) {
                                        OutlinedButton(
                                            onClick = onToggleLanguage,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("establishment_tablet_language_button"),
                                        ) {
                                            Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "English" else "العربية")
                                        }
                                        OutlinedButton(
                                            onClick = onOpenInBrowser,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("establishment_tablet_open_browser_button"),
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "المتصفح" else "Browser")
                                        }
                                    }
                                }
                            }
                        }

                        if (tenantState.isLoadingTenant) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            HorizontalDivider(color = semanticColors.hairline)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .imePadding()
                                .padding(horizontal = if (isCompact) 14.dp else 24.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (showMobileWebsiteHint) {
                                ProviderMobileWebsiteHintBanner(
                                    preferArabic = preferArabic,
                                    onOpenWebsite = onOpenInBrowser,
                                )
                            }

                            if (currentUser == null) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = semanticColors.priorityMediumContainer.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, semanticColors.priorityMedium.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("provider_auth_required_banner"),
                                ) {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = if (preferArabic) {
                                                "سجّل الدخول بحسابك أولاً لحفظ ملف المنشأة وربط نقاط البيع."
                                            } else {
                                                "Sign in first to save your establishment profile and POS setup."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Button(
                                            onClick = {
                                                onDismiss()
                                                onRequireAuth()
                                            },
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("provider_signin_cta"),
                                        ) {
                                            Text(if (preferArabic) "تسجيل الدخول" else "Sign In")
                                        }
                                    }
                                }
                            }

                        val activeError = localError ?: tenantState.saveError
                        if (!activeError.isNullOrBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = semanticColors.priorityHighContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("provider_error_banner"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(14.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = semanticColors.priorityHigh,
                                    )
                                    Text(
                                        text = activeError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semanticColors.priorityHigh,
                                    )
                                }
                            }
                        }

                        if (!tenantState.saveSuccess.isNullOrBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = semanticColors.syncContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("provider_success_banner"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(14.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = semanticColors.syncActive,
                                    )
                                    Text(
                                        text = tenantState.saveSuccess,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semanticColors.syncActive,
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
                            existingTenant = existing,
                            onSelectCountry = { countryCode = it; localError = null },
                            onSelectBusinessType = { businessType = it; localError = null },
                            onBusinessNameChange = { businessName = it; localError = null },
                            onManagerNameChange = { managerName = it; localError = null },
                            onManagerCivilIdChange = { managerCivilId = it; localError = null },
                            onCommercialRegChange = { commercialRegistration = it; localError = null },
                        )

                        ProviderPosSection(
                            preferArabic = preferArabic,
                            posProvider = posProvider,
                            posMeta = posMeta,
                            posStoreId = posStoreId,
                            posEndpointUrl = posEndpointUrl,
                            posApiKey = posApiKey,
                            existingTenant = existing,
                            isTestingPos = tenantState.isTestingPos,
                            posTestResult = tenantState.posTestResult,
                            allowReadProducts = allowReadProducts,
                            allowReadCategories = allowReadCategories,
                            allowReadOffers = allowReadOffers,
                            onPosProviderChange = { next ->
                                val prevDefault = PosProviderCatalog.getMeta(posProvider).defaultBaseUrl
                                val nextDefault = PosProviderCatalog.getMeta(next).defaultBaseUrl
                                posProvider = next
                                onClearPosTestResult()
                                if (posEndpointUrl.isBlank() || posEndpointUrl.trim() == prevDefault) {
                                    posEndpointUrl = nextDefault
                                }
                                localError = null
                            },
                            onPosStoreIdChange = { posStoreId = it },
                            onPosEndpointChange = { posEndpointUrl = it; localError = null },
                            onPosApiKeyChange = { posApiKey = it },
                            onTestPosClick = {
                                onTestPosConnection(posProvider, posEndpointUrl, posStoreId, posApiKey)
                            },
                            onAllowProductsChange = { allowReadProducts = it },
                            onAllowCategoriesChange = { allowReadCategories = it },
                            onAllowOffersChange = { allowReadOffers = it },
                        )

                        ProviderAgentSection(
                            preferArabic = preferArabic,
                            selectedCountry = selectedCountry,
                            whatsappBusinessNumber = whatsappBusinessNumber,
                            notificationEmail = notificationEmail,
                            paymentMerchantId = paymentMerchantId,
                            agentApiToken = agentApiToken,
                            existingTenant = existing,
                            capReceiveOrders = capReceiveOrders,
                            capHandleReturns = capHandleReturns,
                            capCollectPayments = capCollectPayments,
                            capResolveComplaints = capResolveComplaints,
                            capNotifyCustomer = capNotifyCustomer,
                            onWhatsappChange = { whatsappBusinessNumber = it; localError = null },
                            onEmailChange = { notificationEmail = it; localError = null },
                            onMerchantIdChange = { paymentMerchantId = it },
                            onAgentTokenChange = { agentApiToken = it },
                            onCapReceiveOrdersChange = { capReceiveOrders = it; localError = null },
                            onCapHandleReturnsChange = { capHandleReturns = it; localError = null },
                            onCapCollectPaymentsChange = { capCollectPayments = it; localError = null },
                            onCapResolveComplaintsChange = { capResolveComplaints = it; localError = null },
                            onCapNotifyCustomerChange = { capNotifyCustomer = it; localError = null },
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("provider_cancel_button"),
                            ) {
                                Text(if (preferArabic) "رجوع" else "Back")
                            }

                            Button(
                                onClick = {
                                    localError = null
                                    if (businessName.trim().length < 2) {
                                        localError = if (preferArabic) "يرجى إدخال الاسم التجاري للمنشأة." else "Please enter the business name."
                                        return@Button
                                    }
                                    if (managerName.trim().length < 2) {
                                        localError = if (preferArabic) "يرجى إدخال اسم المدير أو المفوض." else "Please enter the manager's full name."
                                        return@Button
                                    }
                                    val cleanId = NationalIdRules.cleanId(managerCivilId)
                                    val keepingExistingId = !existing?.managerCivilId.isNullOrBlank() && managerCivilId.isBlank()
                                    if (!keepingExistingId && !NationalIdRules.validateNationalId(managerCivilId, selectedCountry)) {
                                        localError = "${idRule.fieldLabel(preferArabic)}: ${idRule.hint(preferArabic)}"
                                        return@Button
                                    }
                                    if (commercialRegistration.trim().length < 3) {
                                        localError = if (preferArabic) "يرجى إدخال رقم السجل التجاري." else "Please enter a valid commercial registration number."
                                        return@Button
                                    }
                                    val validPosUrl = runCatching {
                                        val u = URI(posEndpointUrl.trim())
                                        (u.scheme.equals("https", true) || u.scheme.equals("http", true)) && !u.host.isNullOrBlank()
                                    }.getOrDefault(false)
                                    if (!validPosUrl) {
                                        localError = if (preferArabic) "يرجى إدخال رابط API صحيح لنقطة البيع." else "Please enter a valid http/https POS endpoint URL."
                                        return@Button
                                    }
                                    val cleanWa = whatsappBusinessNumber.filter { it.isDigit() }
                                    if (cleanWa.length < 8) {
                                        localError = if (preferArabic) "يرجى إدخال رقم واتساب أعمال صحيح." else "Please enter a valid WhatsApp Business number."
                                        return@Button
                                    }
                                    if (!Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(notificationEmail.trim())) {
                                        localError = if (preferArabic) "يرجى إدخال بريد إلكتروني صحيح لإشعارات الطلبات." else "Please enter a valid notification email address."
                                        return@Button
                                    }
                                    if (!capReceiveOrders && !capHandleReturns && !capCollectPayments && !capResolveComplaints && !capNotifyCustomer) {
                                        localError = if (preferArabic) "اختر صلاحية واحدة على الأقل للوكيل الذكي." else "Select at least one AI agent capability."
                                        return@Button
                                    }

                                    onSubmitOnboarding(
                                        TenantOnboardingPayload(
                                            countryCode = countryCode,
                                            businessType = businessType,
                                            businessName = businessName.trim(),
                                            managerName = managerName.trim(),
                                            managerCivilId = if (keepingExistingId) "" else cleanId,
                                            commercialRegistration = commercialRegistration.trim(),
                                            posProvider = posProvider,
                                            posEndpointUrl = posEndpointUrl.trim(),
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
                                        ),
                                    )
                                },
                                enabled = !tenantState.isSavingTenant,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("provider_submit_button"),
                            ) {
                                if (tenantState.isSavingTenant) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (preferArabic) "جاري الحفظ والربط..." else "Saving setup...")
                                } else {
                                    Text(if (preferArabic) "حفظ وربط المنشأة" else "Save & Connect Establishment")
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
