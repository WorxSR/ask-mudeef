package com.example.ui.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.FinancialLedgerEntry
import com.example.data.model.TenantRecord
import com.example.data.model.formatCurrencyAmount
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TenantDashboardPreferences {
    private const val PREFS_NAME = "mudeef_tenant_dashboard_prefs"

    fun isHandheldEnabled(context: Context, ownerId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("handheld_$ownerId", true)
    }

    fun setHandheldEnabled(context: Context, ownerId: String, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("handheld_$ownerId", enabled)
            .apply()
    }

    fun getBusinessLogoUrl(context: Context, ownerId: String): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("logo_$ownerId", "").orEmpty()
    }

    fun setBusinessLogoUrl(context: Context, ownerId: String, url: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("logo_$ownerId", url.trim())
            .apply()
    }
}

object ThermalReceiptUtils {

    fun formatTimestamp(epochMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return sdf.format(Date(epochMs))
    }

    fun print58mmReceipt(
        context: Context,
        doc: FinancialDocumentRow,
        tenant: TenantRecord,
        businessLogoUrl: String,
        decimals: Int,
        preferArabic: Boolean,
    ) {
        val html = build58mmReceiptHtml(
            doc = doc,
            tenant = tenant,
            businessLogoUrl = businessLogoUrl,
            decimals = decimals,
            preferArabic = preferArabic,
        )
        val webView = WebView(context)
        webView.settings.javaScriptEnabled = false
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = webView.createPrintDocumentAdapter("Mudeef_${doc.docNumber}")
                val jobAttrs = PrintAttributes.Builder()
                    .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                    .setMediaSize(PrintAttributes.MediaSize("THERMAL_58MM", "58mm Thermal", 2283, 11000))
                    .build()
                printManager.print("Mudeef ${doc.docNumber}", adapter, jobAttrs)
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    fun build58mmReceiptHtml(
        doc: FinancialDocumentRow,
        tenant: TenantRecord,
        businessLogoUrl: String,
        decimals: Int,
        preferArabic: Boolean,
    ): String {
        val dir = if (preferArabic) "rtl" else "ltr"
        val logoBlock = businessLogoUrl.takeIf { it.startsWith("http") }?.let { url ->
            """<div style="text-align:center;margin-bottom:6px;"><img src="$url" style="max-width:40mm;max-height:18mm;object-fit:contain;" /></div>"""
        }.orEmpty()
        val itemRows = if (doc.items.isNotEmpty()) {
            doc.items.joinToString("") { item ->
                val lineTotal = formatCurrencyAmount(item.total, decimals, doc.currencyCode)
                """
                <tr>
                    <td style="padding:2px 0;">${escapeHtml(item.name)} ×${item.qty}</td>
                    <td style="text-align:end;padding:2px 0;white-space:nowrap;">$lineTotal</td>
                </tr>
                """.trimIndent()
            }
        } else {
            """
            <tr>
                <td style="padding:2px 0;">${escapeHtml(doc.docType.label(preferArabic))}</td>
                <td style="text-align:end;padding:2px 0;">${formatCurrencyAmount(doc.amount, decimals, doc.currencyCode)}</td>
            </tr>
            """.trimIndent()
        }
        val refLine = doc.relatedDocNumber.takeIf { it.isNotBlank() }?.let {
            "<div>Ref: ${escapeHtml(it)}</div>"
        }.orEmpty()

        return """
        <!DOCTYPE html>
        <html dir="$dir">
        <head>
          <meta charset="utf-8" />
          <style>
            @page { size: 58mm auto; margin: 2mm; }
            body {
              width: 54mm;
              margin: 0 auto;
              font-family: monospace;
              font-size: 11px;
              color: #000;
              line-height: 1.35;
            }
            .center { text-align: center; }
            .divider { border-top: 1px dashed #000; margin: 6px 0; }
            table { width: 100%; border-collapse: collapse; }
            .bold { font-weight: bold; }
          </style>
        </head>
        <body>
          $logoBlock
          <div class="center bold" style="font-size:13px;">${escapeHtml(tenant.businessName.ifBlank { "Mudeef Partner" })}</div>
          <div class="center">CR: ${escapeHtml(tenant.commercialRegistration.ifBlank { "-" })}</div>
          <div class="divider"></div>
          <div class="center bold">${escapeHtml(doc.docType.label(preferArabic))}</div>
          <div>#: ${escapeHtml(doc.docNumber)}</div>
          $refLine
          <div>${formatTimestamp(doc.issuedAtMs)}</div>
          <div>${if (preferArabic) "العميل" else "Customer"}: ${escapeHtml(doc.customerName.ifBlank { "-" })}</div>
          ${if (doc.paymentMethod.isNotBlank()) "<div>${if (preferArabic) "الدفع" else "Pay"}: ${escapeHtml(doc.paymentMethod)}</div>" else ""}
          <div class="divider"></div>
          <table>$itemRows</table>
          <div class="divider"></div>
          <table>
            <tr class="bold" style="font-size:13px;">
              <td>${if (preferArabic) "الإجمالي" else "TOTAL"}</td>
              <td style="text-align:end;">${formatCurrencyAmount(doc.amount, decimals, doc.currencyCode)}</td>
            </tr>
          </table>
          ${if (doc.reason.isNotBlank()) "<div class='divider'></div><div>${escapeHtml(doc.reason)}</div>" else ""}
          <div class="divider"></div>
          <div class="center">Powered by Mudeef</div>
        </body>
        </html>
        """.trimIndent()
    }

    fun sendReceiptEmailOrShare(
        context: Context,
        doc: FinancialDocumentRow,
        tenant: TenantRecord,
        decimals: Int,
        preferArabic: Boolean,
    ) {
        val totalText = formatCurrencyAmount(doc.amount, decimals, doc.currencyCode)
        val subject = if (preferArabic) {
            "${doc.docType.labelAr} #${doc.docNumber} - ${tenant.businessName}"
        } else {
            "${doc.docType.labelEn} #${doc.docNumber} - ${tenant.businessName}"
        }
        val body = buildString {
            appendLine(tenant.businessName)
            appendLine("${doc.docType.label(preferArabic)}: ${doc.docNumber}")
            if (doc.relatedDocNumber.isNotBlank()) appendLine("Ref: ${doc.relatedDocNumber}")
            appendLine("${if (preferArabic) "العميل" else "Customer"}: ${doc.customerName}")
            appendLine("${if (preferArabic) "التاريخ" else "Date"}: ${formatTimestamp(doc.issuedAtMs)}")
            appendLine("---")
            doc.items.forEach { item ->
                appendLine("${item.name} x${item.qty} = ${formatCurrencyAmount(item.total, decimals, doc.currencyCode)}")
            }
            appendLine("---")
            appendLine("${if (preferArabic) "الإجمالي" else "Total"}: $totalText")
            if (doc.paymentMethod.isNotBlank()) {
                appendLine("${if (preferArabic) "الدفع" else "Payment"}: ${doc.paymentMethod}")
            }
        }

        if (doc.customerEmail.isNotBlank()) {
            val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(doc.customerEmail))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
            val started = runCatching { context.startActivity(mailIntent) }.isSuccess
            if (started) return
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(
                    shareIntent,
                    if (preferArabic) "إرسال المستند" else "Share Document",
                ),
            )
        }
    }

    fun exportLedgerCsvAndShare(
        context: Context,
        tenant: TenantRecord,
        ledger: List<FinancialLedgerEntry>,
        currencyCode: String,
        decimals: Int,
        preferArabic: Boolean,
    ): Boolean = runCatching {
        val dir = File(context.cacheDir, "ledger_exports").apply { mkdirs() }
        val safeName = tenant.businessName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Mudeef" }
        val csvFile = File(dir, "${safeName}_Ledger.csv")
        val content = buildLedgerCsvContent(ledger, currencyCode, decimals, preferArabic)
        // UTF-8 BOM ensures Excel opens Arabic text with proper encoding
        csvFile.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + content.toByteArray(Charsets.UTF_8))

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${tenant.businessName} Ledger ($currencyCode)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(
                shareIntent,
                if (preferArabic) "تصدير الدفتر المحاسبي (Excel / CSV)" else "Export Ledger (Excel / CSV)",
            ),
        )
        true
    }.getOrDefault(false)

    fun buildLedgerCsvContent(
        ledger: List<FinancialLedgerEntry>,
        currencyCode: String,
        decimals: Int,
        preferArabic: Boolean,
    ): String {
        val sb = StringBuilder()
        sb.appendLine(
            "Document #,Type,Reference #,Customer,Payment,Debit ($currencyCode),Credit ($currencyCode),Running Balance ($currencyCode),Reason,Date",
        )
        ledger.forEach { entry ->
            val d = entry.doc
            val cells = listOf(
                d.docNumber,
                d.docType.label(preferArabic),
                d.relatedDocNumber,
                d.customerName,
                d.paymentMethod,
                String.format(Locale.US, "%.${decimals}f", entry.debitAmount),
                String.format(Locale.US, "%.${decimals}f", entry.creditAmount),
                String.format(Locale.US, "%.${decimals}f", entry.runningBalance),
                d.reason,
                formatTimestamp(d.issuedAtMs),
            )
            sb.appendLine(cells.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" })
        }
        return sb.toString()
    }

    fun formatDateOnly(epochMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(epochMs))
    }

    fun exportSubscriptionsCsvAndShare(
        context: Context,
        tenant: TenantRecord,
        subscriptions: List<com.example.data.model.TenantSubscriptionRow>,
        country: com.example.data.model.CountrySetting,
        preferArabic: Boolean,
    ): Boolean = runCatching {
        val dir = File(context.cacheDir, "subscription_exports").apply { mkdirs() }
        val safeName = tenant.businessName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Mudeef" }
        val csvFile = File(dir, "${safeName}_Subscriptions.csv")
        val content = buildSubscriptionsCsvContent(subscriptions, country, preferArabic)
        csvFile.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + content.toByteArray(Charsets.UTF_8))

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${tenant.businessName} Subscriptions (${country.currencyCode})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(
                shareIntent,
                if (preferArabic) "تصدير سجل الاشتراكات (CSV)" else "Export Subscriptions History (CSV)",
            ),
        )
        true
    }.getOrDefault(false)

    fun buildSubscriptionsCsvContent(
        subscriptions: List<com.example.data.model.TenantSubscriptionRow>,
        country: com.example.data.model.CountrySetting,
        preferArabic: Boolean,
    ): String {
        val decimals = country.currencyDecimals.coerceIn(0, 3)
        val sb = StringBuilder()
        sb.appendLine(
            "Contract Ref,Plan Tier,Cycle,Action,Status,Amount Due (${country.currencyCode}),Paid Revenue (${country.currencyCode}),Payment Method,Reference,Starts At,Ends At,Paid At",
        )
        subscriptions.forEach { sub ->
            val methodLabel = com.example.data.model.SubscriptionCalculator.getPaymentMethodLabel(
                sub.paymentMethod,
                country,
                preferArabic,
            )
            val cells = listOf(
                sub.contractRef,
                sub.planTier.label(preferArabic),
                sub.billingCycle.label(preferArabic),
                sub.actionType,
                sub.status,
                String.format(Locale.US, "%.${decimals}f", sub.amount),
                String.format(Locale.US, "%.${decimals}f", sub.recognizedRevenue),
                methodLabel,
                sub.paymentReference,
                formatDateOnly(sub.startsAtMs),
                formatDateOnly(sub.endsAtMs),
                sub.paidAtMs?.let { formatDateOnly(it) } ?: "-",
            )
            sb.appendLine(cells.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" })
        }
        return sb.toString()
    }

    fun printSubscriptionsHtml(
        context: Context,
        tenant: TenantRecord,
        subscriptions: List<com.example.data.model.TenantSubscriptionRow>,
        country: com.example.data.model.CountrySetting,
        preferArabic: Boolean,
    ) {
        val html = buildSubscriptionsReportHtml(tenant, subscriptions, country, preferArabic)
        val webView = WebView(context)
        webView.settings.javaScriptEnabled = false
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = webView.createPrintDocumentAdapter("Mudeef_Subscriptions")
                printManager.print("Mudeef Subscriptions", adapter, PrintAttributes.Builder().build())
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    fun buildSubscriptionsReportHtml(
        tenant: TenantRecord,
        subscriptions: List<com.example.data.model.TenantSubscriptionRow>,
        country: com.example.data.model.CountrySetting,
        preferArabic: Boolean,
    ): String {
        val dir = if (preferArabic) "rtl" else "ltr"
        val decimals = country.currencyDecimals.coerceIn(0, 3)
        val rows = subscriptions.joinToString("") { sub ->
            val methodLabel = com.example.data.model.SubscriptionCalculator.getPaymentMethodLabel(
                sub.paymentMethod,
                country,
                preferArabic,
            )
            """
            <tr>
                <td>${escapeHtml(sub.contractRef)}</td>
                <td>${escapeHtml(sub.planTier.label(preferArabic))}</td>
                <td>${escapeHtml(sub.billingCycle.label(preferArabic))}</td>
                <td>${escapeHtml(sub.status)}</td>
                <td>${formatCurrencyAmount(sub.amount, decimals, sub.currencyCode)}</td>
                <td>${formatCurrencyAmount(sub.recognizedRevenue, decimals, sub.currencyCode)}</td>
                <td>${escapeHtml(methodLabel)}</td>
                <td>${formatDateOnly(sub.startsAtMs)} → ${formatDateOnly(sub.endsAtMs)}</td>
            </tr>
            """.trimIndent()
        }
        return """
        <!DOCTYPE html>
        <html dir="$dir">
        <head>
          <meta charset="utf-8" />
          <style>
            body { font-family: sans-serif; font-size: 12px; color: #111; padding: 20px; }
            h2 { margin: 0 0 4px 0; }
            .sub { color: #555; margin-bottom: 16px; }
            table { width: 100%; border-collapse: collapse; margin-top: 8px; }
            th, td { border: 1px solid #ddd; padding: 6px 8px; text-align: start; font-size: 11px; }
            th { background: #f3f6f4; }
          </style>
        </head>
        <body>
          <h2>${escapeHtml(tenant.businessName.ifBlank { "Mudeef Partner" })}</h2>
          <div class="sub">${if (preferArabic) "سجل وتقرير الاشتراكات" else "Subscription History Report"} · ${escapeHtml(country.currencyCode)}</div>
          <table>
            <thead>
              <tr>
                <th>${if (preferArabic) "المرجع" else "Contract"}</th>
                <th>${if (preferArabic) "الباقة" else "Plan"}</th>
                <th>${if (preferArabic) "الدورة" else "Cycle"}</th>
                <th>${if (preferArabic) "الحالة" else "Status"}</th>
                <th>${if (preferArabic) "المستحق" else "Amount"}</th>
                <th>${if (preferArabic) "المدفوع" else "Paid"}</th>
                <th>${if (preferArabic) "السداد" else "Method"}</th>
                <th>${if (preferArabic) "الفترة" else "Period"}</th>
              </tr>
            </thead>
            <tbody>$rows</tbody>
          </table>
        </body>
        </html>
        """.trimIndent()
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
