package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingCycle
import com.example.data.model.CatalogImportCandidate
import com.example.data.model.CatalogItem
import com.example.data.model.CountrySetting
import com.example.data.model.DuplicateResolution
import com.example.data.model.FinancialDocumentDraft
import com.example.data.model.PlanTierId
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantComplaintReturn
import com.example.data.model.TenantOnboardingPayload
import com.example.data.model.TenantOrderRow
import com.example.data.model.TenantProductDraft
import com.example.data.model.UserSession
import com.example.ui.ProviderDashboardUiState
import com.example.ui.TenantOnboardingUiState
import com.example.ui.theme.LocalMudeefColors

/**
 * Plain charcoal clickable text link (no button borders or hyperlink underline)
 * for joining Mudeef as a partner establishment or opening its active dashboard.
 */
@Composable
fun JoinEstablishmentTextLink(
    preferArabic: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "join_establishment_link",
    customLabel: String? = null,
) {
    val semanticColors = LocalMudeefColors.current
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp)
            .testTag(tag),
    ) {
        Text(
            text = customLabel?.takeIf { it.isNotBlank() }
                ?: if (preferArabic) "الانضمام كمنشأة" else "Join as an Establishment",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = semanticColors.charcoalText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class EstablishmentLaunchMode {
    AUTO,
    DASHBOARD,
    ONBOARDING,
}

/**
 * Opens ProviderDashboardDialog (for active/linked establishments) or ProviderOnboardingDialog
 * across both mobile phones and tablets. On mobile phones (!isTablet), displays a top
 * non-blocking hint suggesting the website for an enhanced follow-up experience.
 */
@Composable
fun JoinEstablishmentFlow(
    isOpen: Boolean,
    isTablet: Boolean,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
    availableCountries: List<CountrySetting> = emptyList(),
    currentUser: UserSession? = null,
    catalog: List<CatalogItem> = emptyList(),
    tenantState: TenantOnboardingUiState = TenantOnboardingUiState(),
    dashboardState: ProviderDashboardUiState = ProviderDashboardUiState(),
    launchMode: EstablishmentLaunchMode = EstablishmentLaunchMode.AUTO,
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
    onRequireAuth: () -> Unit = {},
    onSaveTenantSetup: (TenantOnboardingPayload) -> Unit = {},
    onConfirmPendingSubscriptionPayment: (SubscriptionPaymentMethod, String) -> Unit = { _, _ -> },
    onDismissPendingCheckout: () -> Unit = {},
    onSubmitUpgrade: (PlanTierId, BillingCycle, SubscriptionPaymentMethod, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onSubmitDowngrade: (PlanTierId, BillingCycle) -> Unit = { _, _ -> },
    onClearSubscriptionNotice: () -> Unit = {},
    onRefreshBilling: () -> Unit = {},
    onInspectPosCatalog: (provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit = { _, _, _, _ -> },
    onPublishImportedCatalog: (List<CatalogImportCandidate>, DuplicateResolution) -> Unit = { _, _ -> },
) {
    if (!isOpen) return

    val context = LocalContext.current
    val partnerUrl = remember(activeCountry) { activeCountry.resolvePartnerUrl() }
    var forceEditSetup by remember(isOpen) { mutableStateOf(false) }
    var openedPausedDashboard by remember(isOpen) { mutableStateOf(false) }
    var requestedOnboarding by remember(isOpen, launchMode) {
        mutableStateOf(launchMode == EstablishmentLaunchMode.ONBOARDING)
    }

    LaunchedEffect(isOpen, currentUser?.userId, currentUser?.effectiveProfileId) {
        onLoadExistingTenant()
    }

    LaunchedEffect(tenantState.saveSuccess) {
        if (!tenantState.saveSuccess.isNullOrBlank()) {
            forceEditSetup = false
            requestedOnboarding = false
        }
    }

    val linkedTenant = tenantState.existingTenant
    val activeTenant = linkedTenant?.takeIf {
        it.isActive || it.status.equals("active", ignoreCase = true)
    }
    val dashboardTarget = when {
        forceEditSetup || requestedOnboarding -> null
        openedPausedDashboard && linkedTenant != null -> linkedTenant
        tenantState.pendingSubscriptionCheckout != null -> null
        launchMode == EstablishmentLaunchMode.DASHBOARD -> linkedTenant
        else -> activeTenant
    }
    val showMobileWebsiteHint = !isTablet

    if (dashboardTarget != null) {
        ProviderDashboardDialog(
            tenant = dashboardTarget,
            activeCountry = activeCountry,
            preferArabic = preferArabic,
            currentUser = currentUser,
            catalog = catalog,
            tenantState = tenantState,
            dashboardState = dashboardState,
            showMobileWebsiteHint = showMobileWebsiteHint,
            availableCountries = availableCountries,
            onToggleLanguage = onToggleLanguage,
            onOpenInBrowser = { openInExternalBrowser(context, partnerUrl) },
            onRefreshDashboard = onRefreshDashboard,
            onTestPosConnection = onTestPosConnection,
            onSyncCatalog = onSyncCatalog,
            onAddProductOrOffer = onAddProductOrOffer,
            onToggleProductAvailability = onToggleProductAvailability,
            onUpdateOrderStatus = onUpdateOrderStatus,
            onIssueInvoiceFromOrder = onIssueInvoiceFromOrder,
            onCreateFinancialDocument = onCreateFinancialDocument,
            onClearLastCreatedDoc = onClearLastCreatedDoc,
            onSaveComplaintReturn = onSaveComplaintReturn,
            onClearDashboardMessage = onClearDashboardMessage,
            onSwitchToSetup = { forceEditSetup = true },
            onSaveTenantSetup = onSaveTenantSetup,
            onConfirmPendingSubscriptionPayment = onConfirmPendingSubscriptionPayment,
            onSubmitUpgrade = onSubmitUpgrade,
            onSubmitDowngrade = onSubmitDowngrade,
            onClearSubscriptionNotice = onClearSubscriptionNotice,
            onRefreshBilling = onRefreshBilling,
            onInspectPosCatalog = onInspectPosCatalog,
            onPublishImportedCatalog = onPublishImportedCatalog,
            onDismiss = onDismiss,
        )
    } else {
        ProviderOnboardingDialog(
            activeCountry = activeCountry,
            availableCountries = availableCountries,
            preferArabic = preferArabic,
            currentUser = currentUser,
            tenantState = tenantState,
            showMobileWebsiteHint = showMobileWebsiteHint,
            onToggleLanguage = onToggleLanguage,
            onOpenInBrowser = { openInExternalBrowser(context, partnerUrl) },
            onTestPosConnection = onTestPosConnection,
            onClearPosTestResult = onClearPosTestResult,
            onSubmitOnboarding = onSubmitOnboarding,
            onConfirmPendingPayment = onConfirmPendingSubscriptionPayment,
            onOpenPausedDashboard = {
                onDismissPendingCheckout()
                openedPausedDashboard = true
            },
            onRequireAuth = onRequireAuth,
            onDismiss = {
                if (forceEditSetup && activeTenant != null) {
                    forceEditSetup = false
                } else {
                    onDismiss()
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderMobileWebsiteHintBanner(
    preferArabic: Boolean,
    onOpenWebsite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = semanticColors.syncContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("provider_mobile_website_hint_banner"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.LaptopMac,
                    contentDescription = null,
                    tint = semanticColors.syncActive,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp),
                )
                Text(
                    text = if (preferArabic) {
                        "تصفح هذه الصفحة عبر الموقع يمنحك تجربة محسّنة وأوسع للمتابعة — ويمكنك المواصلة هنا على الموبايل إذا رغبت."
                    } else {
                        "Using the website provides an enhanced, wider experience for follow-up — or you can continue right here on mobile."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("provider_mobile_website_hint_text"),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onOpenWebsite,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("provider_mobile_website_open_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (preferArabic) "فتح في الموقع" else "Open Website")
                }
            }
        }
    }
}

private fun openInExternalBrowser(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        context.startActivity(intent)
    }
}
