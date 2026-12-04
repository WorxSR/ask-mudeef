package com.example

import com.example.data.model.ComplaintTicketStatus
import com.example.data.model.ComplaintTicketType
import com.example.data.model.FinancialDocType
import com.example.data.model.FinancialDocumentDraft
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.FinancialLedgerCalculator
import com.example.data.model.FinancialLineItem
import com.example.data.model.TenantComplaintReturn
import com.example.data.model.TenantProductDraft
import com.example.data.model.TenantRecord
import com.example.data.model.UserSession
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseCredentials
import com.example.data.repository.TenantDashboardRepository
import com.example.ui.util.ThermalReceiptUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class MudeefProviderDashboardTest {

    @Test
    fun ledgerRunningBalanceAndSummaryComputeAccurately() {
        val docs = listOf(
            // Newest first (as returned by API descending), should still accumulate chronologically
            FinancialDocumentRow(
                id = "3",
                ownerId = "u1",
                docNumber = "CN-2026-1003",
                docType = FinancialDocType.CREDIT_NOTE,
                amount = 4.000,
                issuedAtMs = 3_000L,
            ),
            FinancialDocumentRow(
                id = "1",
                ownerId = "u1",
                docNumber = "INV-2026-1001",
                docType = FinancialDocType.INVOICE,
                amount = 20.000,
                issuedAtMs = 1_000L,
            ),
            FinancialDocumentRow(
                id = "2",
                ownerId = "u1",
                docNumber = "DN-2026-1002",
                docType = FinancialDocType.DEBIT_NOTE,
                amount = 2.500,
                issuedAtMs = 2_000L,
            ),
        )

        val summary = FinancialLedgerCalculator.computeFinancialSummary(docs)
        assertEquals(22.500, summary.totalCredit, 0.0001)
        assertEquals(4.000, summary.totalDebit, 0.0001)
        assertEquals(18.500, summary.netBalance, 0.0001)
        assertEquals(1, summary.invoiceCount)
        assertEquals(1, summary.creditNoteCount)
        assertEquals(1, summary.debitNoteCount)

        val ledger = FinancialLedgerCalculator.buildLedgerWithRunningBalance(docs)
        assertEquals(3, ledger.size)
        // Newest row is CN-2026-1003 -> running balance 20.0 + 2.5 - 4.0 = 18.5
        assertEquals("CN-2026-1003", ledger[0].doc.docNumber)
        assertEquals(4.000, ledger[0].debitAmount, 0.0001)
        assertEquals(18.500, ledger[0].runningBalance, 0.0001)
        // Middle row DN-2026-1002 -> running balance 22.5
        assertEquals("DN-2026-1002", ledger[1].doc.docNumber)
        assertEquals(22.500, ledger[1].runningBalance, 0.0001)
        // Oldest row INV-2026-1001 -> running balance 20.0
        assertEquals("INV-2026-1001", ledger[2].doc.docNumber)
        assertEquals(20.000, ledger[2].runningBalance, 0.0001)
    }

    @Test
    fun thermalReceiptHtmlAndCsvExportRenderLineItemsAndCurrency() {
        val doc = FinancialDocumentRow(
            id = "doc-1",
            ownerId = "u1",
            docNumber = "INV-2026-1001",
            docType = FinancialDocType.INVOICE,
            currencyCode = "KWD",
            customerName = "Khaled Al-Mutairi",
            paymentMethod = "KNET",
            items = listOf(FinancialLineItem("Special Grill", qty = 2, unitPrice = 4.500, total = 9.000)),
            amount = 9.000,
            issuedAtMs = 1_700_000_000_000L,
        )
        val tenant = TenantRecord(
            id = "t1",
            businessName = "Dar Mudeef",
            commercialRegistration = "CR-99201",
        )
        val html = ThermalReceiptUtils.build58mmReceiptHtml(
            doc = doc,
            tenant = tenant,
            businessLogoUrl = "",
            decimals = 3,
            preferArabic = false,
        )
        assertTrue(html.contains("58mm"))
        assertTrue(html.contains("Dar Mudeef"))
        assertTrue(html.contains("INV-2026-1001"))
        assertTrue(html.contains("9.000 KWD"))

        val ledger = FinancialLedgerCalculator.buildLedgerWithRunningBalance(listOf(doc))
        val csv = ThermalReceiptUtils.buildLedgerCsvContent(ledger, "KWD", 3, preferArabic = false)
        assertTrue(csv.contains("Document #,Type,Reference #"))
        assertTrue(csv.contains("\"INV-2026-1001\""))
        assertTrue(csv.contains("\"9.000\""))
    }

    @Test
    fun repositoryLoadsPersistsFinancialDocsOrdersItemsAndComplaints() = runBlocking {
        val insertedTables = mutableListOf<String>()
        val fakeApi = object : SupabaseApiService {
            override suspend fun fetchTable(tableName: String, select: String, limit: Int) =
                Response.success(emptyList<Map<String, Any?>>())

            override suspend fun callRpc(functionName: String, payload: Map<String, Any?>, authorization: String?) =
                Response.success<Any?>(null)

            override suspend fun queryTable(
                tableName: String,
                select: String,
                limit: Int,
                filters: Map<String, String>,
                authorization: String?,
            ): Response<List<Map<String, Any?>>> = when (tableName) {
                "tenant_financial_documents" -> Response.success(
                    listOf(
                        mapOf(
                            "id" to "f-1",
                            "owner_id" to "u1",
                            "doc_number" to "INV-2026-1001",
                            "doc_type" to "invoice",
                            "currency_code" to "EGP",
                            "customer_name" to "Omar",
                            "amount" to 450.0,
                        ),
                    ),
                )
                "orders" -> Response.success(
                    listOf(
                        mapOf(
                            "id" to "o-1",
                            "tracking_number" to "TRK-88",
                            "customer_name" to "Mona",
                            "total_amount" to 210.0,
                            "currency" to "EGP",
                            "status" to "pending",
                        ),
                    ),
                )
                "tenant_complaints_returns" -> Response.success(
                    listOf(
                        mapOf(
                            "id" to "c-1",
                            "owner_id" to "u1",
                            "ticket_number" to "RET-2001",
                            "ticket_type" to "return",
                            "customer_name" to "Ali",
                            "reason" to "Damaged packaging",
                            "refund_amount" to 90.0,
                            "status" to "open",
                        ),
                    ),
                )
                else -> Response.success(emptyList())
            }

            override suspend fun createOrder(payload: Map<String, Any?>, authorization: String?) =
                Response.success(emptyList<Map<String, Any?>>())

            override suspend fun upsertRow(
                tableName: String,
                payload: Map<String, Any?>,
                authorization: String?,
                onConflict: String?,
            ): Response<List<Map<String, Any?>>> {
                insertedTables += tableName
                return Response.success(listOf(payload + ("id" to "saved-99")))
            }
        }

        val repo = TenantDashboardRepository(
            credentialsProvider = { SupabaseCredentials("https://demo.supabase.co", "anon-key") },
            apiServiceFactory = { fakeApi },
        )
        val tenant = TenantRecord(
            id = "t1",
            userId = "u1",
            countryCode = "EG",
            businessName = "Nile Kitchen",
            posStoreId = "store-eg-1",
        )
        val user = UserSession(userId = "u1", email = "owner@nile.eg", accessToken = "jwt")

        val snap = repo.loadDashboardSnapshot(tenant, user, "EGP")
        assertFalse(snap.financialsIsDemo)
        assertEquals(1, snap.financialDocs.size)
        assertEquals("INV-2026-1001", snap.financialDocs[0].docNumber)
        assertEquals(1, snap.orders.size)
        assertEquals("TRK-88", snap.orders[0].trackingNumber)
        assertEquals(1, snap.complaints.size)
        assertEquals(ComplaintTicketType.RETURN, snap.complaints[0].type)

        val createdDoc = repo.createFinancialDocument(
            ownerId = "u1",
            draft = FinancialDocumentDraft(
                docType = FinancialDocType.CREDIT_NOTE,
                relatedDocNumber = "INV-2026-1001",
                countryCode = "EG",
                currencyCode = "EGP",
                customerName = "Ali",
                items = listOf(FinancialLineItem("Refund", 1, 90.0, 90.0)),
                reason = "Damaged packaging",
            ),
            existingCount = 1,
            userAccessToken = "jwt",
        )
        assertEquals(FinancialDocType.CREDIT_NOTE, createdDoc.docType)
        assertEquals(90.0, createdDoc.amount, 0.001)

        val savedItem = repo.upsertMerchantItem(
            tenant = tenant,
            draft = TenantProductDraft(
                nameAr = "كباب مشوي",
                nameEn = "Grilled Kebab",
                category = "Grills",
                price = 250.0,
                discountedPrice = 199.0,
            ),
            user = user,
        )
        assertTrue(savedItem.isSuccess)
        assertEquals(199.0, savedItem.getOrNull()?.discountedPrice ?: 0.0, 0.001)

        val savedTicket = repo.upsertComplaintReturn(
            ownerId = "u1",
            ticket = snap.complaints[0].copy(status = ComplaintTicketStatus.REFUNDED, resolutionNotes = "Refunded"),
            userAccessToken = "jwt",
        )
        assertEquals(ComplaintTicketStatus.REFUNDED, savedTicket.status)
        assertTrue(insertedTables.containsAll(listOf("tenant_financial_documents", "items", "tenant_complaints_returns")))
    }
}
