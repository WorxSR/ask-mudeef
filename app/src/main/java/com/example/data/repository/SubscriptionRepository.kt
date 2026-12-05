package com.example.data.repository

import com.example.data.local.SubscriptionLocalStore
import com.example.data.model.BillingCycle
import com.example.data.model.CountrySetting
import com.example.data.model.FinancialDocType
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.FinancialLineItem
import com.example.data.model.PlanTierId
import com.example.data.model.ProviderBillingState
import com.example.data.model.SettlementRow
import com.example.data.model.SubscriptionCalculator
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantSubscriptionRow
import com.example.data.model.TenantWalletTransaction
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseCredentials
import com.example.data.remote.SupabaseServiceFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class SubscriptionRepository(
    private val credentialsProvider: () -> SupabaseCredentials = { SupabaseConfig.current() },
    private val apiServiceFactory: (SupabaseCredentials) -> SupabaseApiService = { SupabaseServiceFactory.create(it) },
    private val localStore: SubscriptionLocalStore = SubscriptionLocalStore(),
) {
    suspend fun loadProviderBillingState(
        ownerId: String,
        tenantId: String,
        country: CountrySetting,
        userAccessToken: String?,
    ): ProviderBillingState {
        val cleanOwner = ownerId.trim()
        val cleanTenant = tenantId.trim()
        val creds = credentialsProvider()
        val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }

        return try {
            withContext(Dispatchers.IO) {
                val remoteSubs = mutableListOf<TenantSubscriptionRow>()
                val remotePlatformDocs = mutableListOf<FinancialDocumentRow>()
                val remoteSettlements = mutableListOf<SettlementRow>()
                val remoteWalletTx = mutableListOf<TenantWalletTransaction>()
                var remoteWalletBalance: Double? = null

                if (creds.isConfigured && (cleanOwner.isNotBlank() || cleanTenant.isNotBlank())) {
                    val api = apiServiceFactory(creds)
                    if (cleanOwner.isNotBlank()) {
                        runCatching {
                            api.queryTable(
                                tableName = "tenant_subscriptions",
                                filters = mapOf("owner_id" to "eq.$cleanOwner"),
                                limit = 50,
                                authorization = bearer,
                            )
                        }.getOrNull()?.takeIf { it.isSuccessful }?.body().orEmpty()
                            .mapNotNull { mapSubscriptionRow(it, country) }
                            .let { remoteSubs.addAll(it) }
                    }
                    if (remoteSubs.isEmpty() && cleanTenant.isNotBlank()) {
                        runCatching {
                            api.queryTable(
                                tableName = "tenant_subscriptions",
                                filters = mapOf("tenant_id" to "eq.$cleanTenant"),
                                limit = 50,
                                authorization = bearer,
                            )
                        }.getOrNull()?.takeIf { it.isSuccessful }?.body().orEmpty()
                            .mapNotNull { mapSubscriptionRow(it, country) }
                            .let { remoteSubs.addAll(it) }
                    }

                    if (cleanOwner.isNotBlank()) {
                        runCatching {
                            api.queryTable(
                                tableName = "tenant_financial_documents",
                                filters = mapOf("owner_id" to "eq.$cleanOwner"),
                                limit = 80,
                                authorization = bearer,
                            )
                        }.getOrNull()?.takeIf { it.isSuccessful }?.body().orEmpty()
                            .mapNotNull { mapPlatformDocRow(it, country.currencyCode) }
                            .filter { it.accountScope == "platform_admin" }
                            .let { remotePlatformDocs.addAll(it) }

                        runCatching {
                            api.queryTable(
                                tableName = "tenant_settlements",
                                filters = mapOf("owner_id" to "eq.$cleanOwner"),
                                limit = 50,
                                authorization = bearer,
                            )
                        }.getOrNull()?.takeIf { it.isSuccessful }?.body().orEmpty()
                            .mapNotNull { mapSettlementRow(it, country.currencyCode) }
                            .let { remoteSettlements.addAll(it) }

                        runCatching {
                            api.queryTable(
                                tableName = "tenant_wallet_transactions",
                                filters = mapOf("owner_id" to "eq.$cleanOwner"),
                                limit = 50,
                                authorization = bearer,
                            )
                        }.getOrNull()?.takeIf { it.isSuccessful }?.body().orEmpty()
                            .mapNotNull { mapWalletTxRow(it, country.currencyCode) }
                            .let { remoteWalletTx.addAll(it) }
                    }

                    val tenantFilter = if (cleanTenant.isNotBlank()) {
                        mapOf("id" to "eq.$cleanTenant")
                    } else {
                        mapOf("user_id" to "eq.$cleanOwner")
                    }
                    runCatching {
                        api.queryTable(
                            tableName = "tenants",
                            select = "id,wallet_balance",
                            filters = tenantFilter,
                            limit = 1,
                            authorization = bearer,
                        )
                    }.getOrNull()?.takeIf { it.isSuccessful }?.body().orEmpty()
                        .firstOrNull()?.let { row ->
                            remoteWalletBalance = num(row, "wallet_balance")
                        }
                }

                val localSubs = localStore.getSubscriptions().filter {
                    (cleanOwner.isNotBlank() && it.ownerId == cleanOwner) ||
                        (cleanTenant.isNotBlank() && it.tenantId == cleanTenant)
                }
                val mergedSubs = mergeById(remoteSubs, localSubs)
                    .sortedByDescending { it.createdAtMs }

                val localDocs = localStore.getPlatformDocs().filter {
                    cleanOwner.isBlank() || it.ownerId == cleanOwner
                }
                val mergedDocs = mergeById(remotePlatformDocs, localDocs) { it.docNumber.ifBlank { it.id } }
                    .sortedByDescending { it.issuedAtMs }

                val localSettlements = localStore.getSettlements().filter {
                    (cleanOwner.isNotBlank() && it.ownerId == cleanOwner) ||
                        (cleanTenant.isNotBlank() && it.tenantId == cleanTenant)
                }
                val mergedSettlements = mergeById(remoteSettlements, localSettlements)
                    .sortedByDescending { it.createdAtMs }

                val localWalletTx = localStore.getWalletTransactions().filter {
                    (cleanOwner.isNotBlank() && it.ownerId == cleanOwner) ||
                        (cleanTenant.isNotBlank() && it.tenantId == cleanTenant)
                }
                val mergedWalletTx = mergeById(remoteWalletTx, localWalletTx)
                    .sortedByDescending { it.createdAtMs }

                val activeSub = mergedSubs.firstOrNull { it.status == "active" }
                    ?: mergedSubs.firstOrNull { it.status != "cancelled" }
                val pendingSub = mergedSubs.firstOrNull {
                    it.status == "pending_payment" || it.status == "pending_signature"
                }
                val progress = SubscriptionCalculator.computeSubscriptionProgress(
                    sub = activeSub ?: pendingSub,
                    decimals = country.currencyDecimals,
                )
                val openNotes = mergedDocs.filter {
                    it.status.equals("posted", ignoreCase = true) &&
                        (it.docType == FinancialDocType.CREDIT_NOTE || it.docType == FinancialDocType.DEBIT_NOTE)
                }
                val localBal = localStore.getWalletBalance(cleanTenant, cleanOwner)
                val resolvedWallet = remoteWalletBalance ?: localBal
                val pendingWalletCredit = SubscriptionCalculator.roundDecimals(
                    mergedWalletTx
                        .filter { it.status == "pending_settlement" && it.txType == "downgrade_settlement_credit" }
                        .sumOf { it.amount },
                    country.currencyDecimals,
                )

                ProviderBillingState(
                    subscriptions = mergedSubs,
                    activeSub = activeSub,
                    pendingSub = pendingSub,
                    progress = progress,
                    platformDocs = mergedDocs,
                    openPlatformNotes = openNotes,
                    walletBalance = resolvedWallet,
                    pendingWalletCredit = pendingWalletCredit,
                    walletTransactions = mergedWalletTx,
                    settlements = mergedSettlements,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ProviderBillingState(
                subscriptions = localStore.getSubscriptions(),
                platformDocs = localStore.getPlatformDocs(),
                settlements = localStore.getSettlements(),
                walletTransactions = localStore.getWalletTransactions(),
                walletBalance = localStore.getWalletBalance(cleanTenant, cleanOwner),
            )
        }
    }

    suspend fun createSubscriptionRequest(
        ownerId: String,
        tenantId: String,
        businessName: String,
        planTier: PlanTierId,
        billingCycle: BillingCycle,
        paymentMethod: SubscriptionPaymentMethod,
        paymentReference: String,
        amountDue: Double,
        vatAmount: Double,
        country: CountrySetting,
        actionType: String = "initial",
        notes: String = "",
        userAccessToken: String?,
    ): Result<TenantSubscriptionRow> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val endsAtMs = nowMs + billingCycle.months.toLong() * 30L * TenantSubscriptionRow.DAY_MS
        val decimals = country.currencyDecimals.coerceIn(0, 3)
        val roundedAmount = SubscriptionCalculator.roundDecimals(amountDue.coerceAtLeast(0.0), decimals)
        val roundedVat = SubscriptionCalculator.roundDecimals(vatAmount.coerceAtLeast(0.0), decimals)
        val monthlyPrice = SubscriptionCalculator.getPlanMonthlyPrice(country, planTier)
        val cleanBiz = businessName.trim().replace(Regex("\\s+"), "-").take(14).ifBlank { "MUDEEF" }
        val contractRef = "SUB-$cleanBiz-${nowMs.toString().takeLast(6)}"
        val isFreeInitial = roundedAmount <= 0.0 && actionType == "initial"
        val initialStatus = if (isFreeInitial) "active" else "pending_payment"
        val paymentLinkUrl = if (!isFreeInitial && paymentMethod.isInstantOnline) {
            SubscriptionCalculator.buildSubscriptionPaymentLink(
                contractRef = contractRef,
                amount = roundedAmount,
                currency = country.currencyCode,
                gateway = country.resolvedPaymentGateway(),
                countryCode = country.countryCode,
            )
        } else {
            ""
        }

        val subId = UUID.randomUUID().toString()
        val row = TenantSubscriptionRow(
            id = subId,
            tenantId = tenantId,
            ownerId = ownerId,
            planTier = planTier,
            status = initialStatus,
            actionType = actionType,
            billingCycle = billingCycle,
            countryCode = country.countryCode,
            currencyCode = country.currencyCode,
            baseMonthlyPrice = monthlyPrice,
            monthsCount = billingCycle.months,
            cycleDiscountPct = billingCycle.discountPct,
            vatPct = country.vatPercent ?: 0.0,
            vatAmount = roundedVat,
            amount = roundedAmount,
            recognizedRevenue = if (isFreeInitial) 0.0 else 0.0,
            paymentMethod = paymentMethod.code,
            paymentReference = paymentReference.trim(),
            paymentLinkUrl = paymentLinkUrl,
            contractRef = contractRef,
            startsAtMs = nowMs,
            endsAtMs = endsAtMs,
            paidAtMs = if (isFreeInitial) nowMs else null,
            notes = notes,
            createdAtMs = nowMs,
        )

        val creds = credentialsProvider()
        val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        var savedRow = row

        if (creds.isConfigured && ownerId.isNotBlank()) {
            val api = apiServiceFactory(creds)
            val payload = buildMap<String, Any?> {
                put("id", subId)
                if (tenantId.isNotBlank()) put("tenant_id", tenantId)
                put("owner_id", ownerId)
                put("plan_tier", planTier.code)
                put("status", initialStatus)
                put("action_type", actionType)
                put("billing_cycle", billingCycle.code)
                put("country_code", country.countryCode)
                put("currency_code", country.currencyCode)
                put("base_monthly_price", monthlyPrice)
                put("months_count", billingCycle.months)
                put("cycle_discount_pct", billingCycle.discountPct)
                put("vat_pct", country.vatPercent ?: 0.0)
                put("vat_amount", roundedVat)
                put("amount", roundedAmount)
                put("recognized_revenue", 0.0)
                put("payment_method", paymentMethod.code)
                if (paymentReference.isNotBlank()) put("payment_reference", paymentReference.trim())
                if (paymentLinkUrl.isNotBlank()) put("payment_link_url", paymentLinkUrl)
                put("contract_ref", contractRef)
                put("starts_at", formatIso(nowMs))
                put("ends_at", formatIso(endsAtMs))
                if (isFreeInitial) put("paid_at", formatIso(nowMs))
                if (notes.isNotBlank()) put("notes", notes)
            }
            val res = runCatching {
                api.upsertRow("tenant_subscriptions", payload, bearer, onConflict = "id")
            }.getOrNull()
            if (res != null && res.isSuccessful) {
                res.body().orEmpty().firstOrNull()?.let { mapped ->
                    mapSubscriptionRow(mapped, country)?.let { savedRow = it }
                }
            }
        }

        localStore.upsertSubscription(savedRow)

        if (isFreeInitial) {
            postPlatformDocument(
                ownerId = ownerId,
                docType = FinancialDocType.INVOICE,
                country = country,
                businessName = businessName,
                subscriptionId = savedRow.id,
                relatedDocNumber = savedRow.contractRef,
                paymentMethod = paymentMethod.code,
                itemName = "${planTier.labelEn} (${billingCycle.labelEn})",
                amount = 0.0,
                reason = "Initial Bronze Plan activation — revenue 0",
                status = "posted",
                userAccessToken = userAccessToken,
            )
            recordSettlement(
                tenantId = tenantId,
                subscriptionId = savedRow.id,
                ownerId = ownerId,
                contractRef = savedRow.contractRef,
                planTier = planTier.code,
                country = country,
                amount = 0.0,
                paymentMethod = paymentMethod.code,
                status = "settled",
                notes = "Free Bronze initial activation",
                userAccessToken = userAccessToken,
            )
        } else {
            recordSettlement(
                tenantId = tenantId,
                subscriptionId = savedRow.id,
                ownerId = ownerId,
                contractRef = savedRow.contractRef,
                planTier = planTier.code,
                country = country,
                amount = roundedAmount,
                paymentMethod = paymentMethod.code,
                status = "pending",
                notes = "Awaiting payment confirmation (${savedRow.actionType})",
                userAccessToken = userAccessToken,
            )
        }

        Result.success(savedRow)
    }

    suspend fun recognizeSubscriptionRevenue(
        sub: TenantSubscriptionRow,
        ownerId: String,
        tenantId: String,
        businessName: String,
        country: CountrySetting,
        paymentMethod: SubscriptionPaymentMethod,
        paymentReference: String,
        settledNoteIds: List<String>,
        walletDeductionAmount: Double = 0.0,
        userAccessToken: String?,
    ): Result<TenantSubscriptionRow> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val decimals = country.currencyDecimals.coerceIn(0, 3)
        val safeWalletDeduct = SubscriptionCalculator.roundDecimals(walletDeductionAmount.coerceAtLeast(0.0), decimals)
        val netCashPaid = SubscriptionCalculator.roundDecimals((sub.amount - safeWalletDeduct).coerceAtLeast(0.0), decimals)

        // Cancel previous active subscriptions
        val updatedLocal = localStore.getSubscriptions().map { existing ->
            if (existing.id != sub.id && existing.status == "active" &&
                (existing.ownerId == ownerId || (tenantId.isNotBlank() && existing.tenantId == tenantId))
            ) {
                existing.copy(status = "cancelled")
            } else {
                existing
            }
        }
        localStore.saveSubscriptions(updatedLocal)

        val activatedSub = sub.copy(
            status = "active",
            recognizedRevenue = netCashPaid,
            paymentMethod = paymentMethod.code,
            paymentReference = paymentReference.trim().ifBlank { sub.paymentReference },
            paidAtMs = nowMs,
        )
        localStore.upsertSubscription(activatedSub)

        val currentWallet = localStore.getWalletBalance(tenantId, ownerId)
        val nextWallet = SubscriptionCalculator.roundDecimals((currentWallet - safeWalletDeduct).coerceAtLeast(0.0), decimals)
        if (safeWalletDeduct > 0.0) {
            localStore.setWalletBalance(tenantId, ownerId, nextWallet)
            val walletDebit = TenantWalletTransaction(
                id = UUID.randomUUID().toString(),
                tenantId = tenantId,
                ownerId = ownerId,
                subscriptionId = activatedSub.id,
                txType = "upgrade_wallet_debit",
                amount = safeWalletDeduct,
                balanceAfter = nextWallet,
                currencyCode = country.currencyCode,
                referenceNo = activatedSub.contractRef,
                notes = "Applied wallet credit toward ${activatedSub.planTier.labelEn}",
                status = "credited",
                createdAtMs = nowMs,
            )
            localStore.upsertWalletTransaction(walletDebit)
            syncWalletTxRemote(walletDebit, userAccessToken)
        }

        // Mark settled platform notes locally
        if (settledNoteIds.isNotEmpty()) {
            val refreshedDocs = localStore.getPlatformDocs().map { doc ->
                if (doc.id in settledNoteIds) doc.copy(status = "settled") else doc
            }
            localStore.savePlatformDocs(refreshedDocs)
        }

        val creds = credentialsProvider()
        val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        if (creds.isConfigured && ownerId.isNotBlank()) {
            val api = apiServiceFactory(creds)
            // Cancel prior active remote subs
            updatedLocal.filter { it.status == "cancelled" }.forEach { cancelled ->
                runCatching {
                    api.upsertRow(
                        "tenant_subscriptions",
                        mapOf("id" to cancelled.id, "status" to "cancelled"),
                        bearer,
                        onConflict = "id",
                    )
                }
            }
            // Activate target sub
            runCatching {
                api.upsertRow(
                    "tenant_subscriptions",
                    buildMap {
                        put("id", activatedSub.id)
                        put("owner_id", ownerId)
                        if (tenantId.isNotBlank()) put("tenant_id", tenantId)
                        put("status", "active")
                        put("recognized_revenue", netCashPaid)
                        put("payment_method", paymentMethod.code)
                        if (activatedSub.paymentReference.isNotBlank()) {
                            put("payment_reference", activatedSub.paymentReference)
                        }
                        put("paid_at", formatIso(nowMs))
                    },
                    bearer,
                    onConflict = "id",
                )
            }
            // Activate tenant + sync plan_tier & wallet
            val tenantFilterId = tenantId.ifBlank { null }
            val tenantPayload = buildMap<String, Any?> {
                if (tenantFilterId != null) put("id", tenantFilterId) else put("user_id", ownerId)
                put("plan_tier", activatedSub.planTier.code)
                put("is_active", true)
                put("status", "active")
                put("onboarding_tasks", mapOf("payment_verified" to true))
                if (safeWalletDeduct > 0.0) put("wallet_balance", nextWallet)
            }
            runCatching {
                api.upsertRow(
                    "tenants",
                    tenantPayload,
                    bearer,
                    onConflict = if (tenantFilterId != null) "id" else "user_id",
                )
            }
            // Promote user_profiles role to provider
            runCatching {
                api.upsertRow(
                    "user_profiles",
                    mapOf("id" to ownerId, "role" to "provider", "is_receiving_orders" to true),
                    bearer,
                    onConflict = "id",
                )
            }
            // Settle notes remotely
            settledNoteIds.forEach { noteId ->
                runCatching {
                    api.upsertRow(
                        "tenant_financial_documents",
                        mapOf("id" to noteId, "status" to "settled"),
                        bearer,
                        onConflict = "id",
                    )
                }
            }
        }

        // Post platform invoice & settled settlement record
        postPlatformDocument(
            ownerId = ownerId,
            docType = FinancialDocType.INVOICE,
            country = country,
            businessName = businessName,
            subscriptionId = activatedSub.id,
            relatedDocNumber = activatedSub.contractRef,
            paymentMethod = paymentMethod.code,
            itemName = "${activatedSub.planTier.labelEn} (${activatedSub.billingCycle.labelEn})",
            amount = netCashPaid,
            reason = "Subscription revenue recognized",
            status = "posted",
            userAccessToken = userAccessToken,
        )
        recordSettlement(
            tenantId = tenantId,
            subscriptionId = activatedSub.id,
            ownerId = ownerId,
            contractRef = activatedSub.contractRef,
            planTier = activatedSub.planTier.code,
            country = country,
            amount = netCashPaid,
            paymentMethod = paymentMethod.code,
            status = "settled",
            notes = "Subscription paid and activated (${activatedSub.contractRef})",
            userAccessToken = userAccessToken,
        )

        Result.success(activatedSub)
    }

    suspend fun executePlanDowngradeWithDebitNote(
        activeSub: TenantSubscriptionRow,
        targetPlan: PlanTierId,
        billingCycle: BillingCycle,
        ownerId: String,
        tenantId: String,
        businessName: String,
        country: CountrySetting,
        userAccessToken: String?,
    ): Result<DowngradeSettlementOutcome> = withContext(Dispatchers.IO) {
        val quote = SubscriptionCalculator.computeDowngradeSettlementQuote(
            country = country,
            activeSub = activeSub,
            targetPlan = targetPlan,
            billingCycle = billingCycle,
        ) ?: return@withContext Result.failure(IllegalStateException("Downgrade not eligible"))

        val nowMs = System.currentTimeMillis()
        val endsAtMs = nowMs + quote.billingCycle.months.toLong() * 30L * TenantSubscriptionRow.DAY_MS
        val isZeroPayable = quote.netPayable <= 0.0
        val newStatus = if (isZeroPayable) "active" else "pending_payment"
        val cleanBiz = businessName.trim().replace(Regex("\\s+"), "-").take(14).ifBlank { "MUDEEF" }
        val contractRef = "SUB-$cleanBiz-DWN-${nowMs.toString().takeLast(5)}"
        val newSubId = UUID.randomUUID().toString()
        val newSub = TenantSubscriptionRow(
            id = newSubId,
            tenantId = tenantId,
            ownerId = ownerId,
            planTier = targetPlan,
            status = newStatus,
            actionType = "downgrade",
            billingCycle = quote.billingCycle,
            countryCode = country.countryCode,
            currencyCode = quote.currencyCode,
            baseMonthlyPrice = SubscriptionCalculator.getPlanMonthlyPrice(country, targetPlan),
            monthsCount = quote.billingCycle.months,
            cycleDiscountPct = quote.billingCycle.discountPct,
            vatPct = country.vatPercent ?: 0.0,
            vatAmount = 0.0,
            amount = quote.netPayable,
            recognizedRevenue = if (isZeroPayable) 0.0 else 0.0,
            paymentMethod = if (isZeroPayable) "wallet_credit" else SubscriptionPaymentMethod.PAYMENT_LINK.code,
            paymentLinkUrl = if (!isZeroPayable) {
                SubscriptionCalculator.buildSubscriptionPaymentLink(
                    contractRef = contractRef,
                    amount = quote.netPayable,
                    currency = quote.currencyCode,
                    gateway = country.resolvedPaymentGateway(),
                    countryCode = country.countryCode,
                )
            } else {
                ""
            },
            contractRef = contractRef,
            startsAtMs = nowMs,
            endsAtMs = endsAtMs,
            paidAtMs = if (isZeroPayable) nowMs else null,
            notes = "Downgrade from ${activeSub.planTier.code} to ${targetPlan.code}",
            createdAtMs = nowMs,
        )

        if (isZeroPayable) {
            localStore.upsertSubscription(activeSub.copy(status = "cancelled"))
        }
        localStore.upsertSubscription(newSub)

        val debitNote = postPlatformDocument(
            ownerId = ownerId,
            docType = FinancialDocType.DEBIT_NOTE,
            country = country,
            businessName = businessName,
            subscriptionId = newSub.id,
            relatedDocNumber = activeSub.contractRef.ifBlank { newSub.contractRef },
            paymentMethod = "settlement_note",
            itemName = "Downgrade prorated adjustment (${activeSub.planTier.code} -> ${targetPlan.code})",
            amount = quote.debitNoteAmount,
            reason = "Remaining ${quote.percentRemaining}% (${quote.daysRemaining}d) settled against ${targetPlan.code}",
            status = "posted",
            userAccessToken = userAccessToken,
        )

        val settlement = recordSettlement(
            tenantId = tenantId,
            subscriptionId = newSub.id,
            ownerId = ownerId,
            contractRef = contractRef,
            planTier = targetPlan.code,
            country = country,
            amount = quote.walletCreditAfterSettlement.takeIf { it > 0.0 } ?: quote.debitNoteAmount,
            paymentMethod = "downgrade_refund",
            status = "pending",
            notes = "Downgrade settlement pending wallet credit approval (${debitNote.docNumber})",
            userAccessToken = userAccessToken,
        )

        var walletTx: TenantWalletTransaction? = null
        if (quote.walletCreditAfterSettlement > 0.0) {
            val currentBal = localStore.getWalletBalance(tenantId, ownerId)
            walletTx = TenantWalletTransaction(
                id = UUID.randomUUID().toString(),
                tenantId = tenantId,
                ownerId = ownerId,
                subscriptionId = newSub.id,
                settlementId = settlement.id,
                financialDocumentId = debitNote.id,
                txType = "downgrade_settlement_credit",
                amount = quote.walletCreditAfterSettlement,
                balanceAfter = currentBal,
                currencyCode = quote.currencyCode,
                referenceNo = debitNote.docNumber,
                notes = "Pending settlement credit from ${activeSub.planTier.code} -> ${targetPlan.code}",
                status = "pending_settlement",
                createdAtMs = nowMs,
            )
            localStore.upsertWalletTransaction(walletTx)
            syncWalletTxRemote(walletTx, userAccessToken)
        }

        val creds = credentialsProvider()
        val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        if (creds.isConfigured && ownerId.isNotBlank()) {
            val api = apiServiceFactory(creds)
            if (isZeroPayable) {
                runCatching {
                    api.upsertRow(
                        "tenant_subscriptions",
                        mapOf("id" to activeSub.id, "status" to "cancelled"),
                        bearer,
                        onConflict = "id",
                    )
                }
                val tenantFilterId = tenantId.ifBlank { null }
                runCatching {
                    api.upsertRow(
                        "tenants",
                        buildMap {
                            if (tenantFilterId != null) put("id", tenantFilterId) else put("user_id", ownerId)
                            put("plan_tier", targetPlan.code)
                            put("is_active", true)
                        },
                        bearer,
                        onConflict = if (tenantFilterId != null) "id" else "user_id",
                    )
                }
            }
            runCatching {
                api.upsertRow(
                    "tenant_subscriptions",
                    buildMap {
                        put("id", newSub.id)
                        if (tenantId.isNotBlank()) put("tenant_id", tenantId)
                        put("owner_id", ownerId)
                        put("plan_tier", targetPlan.code)
                        put("status", newStatus)
                        put("action_type", "downgrade")
                        put("billing_cycle", quote.billingCycle.code)
                        put("country_code", country.countryCode)
                        put("currency_code", quote.currencyCode)
                        put("base_monthly_price", newSub.baseMonthlyPrice)
                        put("months_count", quote.billingCycle.months)
                        put("amount", quote.netPayable)
                        put("contract_ref", contractRef)
                        put("starts_at", formatIso(nowMs))
                        put("ends_at", formatIso(endsAtMs))
                    },
                    bearer,
                    onConflict = "id",
                )
            }
        }

        Result.success(
            DowngradeSettlementOutcome(
                quote = quote,
                newSubscription = newSub,
                debitNote = debitNote,
                walletTransaction = walletTx,
            ),
        )
    }

    private suspend fun postPlatformDocument(
        ownerId: String,
        docType: FinancialDocType,
        country: CountrySetting,
        businessName: String,
        subscriptionId: String,
        relatedDocNumber: String,
        paymentMethod: String,
        itemName: String,
        amount: Double,
        reason: String,
        status: String,
        userAccessToken: String?,
    ): FinancialDocumentRow {
        val nowMs = System.currentTimeMillis()
        val year = SimpleDateFormat("yyyy", Locale.US).format(Date(nowMs))
        val suffix = (nowMs % 9000L + 1000L).toInt()
        val docNumber = "PLT-${docType.prefix}-$year-$suffix"
        val doc = FinancialDocumentRow(
            id = UUID.randomUUID().toString(),
            ownerId = ownerId,
            docNumber = docNumber,
            docType = docType,
            relatedDocNumber = relatedDocNumber,
            countryCode = country.countryCode,
            currencyCode = country.currencyCode,
            customerName = businessName,
            paymentMethod = paymentMethod,
            items = listOf(FinancialLineItem(name = itemName, qty = 1, unitPrice = amount, total = amount)),
            amount = amount,
            reason = reason,
            accountScope = "platform_admin",
            subscriptionId = subscriptionId,
            status = status,
            issuedAtMs = nowMs,
        )
        localStore.upsertPlatformDoc(doc)

        val creds = credentialsProvider()
        val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        if (creds.isConfigured && ownerId.isNotBlank()) {
            val api = apiServiceFactory(creds)
            runCatching {
                api.upsertRow(
                    "tenant_financial_documents",
                    buildMap {
                        put("id", doc.id)
                        put("owner_id", ownerId)
                        put("doc_number", doc.docNumber)
                        put("doc_type", docType.code)
                        if (relatedDocNumber.isNotBlank()) put("related_doc_number", relatedDocNumber)
                        put("country_code", country.countryCode)
                        put("currency_code", country.currencyCode)
                        put("customer_name", businessName)
                        put("payment_method", paymentMethod)
                        put("amount", amount)
                        put("reason", reason)
                        put("account_scope", "platform_admin")
                        put("subscription_id", subscriptionId)
                        put("status", status)
                        put("issued_at", formatIso(nowMs))
                    },
                    bearer,
                    onConflict = "id",
                )
            }
        }
        return doc
    }

    private suspend fun recordSettlement(
        tenantId: String,
        subscriptionId: String,
        ownerId: String,
        contractRef: String,
        planTier: String,
        country: CountrySetting,
        amount: Double,
        paymentMethod: String,
        status: String,
        notes: String,
        userAccessToken: String?,
    ): SettlementRow {
        val nowMs = System.currentTimeMillis()
        val row = SettlementRow(
            id = UUID.randomUUID().toString(),
            tenantId = tenantId,
            subscriptionId = subscriptionId,
            ownerId = ownerId,
            contractRef = contractRef,
            planTier = planTier,
            countryCode = country.countryCode,
            currencyCode = country.currencyCode,
            totalAmount = amount,
            paymentMethod = paymentMethod,
            status = status,
            notes = notes,
            settledAtMs = if (status == "settled") nowMs else null,
            createdAtMs = nowMs,
        )
        localStore.upsertSettlement(row)

        val creds = credentialsProvider()
        val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        if (creds.isConfigured && ownerId.isNotBlank()) {
            val api = apiServiceFactory(creds)
            runCatching {
                api.upsertRow(
                    "tenant_settlements",
                    buildMap {
                        put("id", row.id)
                        if (tenantId.isNotBlank()) put("tenant_id", tenantId)
                        put("subscription_id", subscriptionId)
                        put("owner_id", ownerId)
                        put("contract_ref", contractRef)
                        put("plan_tier", planTier)
                        put("country_code", country.countryCode)
                        put("currency_code", country.currencyCode)
                        put("total_amount", amount)
                        put("payment_method", paymentMethod)
                        put("status", status)
                        put("notes", notes)
                    },
                    bearer,
                    onConflict = "id",
                )
            }
        }
        return row
    }

    private suspend fun syncWalletTxRemote(tx: TenantWalletTransaction, userAccessToken: String?) {
        val creds = credentialsProvider()
        val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        if (!creds.isConfigured || tx.ownerId.isBlank()) return
        val api = apiServiceFactory(creds)
        runCatching {
            api.upsertRow(
                "tenant_wallet_transactions",
                buildMap {
                    put("id", tx.id)
                    if (tx.tenantId.isNotBlank()) put("tenant_id", tx.tenantId)
                    put("owner_id", tx.ownerId)
                    if (tx.subscriptionId.isNotBlank()) put("subscription_id", tx.subscriptionId)
                    if (tx.settlementId.isNotBlank()) put("settlement_id", tx.settlementId)
                    if (tx.financialDocumentId.isNotBlank()) put("financial_document_id", tx.financialDocumentId)
                    put("tx_type", tx.txType)
                    put("amount", tx.amount)
                    put("balance_after", tx.balanceAfter)
                    put("currency_code", tx.currencyCode)
                    if (tx.referenceNo.isNotBlank()) put("reference_no", tx.referenceNo)
                    if (tx.notes.isNotBlank()) put("notes", tx.notes)
                    put("status", tx.status)
                },
                bearer,
                onConflict = "id",
            )
        }
    }

    private fun mapSubscriptionRow(row: Map<String, Any?>, country: CountrySetting): TenantSubscriptionRow? {
        val id = str(row, "id", "uuid").ifBlank { return null }
        val startMs = parseIso(str(row, "starts_at", "created_at")) ?: System.currentTimeMillis()
        val cycle = BillingCycle.fromCode(str(row, "billing_cycle"))
        val endMs = parseIso(str(row, "ends_at"))
            ?: (startMs + cycle.months.toLong() * 30L * TenantSubscriptionRow.DAY_MS)
        return TenantSubscriptionRow(
            id = id,
            tenantId = str(row, "tenant_id"),
            ownerId = str(row, "owner_id", "user_id"),
            planTier = PlanTierId.fromCode(str(row, "plan_tier")),
            status = str(row, "status").ifBlank { "active" },
            actionType = str(row, "action_type").ifBlank { "initial" },
            billingCycle = cycle,
            countryCode = str(row, "country_code").uppercase().ifBlank { country.countryCode },
            currencyCode = str(row, "currency_code").uppercase().ifBlank { country.currencyCode },
            baseMonthlyPrice = num(row, "base_monthly_price") ?: 0.0,
            monthsCount = num(row, "months_count")?.toInt() ?: cycle.months,
            cycleDiscountPct = num(row, "cycle_discount_pct")?.toInt() ?: cycle.discountPct,
            vatPct = num(row, "vat_pct") ?: 0.0,
            vatAmount = num(row, "vat_amount") ?: 0.0,
            amount = num(row, "amount") ?: 0.0,
            recognizedRevenue = num(row, "recognized_revenue") ?: 0.0,
            paymentMethod = str(row, "payment_method").ifBlank { SubscriptionPaymentMethod.PAYMENT_LINK.code },
            paymentReference = str(row, "payment_reference"),
            paymentLinkUrl = str(row, "payment_link_url"),
            contractRef = str(row, "contract_ref"),
            startsAtMs = startMs,
            endsAtMs = endMs,
            paidAtMs = parseIso(str(row, "paid_at")),
            notes = str(row, "notes"),
            createdAtMs = parseIso(str(row, "created_at")) ?: startMs,
        )
    }

    private fun mapPlatformDocRow(row: Map<String, Any?>, fallbackCurrency: String): FinancialDocumentRow? {
        val docNumber = str(row, "doc_number").ifBlank { return null }
        val amount = num(row, "amount", "total_amount", "total") ?: 0.0
        return FinancialDocumentRow(
            id = str(row, "id", "uuid").ifBlank { docNumber },
            ownerId = str(row, "owner_id", "user_id"),
            docNumber = docNumber,
            docType = FinancialDocType.fromCode(str(row, "doc_type", "type")),
            relatedDocNumber = str(row, "related_doc_number", "reference_number"),
            countryCode = str(row, "country_code").uppercase().ifBlank { "KW" },
            currencyCode = str(row, "currency_code", "currency").uppercase().ifBlank { fallbackCurrency },
            customerName = str(row, "customer_name"),
            paymentMethod = str(row, "payment_method"),
            amount = amount,
            reason = str(row, "reason", "notes"),
            accountScope = str(row, "account_scope"),
            subscriptionId = str(row, "subscription_id"),
            status = str(row, "status").ifBlank { "posted" },
            issuedAtMs = parseIso(str(row, "issued_at", "created_at")) ?: System.currentTimeMillis(),
        )
    }

    private fun mapSettlementRow(row: Map<String, Any?>, fallbackCurrency: String): SettlementRow? {
        val id = str(row, "id", "uuid").ifBlank { return null }
        return SettlementRow(
            id = id,
            tenantId = str(row, "tenant_id"),
            subscriptionId = str(row, "subscription_id"),
            ownerId = str(row, "owner_id"),
            contractRef = str(row, "contract_ref"),
            planTier = str(row, "plan_tier").ifBlank { "bronze" },
            countryCode = str(row, "country_code").uppercase().ifBlank { "KW" },
            currencyCode = str(row, "currency_code").uppercase().ifBlank { fallbackCurrency },
            totalAmount = num(row, "total_amount", "amount") ?: 0.0,
            paymentMethod = str(row, "payment_method").ifBlank { "payment_link" },
            status = str(row, "status").ifBlank { "pending" },
            notes = str(row, "notes"),
            settledAtMs = parseIso(str(row, "settled_at")),
            createdAtMs = parseIso(str(row, "created_at")) ?: System.currentTimeMillis(),
        )
    }

    private fun mapWalletTxRow(row: Map<String, Any?>, fallbackCurrency: String): TenantWalletTransaction? {
        val id = str(row, "id", "uuid").ifBlank { return null }
        return TenantWalletTransaction(
            id = id,
            tenantId = str(row, "tenant_id"),
            ownerId = str(row, "owner_id"),
            subscriptionId = str(row, "subscription_id"),
            settlementId = str(row, "settlement_id"),
            financialDocumentId = str(row, "financial_document_id"),
            txType = str(row, "tx_type").ifBlank { "downgrade_settlement_credit" },
            amount = num(row, "amount") ?: 0.0,
            balanceAfter = num(row, "balance_after") ?: 0.0,
            currencyCode = str(row, "currency_code").uppercase().ifBlank { fallbackCurrency },
            referenceNo = str(row, "reference_no"),
            notes = str(row, "notes"),
            status = str(row, "status").ifBlank { "pending_settlement" },
            createdAtMs = parseIso(str(row, "created_at")) ?: System.currentTimeMillis(),
        )
    }

    private fun <T> mergeById(
        remote: List<T>,
        local: List<T>,
        keySelector: (T) -> String = { item ->
            when (item) {
                is TenantSubscriptionRow -> item.id
                is SettlementRow -> item.id
                is TenantWalletTransaction -> item.id
                is FinancialDocumentRow -> item.id
                else -> item.hashCode().toString()
            }
        },
    ): List<T> {
        val map = LinkedHashMap<String, T>()
        remote.forEach { map[keySelector(it)] = it }
        local.forEach { item ->
            val key = keySelector(item)
            if (!map.containsKey(key)) map[key] = item
        }
        return map.values.toList()
    }

    private fun str(row: Map<String, Any?>, vararg keys: String): String {
        for (k in keys) {
            val v = row[k]?.toString()?.trim()
            if (!v.isNullOrEmpty() && v != "null") return v
        }
        return ""
    }

    private fun num(row: Map<String, Any?>, vararg keys: String): Double? {
        for (k in keys) {
            val raw = row[k] ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> raw.toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun formatIso(epochMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(epochMs))
    }

    private fun parseIso(raw: String): Long? {
        if (raw.isBlank()) return null
        val cleaned = raw.substringBefore(".").substringBefore("+").removeSuffix("Z")
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse(cleaned)?.time
        }.getOrNull()
    }
}

data class DowngradeSettlementOutcome(
    val quote: com.example.data.model.DowngradeSettlementQuote,
    val newSubscription: TenantSubscriptionRow,
    val debitNote: FinancialDocumentRow,
    val walletTransaction: TenantWalletTransaction?,
)
