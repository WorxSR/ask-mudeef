package com.example.data.model

enum class ProviderDashboardTab(
    val labelAr: String,
    val labelEn: String,
) {
    OVERVIEW("الكاشير ونقاط البيع", "Cashier & POS"),
    PRODUCTS_OFFERS("المنتجات والعروض", "Products & Offers"),
    SALES_ORDERS("المبيعات والطلبات", "Sales & Orders"),
    FINANCIALS("المالية والفواتير", "Financials & Ledger"),
    COMPLAINTS_RETURNS("الشكاوى والمرتجعات", "Complaints & Returns"),
    SUBSCRIPTIONS("الاشتراكات والمحفظة", "Subscriptions & Wallet"),
    ;

    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn
}

enum class FinancialDocType(
    val code: String,
    val labelAr: String,
    val labelEn: String,
    val prefix: String,
) {
    INVOICE("invoice", "فاتورة مبيعات", "Sales Invoice", "INV"),
    CREDIT_NOTE("credit_note", "إشعار دائن (استرجاع)", "Credit Note (Refund)", "CN"),
    DEBIT_NOTE("debit_note", "إشعار مدين", "Debit Note", "DN"),
    SETTLEMENT("settlement", "تسوية حساب", "Settlement", "STL"),
    ;

    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn

    companion object {
        fun fromCode(raw: String?): FinancialDocType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: INVOICE
    }
}

data class FinancialLineItem(
    val name: String,
    val qty: Int = 1,
    val unitPrice: Double,
    val total: Double = qty * unitPrice,
)

data class FinancialDocumentRow(
    val id: String,
    val ownerId: String,
    val docNumber: String,
    val docType: FinancialDocType,
    val relatedDocNumber: String = "",
    val countryCode: String = "KW",
    val currencyCode: String = "KWD",
    val customerName: String = "",
    val customerEmail: String = "",
    val customerPhone: String = "",
    val paymentMethod: String = "",
    val items: List<FinancialLineItem> = emptyList(),
    val amount: Double = 0.0,
    val reason: String = "",
    val accountScope: String = "",
    val subscriptionId: String = "",
    val status: String = "posted",
    val issuedAtMs: Long = System.currentTimeMillis(),
)

data class FinancialLedgerEntry(
    val doc: FinancialDocumentRow,
    val debitAmount: Double,
    val creditAmount: Double,
    val runningBalance: Double,
)

data class FinancialSummary(
    val totalCredit: Double = 0.0,
    val totalDebit: Double = 0.0,
    val netBalance: Double = 0.0,
    val invoiceCount: Int = 0,
    val creditNoteCount: Int = 0,
    val debitNoteCount: Int = 0,
)

object FinancialLedgerCalculator {
    fun buildLedgerWithRunningBalance(docs: List<FinancialDocumentRow>): List<FinancialLedgerEntry> {
        if (docs.isEmpty()) return emptyList()
        val chronological = docs.sortedBy { it.issuedAtMs }
        var balance = 0.0
        val withBalances = chronological.map { doc ->
            val isDebitEntry = doc.docType == FinancialDocType.CREDIT_NOTE ||
                doc.docType == FinancialDocType.SETTLEMENT
            val debit = if (isDebitEntry) doc.amount else 0.0
            val credit = if (!isDebitEntry) doc.amount else 0.0
            balance += credit - debit
            FinancialLedgerEntry(
                doc = doc,
                debitAmount = debit,
                creditAmount = credit,
                runningBalance = balance,
            )
        }
        return withBalances.asReversed()
    }

    fun computeFinancialSummary(docs: List<FinancialDocumentRow>): FinancialSummary {
        var totalCredit = 0.0
        var totalDebit = 0.0
        var invoices = 0
        var creditNotes = 0
        var debitNotes = 0

        docs.forEach { doc ->
            when (doc.docType) {
                FinancialDocType.INVOICE -> {
                    totalCredit += doc.amount
                    invoices += 1
                }
                FinancialDocType.DEBIT_NOTE -> {
                    totalCredit += doc.amount
                    debitNotes += 1
                }
                FinancialDocType.CREDIT_NOTE -> {
                    totalDebit += doc.amount
                    creditNotes += 1
                }
                FinancialDocType.SETTLEMENT -> {
                    totalDebit += doc.amount
                }
            }
        }
        return FinancialSummary(
            totalCredit = totalCredit,
            totalDebit = totalDebit,
            netBalance = totalCredit - totalDebit,
            invoiceCount = invoices,
            creditNoteCount = creditNotes,
            debitNoteCount = debitNotes,
        )
    }
}

