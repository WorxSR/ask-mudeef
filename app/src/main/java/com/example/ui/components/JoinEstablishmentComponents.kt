package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CountrySetting
import com.example.ui.theme.LocalMudeefColors

/**
 * Plain charcoal clickable text link (no button borders or hyperlink underline)
 * for joining Mudeef as a partner establishment.
 */
@Composable
fun JoinEstablishmentTextLink(
    preferArabic: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "join_establishment_link",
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
            text = if (preferArabic) "الانضمام كمنشأة" else "Join as an Establishment",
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
 * - Tablets: opens the establishment registration page directly inside the larger workspace.
 */
@Composable
fun JoinEstablishmentFlow(
    isOpen: Boolean,
    isTablet: Boolean,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return

    val partnerUrl = remember(activeCountry) { activeCountry.resolvePartnerUrl() }
    if (isTablet) {
        TabletEstablishmentPageDialog(
            partnerUrl = partnerUrl,
            activeCountry = activeCountry,
            preferArabic = preferArabic,
            onDismiss = onDismiss,
        )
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TabletEstablishmentPageDialog(
    partnerUrl: String,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val semanticColors = LocalMudeefColors.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember(partnerUrl) { mutableStateOf(partnerUrl) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, semanticColors.hairline),
                modifier = Modifier
                    .widthIn(max = 1120.dp)
                    .fillMaxSize()
                    .testTag("establishment_tablet_page_dialog"),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Wide-workspace header toolbar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            enabled = canGoBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("establishment_tablet_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (preferArabic) "رجوع في الصفحة" else "Navigate back",
                            )
                        }

                        Text(
                            text = activeCountry.flagEmoji,
                            fontSize = 24.sp,
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (preferArabic) {
                                    "التسجيل كمنشأة · ${activeCountry.displayName(true)}"
                                } else {
                                    "Join as an Establishment · ${activeCountry.displayName(false)}"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("establishment_tablet_page_title"),
                            )
                            Text(
                                text = currentUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        IconButton(
                            onClick = {
                                loadError = null
                                webViewRef?.reload()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("establishment_tablet_reload_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = if (preferArabic) "تحديث الصفحة" else "Reload page",
                            )
                        }

                        OutlinedButton(
                            onClick = { openInExternalBrowser(context, currentUrl) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("establishment_tablet_open_browser_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (preferArabic) "فتح في المتصفح" else "Open in Browser")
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

                    if (loadProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { loadProgress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        HorizontalDivider(color = semanticColors.hairline)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false

                                    webViewClient = object : WebViewClient() {
                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            loadError = null
                                            if (!url.isNullOrBlank()) currentUrl = url
                                            canGoBack = view?.canGoBack() == true
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            if (!url.isNullOrBlank()) currentUrl = url
                                            canGoBack = view?.canGoBack() == true
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?,
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                loadError = error?.description?.toString()
                                            }
                                        }
                                    }

                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            loadProgress = newProgress
                                        }
                                    }

                                    loadUrl(partnerUrl)
                                    webViewRef = this
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("establishment_tablet_webview"),
                        )

                        if (!loadError.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Storefront,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp),
                                    )
                                    Text(
                                        text = if (preferArabic) {
                                            "تعذّر تحميل صفحة تسجيل المنشأة داخل التطبيق"
                                        } else {
                                            "Unable to load the establishment registration page inside the app"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = loadError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                loadError = null
                                                webViewRef?.loadUrl(currentUrl)
                                            },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        ) {
                                            Text(if (preferArabic) "إعادة المحاولة" else "Retry")
                                        }
                                        Button(
                                            onClick = { openInExternalBrowser(context, currentUrl) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        ) {
                                            Text(if (preferArabic) "فتح في المتصفح" else "Open in Browser")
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
}

private fun openInExternalBrowser(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        context.startActivity(intent)
    }
}
