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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddBusiness
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingCycle
import com.example.data.model.CatalogItem
import com.example.data.model.CountrySetting
import com.example.data.model.FinancialDocumentDraft
import com.example.data.model.LegalDocumentType
import com.example.data.model.PlanTierId
import com.example.data.model.SavedAddress
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantComplaintReturn
import com.example.data.model.TenantOnboardingPayload
import com.example.data.model.TenantOrderRow
import com.example.data.model.TenantProductDraft
import com.example.data.model.UserSession
import com.example.ui.ProviderDashboardUiState
import com.example.ui.TenantOnboardingUiState
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.theme.MudeefResponsive

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountSheet(
    user: UserSession,
    savedAddresses: List<SavedAddress>,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
    onUpdateContact: (fullName: String, phone: String) -> Unit,
    onAddAddress: (label: String, area: String, block: String, street: String, house: String, phone: String) -> Unit,
    onSelectAddress: (String) -> Unit,
    onDeleteAddress: (String) -> Unit,
    onSignOut: () -> Unit,
    activeCountry: CountrySetting = CountrySetting.kuwaitDefault(),
    isTabletOverride: Boolean? = null,
    availableCountries: List<CountrySetting> = emptyList(),
    catalog: List<CatalogItem> = emptyList(),
    tenantState: TenantOnboardingUiState = TenantOnboardingUiState(),
    dashboardState: ProviderDashboardUiState = ProviderDashboardUiState(),
    onToggleLanguage: () -> Unit = {},
    onLoadExistingTenant: () -> Unit = {},
    onRefreshDashboard: () -> Unit = {},
    onTestPosConnection: (provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit = { _, _, _, _ -> },
    onClearPosTestResult: () -> Unit = {},
    onSubmitOnboarding: (TenantOnboardingPayload) -> Unit = {},
    onSyncCatalog: () -> Unit = {},
    onAddProductOrOffer: (TenantProductDraft) -> Unit = {},
    onToggleProductAvailability: (CatalogItem, Boolean) -> Unit = { _, _ -> },
    onUpdateOrderStatus: (String, String) -> Unit = { _, _ -> },
    onIssueInvoiceFromOrder: (TenantOrderRow, Boolean) -> Unit = { _, _ -> },
    onCreateFinancialDocument: (FinancialDocumentDraft, Boolean) -> Unit = { _, _ -> },
    onClearLastCreatedDoc: () -> Unit = {},
    onSaveComplaintReturn: (TenantComplaintReturn, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onClearDashboardMessage: () -> Unit = {},
    onRequireAuthForEstablishment: () -> Unit = {},
    onSaveTenantSetup: (TenantOnboardingPayload) -> Unit = {},
    onConfirmPendingSubscriptionPayment: (SubscriptionPaymentMethod, String) -> Unit = { _, _ -> },
    onDismissPendingCheckout: () -> Unit = {},
    onSubmitUpgrade: (PlanTierId, BillingCycle, SubscriptionPaymentMethod, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onSubmitDowngrade: (PlanTierId, BillingCycle) -> Unit = { _, _ -> },
    onClearSubscriptionNotice: () -> Unit = {},
    onRefreshBilling: () -> Unit = {},
) {
    val semanticColors = LocalMudeefColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editName by remember(user.fullName) { mutableStateOf(user.fullName) }
    var editPhone by remember(user.phone) { mutableStateOf(user.phone) }
    var contactSavedNotice by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }
    var showJoinEstablishment by remember { mutableStateOf(false) }
    var establishmentLaunchMode by remember { mutableStateOf(EstablishmentLaunchMode.AUTO) }
    var isTabletWorkspace by remember(isTabletOverride) { mutableStateOf(isTabletOverride ?: false) }

    var showNewAddressForm by remember { mutableStateOf(false) }
    var newLabel by remember { mutableStateOf("") }
    var newArea by remember { mutableStateOf("") }
    var newBlock by remember { mutableStateOf("") }
    var newStreet by remember { mutableStateOf("") }
    var newHouse by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isVeryNarrow = maxWidth < 360.dp
            val isCompactFields = maxWidth < 440.dp
            isTabletWorkspace = isTabletOverride ?: MudeefResponsive.metrics(maxWidth, maxHeight).isTablet

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = if (isVeryNarrow) 14.dp else 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    UserAvatarBadge(
                        user = user,
                        size = 42.dp,
                        tint = semanticColors.syncActive,
                    )
                    Column {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = user.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (user.isServiceProvider) {
                            semanticColors.syncContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = if (user.isServiceProvider) {
                            BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.45f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .semantics(mergeDescendants = true) {}
                            .testTag("account_role_badge"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            if (user.isServiceProvider) {
                                Icon(
                                    imageVector = Icons.Outlined.Storefront,
                                    contentDescription = null,
                                    tint = semanticColors.syncActive,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = user.roleLabel(preferArabic),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (user.isServiceProvider) {
                                    semanticColors.syncActive
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = semanticColors.syncContainer,
                    ) {
                        Text(
                            text = if (user.provider == "google") "Google" else "Email",
                            style = MaterialTheme.typography.labelSmall,
                            color = semanticColors.syncActive,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = semanticColors.hairline)

            if (user.isServiceProvider) {
                ProviderStoreProfileSection(
                    preferArabic = preferArabic,
                    activeCountry = activeCountry,
                    tenantState = tenantState,
                    onOpenStoreDashboard = {
                        establishmentLaunchMode = EstablishmentLaunchMode.DASHBOARD
                        showJoinEstablishment = true
                    },
                    onCreateEstablishment = {
                        establishmentLaunchMode = EstablishmentLaunchMode.ONBOARDING
                        showJoinEstablishment = true
                    },
                )
                HorizontalDivider(color = semanticColors.hairline)
            }

            Text(
                text = if (preferArabic) "بيانات الاتصال المسجلة" else "Saved Contact Info",
                style = MaterialTheme.typography.titleSmall,
            )

            val nameField: @Composable (Modifier) -> Unit = { fieldModifier ->
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it; contactSavedNotice = false },
                    label = { Text(if (preferArabic) "الاسم" else "Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        hintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar"),
                    ),
                    modifier = fieldModifier,
                )
            }
            val phoneField: @Composable (Modifier) -> Unit = { fieldModifier ->
                OutlinedTextField(
                    value = editPhone,
                    onValueChange = { editPhone = it; contactSavedNotice = false },
                    label = { Text(if (preferArabic) "الهاتف" else "Phone") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = fieldModifier,
                )
            }
            if (isVeryNarrow) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    nameField(Modifier.fillMaxWidth())
                    phoneField(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    nameField(Modifier.weight(1f))
                    phoneField(Modifier.weight(1f))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (contactSavedNotice) {
                    Text(
                        text = if (preferArabic) "تم حفظ بيانات الاتصال ✅" else "Contact info updated ✅",
                        style = MaterialTheme.typography.labelSmall,
                        color = semanticColors.syncActive,
                    )
                } else {
                    Spacer(modifier = Modifier.width(4.dp))
                }
                OutlinedButton(
                    onClick = {
                        onUpdateContact(editName, editPhone)
                        contactSavedNotice = true
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(42.dp),
                ) {
                    Text(if (preferArabic) "حفظ البيانات" else "Save Contact")
                }
            }

            HorizontalDivider(color = semanticColors.hairline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (preferArabic) "العناوين المسجلة (${savedAddresses.size})" else "Saved Addresses (${savedAddresses.size})",
                    style = MaterialTheme.typography.titleSmall,
                )
                OutlinedButton(
                    onClick = { showNewAddressForm = !showNewAddressForm },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(Icons.Outlined.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (preferArabic) "إضافة عنوان آخر" else "Add Address")
                }
            }

            if (showNewAddressForm) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, semanticColors.hairline),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val textHintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newLabel,
                                onValueChange = { newLabel = it },
                                placeholder = { Text(if (preferArabic) "التسمية (المنزل)" else "Label (Home)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = newArea,
                                onValueChange = { newArea = it },
                                placeholder = { Text(if (preferArabic) "المنطقة *" else "Area *") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        val blockField: @Composable (Modifier) -> Unit = { fieldModifier ->
                            OutlinedTextField(
                                value = newBlock,
                                onValueChange = { newBlock = it },
                                placeholder = { Text(if (preferArabic) "القطعة" else "Block") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                modifier = fieldModifier,
                            )
                        }
                        val streetField: @Composable (Modifier) -> Unit = { fieldModifier ->
                            OutlinedTextField(
                                value = newStreet,
                                onValueChange = { newStreet = it },
                                placeholder = { Text(if (preferArabic) "الشارع" else "Street") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                modifier = fieldModifier,
                            )
                        }
                        val houseField: @Composable (Modifier) -> Unit = { fieldModifier ->
                            OutlinedTextField(
                                value = newHouse,
                                onValueChange = { newHouse = it },
                                placeholder = { Text(if (preferArabic) "المبنى" else "House") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(hintLocales = textHintLocales),
                                modifier = fieldModifier,
                            )
                        }
                        if (isCompactFields) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                blockField(Modifier.weight(1f))
                                streetField(Modifier.weight(1f))
                            }
                            houseField(Modifier.fillMaxWidth())
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                blockField(Modifier.weight(1f))
                                streetField(Modifier.weight(1f))
                                houseField(Modifier.weight(1f))
                            }
                        }
                        Button(
                            onClick = {
                                if (newArea.isNotBlank()) {
                                    onAddAddress(newLabel, newArea, newBlock, newStreet, newHouse, editPhone)
                                    newLabel = ""; newArea = ""; newBlock = ""; newStreet = ""; newHouse = ""
                                    showNewAddressForm = false
                                }
                            },
                            enabled = newArea.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text(if (preferArabic) "حفظ العنوان" else "Save Address")
                        }
                    }
                }
            }

            if (savedAddresses.isEmpty()) {
                Text(
                    text = if (preferArabic) "لا توجد عناوين محفوظة بعد." else "No saved addresses yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    savedAddresses.forEach { addr ->
                        Surface(
                            onClick = { onSelectAddress(addr.id) },
                            shape = MaterialTheme.shapes.small,
                            color = if (addr.isDefault) semanticColors.syncContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                1.dp,
                                if (addr.isDefault) semanticColors.syncActive else semanticColors.hairline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (addr.isDefault) Icons.Outlined.CheckCircle else Icons.Outlined.LocationOn,
                                        contentDescription = null,
                                        tint = if (addr.isDefault) semanticColors.syncActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column {
                                        Text(
                                            text = addr.label.ifBlank { addr.area },
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = addr.summary(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteAddress(addr.id) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = if (preferArabic) "حذف العنوان" else "Delete address",
                                        tint = semanticColors.priorityHigh,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("account_signout_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                    contentDescription = null,
                    tint = semanticColors.priorityHigh,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (preferArabic) "تسجيل الخروج" else "Sign Out",
                    color = semanticColors.priorityHigh,
                )
            }

            HorizontalDivider(color = semanticColors.hairline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_legal_footer"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (preferArabic) {
                        "${activeCountry.flagEmoji} السياسات المعتمدة لدولة ${activeCountry.displayName(true)}"
                    } else {
                        "${activeCountry.flagEmoji} Policies for ${activeCountry.displayName(false)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = semanticColors.charcoalText,
                )
                LegalPolicyTextLinks(
                    preferArabic = preferArabic,
                    onSelect = { activeLegalDoc = it },
                    termsTag = "account_link_terms",
                    refundTag = "account_link_refund",
                    privacyTag = "account_link_privacy",
                )
                val linkedTenant = tenantState.existingTenant
                val establishmentLinkLabel = when {
                    linkedTenant != null -> if (preferArabic) {
                        "لوحة تحكم المنشأة (${linkedTenant.businessName}) ✓"
                    } else {
                        "Merchant Console (${linkedTenant.businessName}) ✓"
                    }
                    user.isServiceProvider -> if (preferArabic) "إنشاء منشأة" else "Create Establishment"
                    else -> null
                }
                JoinEstablishmentTextLink(
                    preferArabic = preferArabic,
                    onClick = {
                        establishmentLaunchMode = when {
                            user.isServiceProvider && linkedTenant != null -> EstablishmentLaunchMode.DASHBOARD
                            user.isServiceProvider && linkedTenant == null -> EstablishmentLaunchMode.ONBOARDING
                            else -> EstablishmentLaunchMode.AUTO
                        }
                        showJoinEstablishment = true
                    },
                    tag = "account_link_join_establishment",
                    customLabel = establishmentLinkLabel,
                )
            }
        }
        }
    }

    activeLegalDoc?.let { docType ->
        LegalPolicySheet(
            initialType = docType,
            activeCountry = activeCountry,
            preferArabic = preferArabic,
            onDismiss = { activeLegalDoc = null },
        )
    }

    JoinEstablishmentFlow(
        isOpen = showJoinEstablishment,
        isTablet = isTabletWorkspace,
        activeCountry = activeCountry,
        preferArabic = preferArabic,
        onDismiss = { showJoinEstablishment = false },
        availableCountries = availableCountries,
        currentUser = user,
        catalog = catalog,
        tenantState = tenantState,
        dashboardState = dashboardState,
        launchMode = establishmentLaunchMode,
        onToggleLanguage = onToggleLanguage,
        onLoadExistingTenant = onLoadExistingTenant,
        onRefreshDashboard = onRefreshDashboard,
        onTestPosConnection = onTestPosConnection,
        onClearPosTestResult = onClearPosTestResult,
        onSubmitOnboarding = onSubmitOnboarding,
        onSyncCatalog = onSyncCatalog,
        onAddProductOrOffer = onAddProductOrOffer,
        onToggleProductAvailability = onToggleProductAvailability,
        onUpdateOrderStatus = onUpdateOrderStatus,
        onIssueInvoiceFromOrder = onIssueInvoiceFromOrder,
        onCreateFinancialDocument = onCreateFinancialDocument,
        onClearLastCreatedDoc = onClearLastCreatedDoc,
        onSaveComplaintReturn = onSaveComplaintReturn,
        onClearDashboardMessage = onClearDashboardMessage,
        onRequireAuth = onRequireAuthForEstablishment,
        onSaveTenantSetup = onSaveTenantSetup,
        onConfirmPendingSubscriptionPayment = onConfirmPendingSubscriptionPayment,
        onDismissPendingCheckout = onDismissPendingCheckout,
        onSubmitUpgrade = onSubmitUpgrade,
        onSubmitDowngrade = onSubmitDowngrade,
        onClearSubscriptionNotice = onClearSubscriptionNotice,
        onRefreshBilling = onRefreshBilling,
    )
}

@Composable
private fun ProviderStoreProfileSection(
    preferArabic: Boolean,
    activeCountry: CountrySetting,
    tenantState: TenantOnboardingUiState,
    onOpenStoreDashboard: () -> Unit,
    onCreateEstablishment: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val linkedStore = tenantState.existingTenant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_profile_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (preferArabic) "منشأتي والمتجر المرتبط" else "My Linked Store",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )

        when {
            tenantState.isLoadingTenant && linkedStore == null -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("provider_store_loading_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = semanticColors.syncActive,
                        )
                        Text(
                            text = if (preferArabic) {
                                "جاري التحقق من المتجر المرتبط بحسابك..."
                            } else {
                                "Checking your linked store..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            linkedStore != null -> {
                val storeTitle = linkedStore.businessName.ifBlank {
                    if (preferArabic) "المتجر المرتبط" else "Linked Store"
                }
                val isActive = linkedStore.isActive && !linkedStore.status.equals("pending_payment", ignoreCase = true)
                val subtitle = buildString {
                    append(activeCountry.flagEmoji)
                    append(" ")
                    append(linkedStore.businessType.label(preferArabic))
                    if (linkedStore.storeArea.isNotBlank()) {
                        append(" · ")
                        append(linkedStore.storeArea)
                    }
                }

                Surface(
                    onClick = onOpenStoreDashboard,
                    shape = RoundedCornerShape(16.dp),
                    color = semanticColors.syncContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.5.dp, semanticColors.syncActive.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .testTag("provider_linked_store_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = semanticColors.syncActive.copy(alpha = 0.14f),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Storefront,
                                    contentDescription = storeTitle,
                                    tint = semanticColors.syncActive,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = storeTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .testTag("provider_linked_store_name"),
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isActive) {
                                        semanticColors.syncContainer
                                    } else {
                                        semanticColors.priorityMediumContainer
                                    },
                                ) {
                                    Text(
                                        text = if (isActive) {
                                            if (preferArabic) "نشط" else "Active"
                                        } else {
                                            linkedStore.status
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isActive) {
                                            semanticColors.syncActive
                                        } else {
                                            semanticColors.priorityMedium
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (preferArabic) {
                                    "اضغط لفتح لوحة التحكم الخاصة بالمتجر"
                                } else {
                                    "Tap to open the Store Control Panel"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = semanticColors.syncActive,
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = if (preferArabic) "فتح لوحة التحكم" else "Open Store Dashboard",
                            tint = semanticColors.syncActive,
                        )
                    }
                }
            }

            else -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("provider_no_store_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddBusiness,
                                contentDescription = null,
                                tint = semanticColors.syncActive,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = if (preferArabic) {
                                    "لا يوجد متجر مرتبط بحسابك حالياً. أنشئ منشأتك للبدء بإدارة المنتجات والطلبات."
                                } else {
                                    "No store is linked to your account yet. Create your establishment to manage products and orders."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Button(
                            onClick = onCreateEstablishment,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("provider_create_establishment_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddBusiness,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (preferArabic) "إنشاء منشأة" else "Create Establishment",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}