data class FinancialDocumentDraft(
    val docType: FinancialDocType,
    val relatedDocNumber: String = "",
    val countryCode: String,
    val currencyCode: String,
    val customerName: String,
    val customerEmail: String = "",
    val customerPhone: String = "",
    val paymentMethod: String = "",
    val items: List<FinancialLineItem>,
    val reason: String = "",
)

data class TenantProductDraft(
    val nameAr: String,
    val nameEn: String,
    val category: String,
    val price: Double,
    val discountedPrice: Double? = null,
    val description: String = "",
    val isService: Boolean = false,
    val externalSku: String = "",
    val stockQty: Int? = null,
    val isAvailable: Boolean = true,
    val imageUrl: String = "",
    val itemType: CatalogType? = null,
    val groupDescription: String = "",
)

enum class CatalogImportSource {
    POS_URL,
    PASTE_TEXT,
    FILE_UPLOAD,
}

enum class DuplicateResolution {
    SKIP,
    UPDATE_EXISTING,
}

data class CatalogImportCandidate(
    val id: String,
    val draft: TenantProductDraft,
    val matchedExistingItem: CatalogItem? = null,
    val duplicateWithinBatch: Boolean = false,
    val selected: Boolean = true,
    val sourceRowNumber: Int = 1,
) {
    val isDuplicate: Boolean get() = matchedExistingItem != null
}

data class CatalogImportParseResult(
    val source: CatalogImportSource,
    val sourceLabel: String,
    val candidates: List<CatalogImportCandidate> = emptyList(),
    val errors: List<String> = emptyList(),
    val totalRowsRead: Int = 0,
    val detectedFormat: String = "",
    val httpCode: Int? = null,
    val httpError: String? = null,
    val categoryCount: Int = 0,
    val offerCount: Int = 0,
    val groupDescriptions: Map<String, String> = emptyMap(),
    val detectedBusinessType: String? = null,
)

data class BatchCatalogPublishSummary(
    val addedCount: Int = 0,
    val updatedCount: Int = 0,
    val skippedDuplicateCount: Int = 0,
    val disabledOutOfStockCount: Int = 0,
    val publishedItems: List<CatalogItem> = emptyList(),
)

data class TenantOrderRow(
    val id: String,
    val trackingNumber: String,
    val customerName: String,
    val customerPhone: String = "",
    val customerEmail: String = "",
    val customerArea: String = "",
    val customerAddress: String = "",
    val paymentMethod: String = "cash",
    val totalAmount: Double = 0.0,
    val currencyCode: String = "KWD",
    val status: String = "pending",
    val itemsSummary: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

enum class ComplaintTicketType(
    val code: String,
    val labelAr: String,
    val labelEn: String,
) {
    COMPLAINT("complaint", "شكوى عميل", "Customer Complaint"),
    RETURN("return", "طلب استرجاع", "Return Request"),
    ;

    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn

    companion object {
        fun fromCode(raw: String?): ComplaintTicketType =
            if (raw.equals("return", ignoreCase = true) || raw.equals("refund", ignoreCase = true)) {
                RETURN
            } else {
                COMPLAINT
            }
    }
}

enum class ComplaintTicketStatus(
    val code: String,
    val labelAr: String,
    val labelEn: String,
) {
    OPEN("open", "مفتوحة", "Open"),
    IN_PROGRESS("in_progress", "قيد المعالجة", "In Progress"),
    RESOLVED("resolved", "تم الحل", "Resolved"),
    REFUNDED("refunded", "تم الاسترجاع", "Refunded"),
    ;

    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn

    companion object {
        fun fromCode(raw: String?): ComplaintTicketStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: OPEN
    }
}

data class TenantComplaintReturn(
    val id: String,
    val ownerId: String = "",
    val ticketNumber: String,
    val type: ComplaintTicketType = ComplaintTicketType.COMPLAINT,
    val relatedDocNumber: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val customerEmail: String = "",
    val reason: String = "",
    val refundAmount: Double = 0.0,
    val currencyCode: String = "KWD",
    val status: ComplaintTicketStatus = ComplaintTicketStatus.OPEN,
    val resolutionNotes: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class TenantDashboardSnapshot(
    val financialDocs: List<FinancialDocumentRow> = emptyList(),
    val financialsIsDemo: Boolean = false,
    val orders: List<TenantOrderRow> = emptyList(),
    val complaints: List<TenantComplaintReturn> = emptyList(),
    val complaintsIsDemo: Boolean = false,
)
