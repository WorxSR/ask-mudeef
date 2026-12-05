package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.MudeefMoshi
import com.example.data.model.SettlementRow
import com.example.data.model.TenantSubscriptionRow
import com.example.data.model.TenantWalletTransaction
import com.squareup.moshi.Types

class SubscriptionLocalStore(context: Context? = null) {
    private val prefs: SharedPreferences? = context?.applicationContext
        ?.getSharedPreferences("mudeef_billing_store_v1", Context.MODE_PRIVATE)

    private var memSubs: MutableList<TenantSubscriptionRow> = mutableListOf()
    private var memDocs: MutableList<FinancialDocumentRow> = mutableListOf()
    private var memSettlements: MutableList<SettlementRow> = mutableListOf()
    private var memWalletTx: MutableList<TenantWalletTransaction> = mutableListOf()
    private var memWalletBalances: MutableMap<String, Double> = mutableMapOf()

    private val subsAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, TenantSubscriptionRow::class.java)
        MudeefMoshi.instance.adapter<List<TenantSubscriptionRow>>(type)
    }
    private val docsAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, FinancialDocumentRow::class.java)
        MudeefMoshi.instance.adapter<List<FinancialDocumentRow>>(type)
    }
    private val settlementsAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, SettlementRow::class.java)
        MudeefMoshi.instance.adapter<List<SettlementRow>>(type)
    }
    private val walletTxAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, TenantWalletTransaction::class.java)
        MudeefMoshi.instance.adapter<List<TenantWalletTransaction>>(type)
    }
    private val walletBalAdapter by lazy {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Double::class.javaObjectType)
        MudeefMoshi.instance.adapter<Map<String, Double>>(type)
    }

    @Synchronized
    fun getSubscriptions(): List<TenantSubscriptionRow> {
        val raw = prefs?.getString(KEY_SUBS, null)
        if (!raw.isNullOrBlank()) {
            runCatching { subsAdapter.fromJson(raw) }.getOrNull()?.let { return it }
        }
        return memSubs.toList()
    }

    @Synchronized
    fun upsertSubscription(row: TenantSubscriptionRow) {
        val list = getSubscriptions().filterNot { it.id == row.id }.toMutableList()
        list.add(0, row)
        saveSubscriptions(list)
    }

    @Synchronized
    fun saveSubscriptions(rows: List<TenantSubscriptionRow>) {
        memSubs = rows.toMutableList()
        prefs?.edit()?.putString(KEY_SUBS, subsAdapter.toJson(rows))?.apply()
    }

    @Synchronized
    fun getPlatformDocs(): List<FinancialDocumentRow> {
        val raw = prefs?.getString(KEY_PLATFORM_DOCS, null)
        if (!raw.isNullOrBlank()) {
            runCatching { docsAdapter.fromJson(raw) }.getOrNull()?.let { return it }
        }
        return memDocs.toList()
    }

    @Synchronized
    fun upsertPlatformDoc(doc: FinancialDocumentRow) {
        val list = getPlatformDocs().filterNot { it.id == doc.id || it.docNumber == doc.docNumber }.toMutableList()
        list.add(0, doc)
        savePlatformDocs(list)
    }

    @Synchronized
    fun savePlatformDocs(rows: List<FinancialDocumentRow>) {
        memDocs = rows.toMutableList()
        prefs?.edit()?.putString(KEY_PLATFORM_DOCS, docsAdapter.toJson(rows))?.apply()
    }

    @Synchronized
    fun getSettlements(): List<SettlementRow> {
        val raw = prefs?.getString(KEY_SETTLEMENTS, null)
        if (!raw.isNullOrBlank()) {
            runCatching { settlementsAdapter.fromJson(raw) }.getOrNull()?.let { return it }
        }
        return memSettlements.toList()
    }

    @Synchronized
    fun upsertSettlement(row: SettlementRow) {
        val list = getSettlements().filterNot { it.id == row.id }.toMutableList()
        list.add(0, row)
        saveSettlements(list)
    }

    @Synchronized
    fun saveSettlements(rows: List<SettlementRow>) {
        memSettlements = rows.toMutableList()
        prefs?.edit()?.putString(KEY_SETTLEMENTS, settlementsAdapter.toJson(rows))?.apply()
    }

    @Synchronized
    fun getWalletTransactions(): List<TenantWalletTransaction> {
        val raw = prefs?.getString(KEY_WALLET_TX, null)
        if (!raw.isNullOrBlank()) {
            runCatching { walletTxAdapter.fromJson(raw) }.getOrNull()?.let { return it }
        }
        return memWalletTx.toList()
    }

    @Synchronized
    fun upsertWalletTransaction(tx: TenantWalletTransaction) {
        val list = getWalletTransactions().filterNot { it.id == tx.id }.toMutableList()
        list.add(0, tx)
        saveWalletTransactions(list)
    }

    @Synchronized
    fun saveWalletTransactions(rows: List<TenantWalletTransaction>) {
        memWalletTx = rows.toMutableList()
        prefs?.edit()?.putString(KEY_WALLET_TX, walletTxAdapter.toJson(rows))?.apply()
    }

    @Synchronized
    fun getWalletBalance(tenantId: String, ownerId: String): Double {
        val map = loadWalletBalanceMap()
        if (tenantId.isNotBlank() && map.containsKey(tenantId)) return map[tenantId] ?: 0.0
        if (ownerId.isNotBlank() && map.containsKey(ownerId)) return map[ownerId] ?: 0.0
        return 0.0
    }

    @Synchronized
    fun setWalletBalance(tenantId: String, ownerId: String, balance: Double) {
        val map = loadWalletBalanceMap().toMutableMap()
        val safe = balance.coerceAtLeast(0.0)
        if (tenantId.isNotBlank()) map[tenantId] = safe
        if (ownerId.isNotBlank()) map[ownerId] = safe
        memWalletBalances = map
        prefs?.edit()?.putString(KEY_WALLET_BAL, walletBalAdapter.toJson(map))?.apply()
    }

    private fun loadWalletBalanceMap(): Map<String, Double> {
        val raw = prefs?.getString(KEY_WALLET_BAL, null)
        if (!raw.isNullOrBlank()) {
            runCatching { walletBalAdapter.fromJson(raw) }.getOrNull()?.let { return it }
        }
        return memWalletBalances.toMap()
    }

    companion object {
        private const val KEY_SUBS = "subs_json"
        private const val KEY_PLATFORM_DOCS = "platform_docs_json"
        private const val KEY_SETTLEMENTS = "settlements_json"
        private const val KEY_WALLET_TX = "wallet_tx_json"
        private const val KEY_WALLET_BAL = "wallet_bal_json"
    }
}
