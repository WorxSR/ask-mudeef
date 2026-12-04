package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.CatalogItem
import com.example.data.model.CountrySetting
import com.example.data.model.FinancialDocumentDraft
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

/**
 * Branches behavior based on form factor:
 * - Mobile phones: advises switching to browser & desktop computer due to extensive form fields.
 * - Tablets: opens ProviderDashboardDialog when the establishment is active, or ProviderOnboardingDialog otherwise.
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
) {
    if (!isOpen) return

    val context = LocalContext.current
    val partnerUrl = remember(activeCountry) { activeCountry.resolvePartnerUrl() }
    var forceEditSetup by remember(isOpen) { mutableStateOf(false) }

    LaunchedEffect(tenantState.saveSuccess) {
        if (!tenantState.saveSuccess.isNullOrBlank()) {
            forceEditSetup = false
        }
    }

    if (isTablet) {
        LaunchedEffect(isOpen, currentUser?.userId) {
            onLoadExistingTenant()
        }
        val activeTenant = tenantState.existingTenant?.takeIf {
            it.status.equals("active", ignoreCase = true)
        }
        if (activeTenant != null && !forceEditSetup) {
            ProviderDashboardDialog(
                tenant = activeTenant,
                activeCountry = activeCountry,
                preferArabic = preferArabic,
                currentUser = currentUser,
                catalog = catalog,
                tenantState = tenantState,
                dashboardState = dashboardState,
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
                onDismiss = onDismiss,
            )
        } else {
            ProviderOnboardingDialog(
                activeCountry = activeCountry,
                availableCountries = availableCountries,
                preferArabic = preferArabic,
                currentUser = currentUser,
                tenantState = tenantState,
                onToggleLanguage = onToggleLanguage,
                onOpenInBrowser = { openInExternalBrowser(context, partnerUrl) },
                onTestPosConnection = onTestPosConnection,
                onClearPosTestResult = onClearPosTestResult,
                onSubmitOnboarding = onSubmitOnboarding,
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
    } else {
        MobileEstablishmentNoticeDialog(
            partnerUrl = partnerUrl,
            preferArabic = preferArabic,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun MobileEstablishmentNoticeDialog(
    partnerUrl: String,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val semanticColors = LocalMudeefColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("establishment_mobile_notice_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Outlined.Storefront,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = if (preferArabic) "التسجيل كمنشأة" else "Join as an Establishment",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("establishment_mobile_notice_title"),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (preferArabic) {
                        "نظراً لكثرة المدخلات والبيانات المطلوبة، يرجى التحوّل إلى المتصفح وتسجيل الدخول لإتمام التسجيل كمنشأة."
                    } else {
                        "Because establishment registration includes many required fields, please switch to your browser and sign in to register as an establishment."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("establishment_mobile_notice_body"),
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = semanticColors.syncContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LaptopMac,
                            contentDescription = null,
                            tint = semanticColors.syncActive,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = if (preferArabic) {
                                "يُوصى بالدخول عبر جهاز الكمبيوتر لتجربة أفضل وأسرع أثناء تعبئة البيانات."
                            } else {
                                "Using a desktop or laptop computer is recommended for a better registration experience."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("establishment_mobile_desktop_tip"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    openInExternalBrowser(context, partnerUrl)
                    onDismiss()
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("establishment_mobile_open_browser_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (preferArabic) "الانتقال إلى المتصفح" else "Switch to Browser")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("establishment_mobile_close_button"),
            ) {
                Text(if (preferArabic) "إغلاق" else "Close")
            }
        },
    )
}

private fun openInExternalBrowser(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        context.startActivity(intent)
    }
}
