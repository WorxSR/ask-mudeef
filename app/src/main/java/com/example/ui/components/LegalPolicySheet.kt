package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.text.Html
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.sp
import com.example.data.model.CountrySetting
import com.example.data.model.LegalDocumentType
import com.example.ui.theme.LocalMudeefColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

private data class PolicySection(
    val heading: String,
    val body: String,
)

private object LegalRemoteFetcher {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun fetchReadablePolicy(url: String): String? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "text/html,application/xhtml+xml,text/plain")
                .header("User-Agent", "MudeefAndroid/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string()?.trim().orEmpty()
                if (raw.isBlank()) return@use null
                val clean = extractReadableText(raw)
                // Ignore empty JS-only SPA shells or boilerplate error pages
                val lower = clean.lowercase()
                if (clean.length < 180 ||
                    lower.contains("enable javascript") ||
                    lower.contains("you need to enable javascript")
                ) {
                    null
                } else {
                    clean
                }
            }
        }.getOrNull()
    }

    private fun extractReadableText(rawHtml: String): String {
        val withoutScripts = rawHtml
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("(?is)<noscript[^>]*>.*?</noscript>"), " ")
            .replace(Regex("(?is)<nav[^>]*>.*?</nav>"), " ")
            .replace(Regex("(?is)<footer[^>]*>.*?</footer>"), " ")
        val decoded = Html.fromHtml(withoutScripts, Html.FROM_HTML_MODE_COMPACT).toString()
        return decoded
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
            .take(8000)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LegalPolicyTextLinks(
    preferArabic: Boolean,
    onSelect: (LegalDocumentType) -> Unit,
    modifier: Modifier = Modifier,
    termsTag: String = "legal_link_terms",
    refundTag: String = "legal_link_refund",
    privacyTag: String = "legal_link_privacy",
) {
    val semanticColors = LocalMudeefColors.current
    val items = listOf(
        LegalDocumentType.TERMS to termsTag,
        LegalDocumentType.REFUND to refundTag,
        LegalDocumentType.PRIVACY to privacyTag,
    )
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        items.forEachIndexed { index, (docType, tag) ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(onClick = { onSelect(docType) })
                    .padding(horizontal = 4.dp)
                    .testTag(tag),
            ) {
                Text(
                    text = docType.title(preferArabic),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = semanticColors.charcoalText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (index < items.lastIndex) {
                Text(
                    text = "·",
                    style = MaterialTheme.typography.bodySmall,
                    color = semanticColors.charcoalText,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalPolicySheet(
    initialType: LegalDocumentType,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var remoteText by remember { mutableStateOf<String?>(null) }
    var isFetchingRemote by remember { mutableStateOf(false) }

    val resolvedUrl = remember(selectedType, activeCountry) {
        activeCountry.resolvePolicyUrl(selectedType)
    }
    val customCountryText = remember(selectedType, activeCountry, preferArabic) {
        activeCountry.customPolicyContent(selectedType, preferArabic)
    }

    LaunchedEffect(resolvedUrl, customCountryText) {
        remoteText = null
        if (customCountryText == null) {
            isFetchingRemote = true
            remoteText = LegalRemoteFetcher.fetchReadablePolicy(resolvedUrl)
            isFetchingRemote = false
        } else {
            isFetchingRemote = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 380.dp
            val maxBodyHeight = (maxHeight * 0.78f).coerceAtLeast(280.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxBodyHeight)
                    .padding(horizontal = if (isNarrow) 14.dp else 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
                    .testTag("legal_policy_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header with active country context
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = activeCountry.flagEmoji,
                        fontSize = 26.sp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedType.title(preferArabic),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("legal_sheet_title"),
                        )
                        Text(
                            text = if (preferArabic) {
                                "السياسة المعتمدة لدولة ${activeCountry.displayName(true)} (${activeCountry.countryCode}) · ${activeCountry.currencyCode}"
                            } else {
                                "Applicable to ${activeCountry.displayName(false)} (${activeCountry.countryCode}) · ${activeCountry.currencyCode}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("legal_sheet_country_subtitle"),
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("legal_sheet_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (preferArabic) "إغلاق" else "Close",
                        )
                    }
                }

                // Switcher tabs for Terms / Refund / Privacy
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LegalDocPill(
                        type = LegalDocumentType.TERMS,
                        selected = selectedType == LegalDocumentType.TERMS,
                        preferArabic = preferArabic,
                        onClick = { selectedType = LegalDocumentType.TERMS },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("legal_tab_terms"),
                    )
                    LegalDocPill(
                        type = LegalDocumentType.REFUND,
                        selected = selectedType == LegalDocumentType.REFUND,
                        preferArabic = preferArabic,
                        onClick = { selectedType = LegalDocumentType.REFUND },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("legal_tab_refund"),
                    )
                    LegalDocPill(
                        type = LegalDocumentType.PRIVACY,
                        selected = selectedType == LegalDocumentType.PRIVACY,
                        preferArabic = preferArabic,
                        onClick = { selectedType = LegalDocumentType.PRIVACY },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("legal_tab_privacy"),
                    )
                }

                HorizontalDivider(color = semanticColors.hairline)

                // Scrollable Policy Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isFetchingRemote) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 4.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (preferArabic) {
                                    "جاري التحقق من أحدث نسخة من السياسة…"
                                } else {
                                    "Checking for the latest policy text…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (!customCountryText.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = customCountryText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    } else if (!remoteText.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = remoteText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    } else {
                        val sections = buildLocalizedPolicySections(
                            type = selectedType,
                            country = activeCountry,
                            preferArabic = preferArabic,
                        )
                        sections.forEach { section ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, semanticColors.hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = section.heading,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = section.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // External link action to mudeef.me or country-configured URL
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(resolvedUrl)).apply {
                                addCategory(Intent.CATEGORY_BROWSABLE)
                            }
                            context.startActivity(intent)
                        }
                    },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("legal_open_browser_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = semanticColors.syncActive,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (preferArabic) {
                            "فتح الرابط الرسمي ($resolvedUrl)"
                        } else {
                            "Open Official Link ($resolvedUrl)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = semanticColors.syncActive,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LegalDocPill(
    type: LegalDocumentType,
    selected: Boolean,
    preferArabic: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    val icon = when (type) {
        LegalDocumentType.TERMS -> Icons.Outlined.Gavel
        LegalDocumentType.REFUND -> Icons.Outlined.ReceiptLong
        LegalDocumentType.PRIVACY -> Icons.Outlined.PrivacyTip
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else semanticColors.hairline,
        ),
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = type.title(preferArabic),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun buildLocalizedPolicySections(
    type: LegalDocumentType,
    country: CountrySetting,
    preferArabic: Boolean,
): List<PolicySection> {
    val countryName = country.displayName(preferArabic)
    val currency = "${country.currencyCode} (${country.displayCurrencySymbol(preferArabic)})"
    val paymentList = country.paymentMethods.joinToString(" · ") { it.replace('_', ' ').uppercase(Locale.US) }
    val supportText = country.supportPhone.takeIf { it.isNotBlank() }
        ?: if (preferArabic) "قنوات الدعم داخل التطبيق" else "In-app support channels"
    val lawText = country.governingLaw.takeIf { it.isNotBlank() }
        ?: if (preferArabic) "الأنظمة والقوانين المعمول بها في $countryName" else "Applicable laws and regulations of $countryName"
    val entityText = country.legalEntity.takeIf { it.isNotBlank() }
        ?: if (preferArabic) "منصة مُضيف (Mudeef)" else "Mudeef Platform"
    val vatClause = country.vatPercent?.let { vat ->
        if (preferArabic) "تُطبق ضريبة/رسوم بنسبة $vat% وفق أنظمة $countryName." else "Applicable tax/VAT of $vat% applies under $countryName regulations."
    }.orEmpty()
    val deliveryClause = country.defaultDeliveryFee?.let { fee ->
        val fmt = String.format(Locale.US, "%.${country.currencyDecimals}f %s", fee, country.currencyCode)
        if (preferArabic) "رسوم التوصيل القياسية المعتمدة: $fmt (وقد تختلف حسب المتجر أو المسافة)." else "Standard delivery fee: $fmt (may vary by partner store or area)."
    }.orEmpty()

    return when (type) {
        LegalDocumentType.TERMS -> if (preferArabic) {
            listOf(
                PolicySection(
                    heading = "١. القبول والأهلية القانونية",
                    body = "باستخدامك لتطبيق $entityText وتسجيل الدخول أو إنشاء حساب، فإنك توافق على الالتزام بهذه الشروط والأحكام. يجب أن يكون عمر المستخدم 18 عاماً فأكثر لإتمام الطلبات والحجوزات، وأنت مسؤول عن سرية بيانات الدخول وصحة معلومات الاتصال الخاصة بك.",
                ),
                PolicySection(
                    heading = "٢. طبيعة الخدمة والطلبات في $countryName",
                    body = "تعمل منصة مُضيف كوسيط تقني يربط المستخدمين بالمتاجر والمطاعم ومزودي الخدمات المشاركين في $countryName. تتم معالجة الأسعار والمدفوعات بالعملة المحلية $currency عبر الوسائل المتاحة ($paymentList). $deliveryClause $vatClause".trim(),
                ),
                PolicySection(
                    heading = "٣. المسؤولية والاختصاص القانوني",
                    body = "يخضع تنفيذ الطلب أو الحجز لشروط المزود المشارك وجودة المنتج أو الخدمة المقدمة منه. تخضع هذه الشروط لـ: $lawText. للتواصل والدعم في $countryName: $supportText.",
                ),
            )
        } else {
            listOf(
                PolicySection(
                    heading = "1. Acceptance & Eligibility",
                    body = "By signing in or creating an account on $entityText, you agree to these Terms of Service. Users must be at least 18 years old to place orders or bookings, and are responsible for keeping account credentials and contact details accurate and secure.",
                ),
                PolicySection(
                    heading = "2. Platform Scope & Local Terms ($countryName)",
                    body = "Mudeef acts as a technology platform connecting customers with partner restaurants, stores, and service providers in $countryName. Pricing and checkout operate in $currency using supported methods ($paymentList). $deliveryClause $vatClause".trim(),
                ),
                PolicySection(
                    heading = "3. Governing Law & Support",
                    body = "Fulfillment, quality, and store-level obligations remain with the respective partner merchant. These terms are governed by $lawText. Support contact for $countryName: $supportText.",
                ),
            )
        }

        LegalDocumentType.REFUND -> if (preferArabic) {
            listOf(
                PolicySection(
                    heading = "١. الإلغاء قبل تأكيد أو تحضير الطلب",
                    body = "يمكنك طلب إلغاء الطلب قبل بدء التجهيز أو الشحن من المتجر أو المطعم في $countryName، ويتم إرجاع المبلغ المدفوع (إن وُجد) وفق طريقة الدفع الأصلية ($paymentList) وبعملة $currency.",
                ),
                PolicySection(
                    heading = "٢. الاسترداد والاستبدال بعد التنفيذ",
                    body = "في حال وجود نقص أو تلف أو خطأ في الأصناف المستلمة، يرجى الإبلاغ خلال 24 ساعة عبر الدعم ($supportText) مع إرفاق تفاصيل الطلب. تخضع الحجوزات والخدمات الخاصة لسياسة المزود المعلنة وقت التأكيد.",
                ),
                PolicySection(
                    heading = "٣. مدة معالجة المبالغ المستردة",
                    body = "تُعالج طلبات الاسترداد المعتمدة خلال 3 إلى 14 يوم عمل حسب مزود الدفع والبنك المحلي في $countryName، دون المساس بحقوق المستهلك المنصوص عليها في $lawText.",
                ),
            )
        } else {
            listOf(
                PolicySection(
                    heading = "1. Cancellation Before Preparation",
                    body = "Orders may be cancelled prior to preparation or dispatch by the partner store in $countryName. Any pre-authorized or paid amount in $currency is refunded via the original payment method ($paymentList).",
                ),
                PolicySection(
                    heading = "2. Damaged, Missing, or Incorrect Items",
                    body = "If items arrive damaged, missing, or incorrect, report the issue within 24 hours via $supportText with your order details. Service bookings and custom reservations follow the partner's published cancellation window.",
                ),
                PolicySection(
                    heading = "3. Refund Processing Timeline",
                    body = "Approved refunds are processed within 3–14 business days depending on your bank or payment provider in $countryName, in full compliance with consumer protection rules under $lawText.",
                ),
            )
        }

        LegalDocumentType.PRIVACY -> if (preferArabic) {
            listOf(
                PolicySection(
                    heading = "١. البيانات التي نجمعها",
                    body = "نجمع البيانات اللازمة لتشغيل حسابك وتوصيل طلباتك في $countryName، وتشمل: الاسم، البريد الإلكتروني، رقم الهاتف، عناوين التوصيل المحفوظة، وسجل الطلبات والمحادثات لتحسين دقة المساعد الذكي.",
                ),
                PolicySection(
                    heading = "٢. الموقع الجغرافي وإعدادات الدولة",
                    body = "نستخدم الموقع التقريبي أو اختيارك اليدوي لتحديد الدولة الفعالة ($countryName) وعملتها ($currency) والمتاجر المتاحة حولك، ولا نشارك بياناتك مع أطراف غير مصرح لها أو لأغراض بيع البيانات.",
                ),
                PolicySection(
                    heading = "٣. حماية البيانات وحقوقك",
                    body = "تُحفظ جلسات الدخول بشكل آمن، وتتم معالجة كلمات المرور والمصادقة عبر قنوات مشفرة. يحق لك تحديث بياناتك أو عناوينك أو طلب حذف حسابك في أي وقت وفق $lawText. للتواصل: $supportText.",
                ),
            )
        } else {
            listOf(
                PolicySection(
                    heading = "1. Information We Collect",
                    body = "We collect only the information needed to operate your account and fulfill orders in $countryName: your name, email address, phone number, saved delivery addresses, order history, and chat queries used to deliver personalized catalog results.",
                ),
                PolicySection(
                    heading = "2. Location & Country Settings",
                    body = "Approximate location or your manual country selection is used solely to apply the correct regional catalog, currency ($currency), and legal terms for $countryName. We never sell your personal data.",
                ),
                PolicySection(
                    heading = "3. Security & User Rights",
                    body = "Authentication sessions and credentials are protected via encrypted transport and secure token storage. You may update your profile, manage saved addresses, or request account deletion at any time under $lawText. Contact: $supportText.",
                ),
            )
        }
    }
}
