package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CountrySetting
import com.example.data.model.LegalDocumentType
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantOnboardingPayload
import com.example.ui.TenantOnboardingUiState
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.theme.MudeefResponsive

@Composable
fun AuthScreen(
    preferArabic: Boolean,
    isLoading: Boolean,
    pendingCheckout: Boolean,
    errorMessage: String?,
    noticeMessage: String?,
    onBack: () -> Unit,
    onSignInEmail: (email: String, password: String) -> Unit,
    onSignUpEmail: (fullName: String, phone: String, email: String, password: String) -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoogleBrowserSignIn: () -> Unit = onGoogleSignIn,
    onClearMessages: () -> Unit,
    activeCountry: CountrySetting = CountrySetting.kuwaitDefault(),
    isTabletOverride: Boolean? = null,
    availableCountries: List<CountrySetting> = emptyList(),
    tenantState: TenantOnboardingUiState = TenantOnboardingUiState(),
    onToggleLanguage: () -> Unit = {},
    onLoadExistingTenant: () -> Unit = {},
    onTestPosConnection: (provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit = { _, _, _, _ -> },
    onClearPosTestResult: () -> Unit = {},
    onSubmitOnboarding: (TenantOnboardingPayload) -> Unit = {},
    onConfirmPendingSubscriptionPayment: (SubscriptionPaymentMethod, String) -> Unit = { _, _ -> },
    onDismissPendingCheckout: () -> Unit = {},
) {
    BackHandler(enabled = true) { onBack() }

    val semanticColors = LocalMudeefColors.current
    var isRegisterMode by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }
    var showJoinEstablishment by remember { mutableStateOf(false) }
    var isTabletWorkspace by remember(isTabletOverride) { mutableStateOf(isTabletOverride ?: false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val layoutMetrics = MudeefResponsive.metrics(maxWidth, maxHeight)
        isTabletWorkspace = isTabletOverride ?: layoutMetrics.isTablet

        Column(
            modifier = Modifier
                .widthIn(max = layoutMetrics.authMaxWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = layoutMetrics.horizontalPadding,
                    vertical = if (layoutMetrics.isTabletOrLandscape) 24.dp else 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("auth_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (preferArabic) "رجوع" else "Back",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (preferArabic) "حساب مُضيف" else "Mudeef Account",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (pendingCheckout) {
                            if (preferArabic) {
                                "سجّل الدخول لإتمام طلبك وعرض عناوينك المسجلة"
                            } else {
                                "Sign in to complete your order & load saved addresses"
                            }
                        } else {
                            if (preferArabic) {
                                "احفظ بيانات اتصالك وعناوين التوصيل"
                            } else {
                                "Save your contact details and delivery addresses"
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Segmented Switcher: Sign In vs Create Account
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AuthModePill(
                    label = if (preferArabic) "تسجيل الدخول" else "Sign In",
                    selected = !isRegisterMode,
                    onClick = {
                        isRegisterMode = false
                        onClearMessages()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_tab_signin"),
                )
                AuthModePill(
                    label = if (preferArabic) "حساب جديد" else "Create Account",
                    selected = isRegisterMode,
                    onClick = {
                        isRegisterMode = true
                        onClearMessages()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_tab_signup"),
                )
            }

            // Google Sign-In Card Button
            OutlinedButton(
                onClick = onGoogleSignIn,
                enabled = !isLoading,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, semanticColors.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("auth_google_button"),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (preferArabic) "جاري الاتصال بجوجل…" else "Connecting to Google…",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    GoogleLogoGlyph(modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (preferArabic) "المتابعة بحساب جوجل" else "Continue with Google",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            OutlinedButton(
                onClick = onGoogleBrowserSignIn,
                enabled = !isLoading,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("auth_google_browser_button"),
            ) {
                Text(
                    text = if (preferArabic) "الدخول بحساب جوجل عبر المتصفح" else "Open Google Sign-In in Browser",
                    style = MaterialTheme.typography.labelLarge,
                    color = semanticColors.syncActive,
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = semanticColors.priorityHighContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_error_banner"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = semanticColors.priorityHigh,
                        )
                        if (errorMessage.contains("جوجل") || errorMessage.contains("Google", ignoreCase = true)) {
                            OutlinedButton(
                                onClick = onGoogleBrowserSignIn,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, semanticColors.priorityHigh.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("auth_error_browser_fallback_button"),
                            ) {
                                Text(
                                    text = if (preferArabic) "إكمال الدخول بحساب جوجل عبر المتصفح" else "Continue with Google in Browser",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = semanticColors.priorityHigh,
                                )
                            }
                        }
                    }
                }
            }

            if (!noticeMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = semanticColors.syncContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_notice_banner"),
                ) {
                    Text(
                        text = noticeMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = semanticColors.syncActive,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = semanticColors.hairline)
                Text(
                    text = if (preferArabic) "أو بالبريد الإلكتروني" else "OR WITH EMAIL",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = semanticColors.hairline)
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semanticColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isRegisterMode) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text(if (preferArabic) "الاسم الكامل" else "Full name") },
                            leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                                hintLocales = if (preferArabic) LocaleList("ar,en") else LocaleList("en,ar"),
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_name_input"),
                        )

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text(if (preferArabic) "رقم الهاتف للتواصل" else "Contact phone number") },
                            leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Next,
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_phone_input"),
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(if (preferArabic) "البريد الإلكتروني" else "Email address") },
                        leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_email_input"),
                    )

                    val submitAction = {
                        if (!isLoading) {
                            if (isRegisterMode) {
                                onSignUpEmail(fullName, phone, email, password)
                            } else {
                                onSignInEmail(email, password)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (preferArabic) "كلمة المرور (6 أحرف+)" else "Password (6+ chars)") },
                        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = { showPassword = !showPassword },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = if (showPassword) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = if (preferArabic) "إظهار كلمة المرور" else "Toggle password visibility",
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitAction() }),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_password_input"),
                    )

                    Button(
                        onClick = submitAction,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("auth_submit_button"),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(
                                text = if (isRegisterMode) {
                                    if (preferArabic) "إنشاء الحساب والمواصلة" else "Create Account"
                                } else {
                                    if (preferArabic) "دخول" else "Sign In"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    HorizontalDivider(
                        color = semanticColors.hairline,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_legal_footer"),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (preferArabic) {
                                "بالمتابعة أو إنشاء حساب، فإنك توافق على السياسات المعتمدة لـ ${activeCountry.flagEmoji} ${activeCountry.displayName(true)}:"
                            } else {
                                "By signing in or creating an account, you agree to the policies for ${activeCountry.flagEmoji} ${activeCountry.displayName(false)}:"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("auth_legal_country_note"),
                        )

                        LegalPolicyTextLinks(
                            preferArabic = preferArabic,
                            onSelect = { activeLegalDoc = it },
                            termsTag = "auth_link_terms",
                            refundTag = "auth_link_refund",
                            privacyTag = "auth_link_privacy",
                        )

                        JoinEstablishmentTextLink(
                            preferArabic = preferArabic,
                            onClick = { showJoinEstablishment = true },
                            tag = "auth_link_join_establishment",
                        )
                    }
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
        currentUser = null,
        tenantState = tenantState,
        onToggleLanguage = onToggleLanguage,
        onLoadExistingTenant = onLoadExistingTenant,
        onTestPosConnection = onTestPosConnection,
        onClearPosTestResult = onClearPosTestResult,
        onSubmitOnboarding = onSubmitOnboarding,
        onConfirmPendingSubscriptionPayment = onConfirmPendingSubscriptionPayment,
        onDismissPendingCheckout = onDismissPendingCheckout,
        onRequireAuth = {
            showJoinEstablishment = false
            onClearMessages()
        },
    )
}

@Composable
private fun AuthModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else semanticColors.hairline,
        ),
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GoogleLogoGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = size.minDimension * 0.18f, cap = StrokeCap.Butt)
        val inset = size.minDimension * 0.12f
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        val topLeft = Offset(inset, inset)
        drawArc(color = Color(0xFFEA4335), startAngle = -145f, sweepAngle = 100f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
        drawArc(color = Color(0xFFFBBC05), startAngle = 140f, sweepAngle = 75f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
        drawArc(color = Color(0xFF34A853), startAngle = 45f, sweepAngle = 95f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
        drawArc(color = Color(0xFF4285F4), startAngle = -10f, sweepAngle = 55f, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.52f, size.height * 0.50f),
            end = Offset(size.width * 0.90f, size.height * 0.50f),
            strokeWidth = stroke.width,
        )
    }
}
