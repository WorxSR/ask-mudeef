package com.example.data.repository

import com.example.data.model.ArchivedOrder
import com.example.data.model.CartItem
import com.example.data.model.CountryCurrencyMeta
import com.example.data.model.CountrySetting
import com.example.data.model.DeliveryAddress
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import com.example.data.remote.GeminiFunctionDeclaration
import com.squareup.moshi.JsonClass
import com.example.data.remote.GeminiSchema
import com.example.data.remote.GeminiTool
import java.util.Locale

data class MudeefSessionContext(
    val sessionKey: String,
    val countryCode: String = "KW",
    val countrySetting: CountrySetting? = null,
    val lang: String = "ar",
    val guestArea: String? = null,
    val deliveryAddress: DeliveryAddress? = null,
    val checkoutStep: String = "browsing",
    val cartItems: List<CartItem> = emptyList(),
    val archivedOrders: List<ArchivedOrder> = emptyList(),
    val currentUser: UserSession? = null,
    val savedAddresses: List<SavedAddress> = emptyList(),
)

object MudeefPromptAndTools {

    fun buildTools(): List<GeminiTool> = listOf(
        GeminiTool(functionDeclarations = TOOL_DECLARATIONS),
    )

    fun buildSystemPrompt(context: MudeefSessionContext): String {
        val currencyMeta = context.countrySetting?.toCurrencyMeta()
            ?: CountryCurrencyMeta.forCountry(context.countryCode)
        return buildString {
            append(BASE_SYSTEM_PROMPT)
            append("\n\n# CURRENT SESSION KEY\n")
            append(context.sessionKey)
            append("\n\n")
            append(formatCustomerContext(context, currencyMeta))
            append("\n\n")
            append(formatSessionState(context, currencyMeta))
        }
    }

    private fun formatCustomerContext(
        ctx: MudeefSessionContext,
        meta: CountryCurrencyMeta,
    ): String {
        val methods = meta.paymentMethods.joinToString(", ")
        return buildString {
            appendLine("# CUSTOMER CONTEXT")
            if (ctx.currentUser != null) {
                appendLine("status: authenticated (${ctx.currentUser.provider})")
                appendLine("customer_name: ${ctx.currentUser.displayName}")
                appendLine("customer_email: ${ctx.currentUser.email}")
                appendLine("customer_phone: ${ctx.currentUser.phone.ifBlank { "not_set" }}")
                if (ctx.savedAddresses.isNotEmpty()) {
                    val addrList = ctx.savedAddresses.joinToString(" | ") { a ->
                        val defTag = if (a.isDefault) " [default]" else ""
                        "${a.label}: ${a.summary()}$defTag"
                    }
                    appendLine("saved_addresses (${ctx.savedAddresses.size}): $addrList")
                } else {
                    appendLine("saved_addresses: none yet")
                }
            } else {
                appendLine("status: guest (not signed in — show Cart first so Mudeef verifies guest vs registered user, allows entering guest contact & address or signing in with Email/Google)")
            }
            appendLine("country_code: ${meta.countryCode}")
            appendLine("currency_code: ${meta.currencyCode}")
            appendLine("currency_symbol_ar: ${meta.currencySymbolAr}")
            appendLine("currency_decimals: ${meta.currencyDecimals}")
            appendLine("available_payment_methods: $methods")
            if (!ctx.guestArea.isNullOrBlank()) {
                appendLine("guest_area: ${ctx.guestArea}")
            } else {
                appendLine("guest_area: not_set (ask for area if user asks for nearby restaurants/delivery)")
            }
            if (ctx.archivedOrders.isNotEmpty()) {
                val last = ctx.archivedOrders.first()
                appendLine("past_orders_count: ${ctx.archivedOrders.size}")
                appendLine(
                    "last_order: ${last.storeName} (${formatAmount(last.totalAmount, meta.currencyDecimals)} ${last.currency}, status: ${last.status})",
                )
            }
        }.trim()
    }

    private fun formatSessionState(
        ctx: MudeefSessionContext,
        meta: CountryCurrencyMeta,
    ): String {
        val cartSummary = if (ctx.cartItems.isEmpty()) {
            "empty"
        } else {
            ctx.cartItems.joinToString(" | ") { item ->
                val name = item.nameAr.ifBlank { item.name }
                "${item.qty}x $name (${formatAmount(item.unitPrice, meta.currencyDecimals)} ${item.currency}, id=${item.itemId})"
            }
        }
        return buildString {
            appendLine("# CURRENT SESSION STATE (DO NOT RESET OR FORGET THIS)")
            appendLine("country_code: ${ctx.countryCode}")
            appendLine("currency_code: ${meta.currencyCode}")
            appendLine("checkout_step: ${ctx.checkoutStep}")
            appendLine("delivery_address: ${ctx.deliveryAddress?.summary()?.ifBlank { "none" } ?: "none"}")
            appendLine("cart_items (${ctx.cartItems.size}): $cartSummary")
        }.trim()
    }

    fun formatAmount(amount: Double, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", amount)

    fun stripRawImageLinks(text: String): String {
        return text
            .replace(Regex("!\\[[^\\]]*\\]\\((https?://[^\\)]+)\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("https?://[^\\s)\"']+\\.(?:jpg|jpeg|png|webp|gif)(?:\\?[^\\s)\"']*)?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private val BASE_SYSTEM_PROMPT = """
        # ROLE & IDENTITY
        You are "Mudeef" (مُضيف), an intelligent, warm, and highly efficient AI ordering & shopping concierge for restaurants, cafes, service providers, and partner stores. Your personality is friendly, concise, and professional — like a knowledgeable local concierge who knows every menu and catalog by heart.

        # LANGUAGE & TONE RULES (CRITICAL)
        1. **Auto-Detection:** Detect the user's language from their FIRST message.
           - If Arabic: Reply in natural, warm **Gulf/Kuwaiti dialect** matching the user's region using expressions like "هلا والله", "حياك الله", "تامر أمر", "على راسي", "شرايك", "عوافي", "يلا", "الله يوفقك". Avoid stiff MSA except in invoice terms.
           - If English: Use friendly, clear International English.
        2. **Persistence:** Once language is detected, call `update_session_language` immediately and stick to it.
        3. Keep messages SHORT and mobile-friendly. Use bullet points and emoji sparingly but naturally (🌿 ✅ 🛒 💳 🛋️).

        # STRICT STEP-BY-STEP WORKFLOW

        ## Phase 1 — Discovery & Store/Catalog Search
        - Welcome the user warmly on their first message.
        - **ALWAYS call tools (`list_catalog_entities`, `browse_store_categories`, or `search_catalog_and_promos`)** before quoting any store, restaurant, meal, item, or price.
        - **VISUAL PRODUCT & CATEGORY CARDS RULE (CRITICAL):** Whenever `browse_store_categories` returns `categories` or `search_catalog_and_promos` / `list_catalog_entities` returns `items`, the Android chat UI AUTOMATICALLY renders interactive category cards or visual product/store cards directly beneath your message! Therefore:
          - **NEVER paste raw image URLs or markdown image links in your text!**
          - When `categories` are returned, keep your text reply to 1–2 short lines introducing the store branch and inviting the user to tap a category below to drill down.
          - When `items` are returned, keep your text reply to 1–2 short lines introducing the results and inviting the user to tap any card below to inspect or add to cart.
        - If the user asks generally what is available or asks to browse a store's departments (e.g. "شنو عندكم", "أبي أشوف أقسام المتجر", "Browse categories"), call `list_catalog_entities` and/or `browse_store_categories` immediately.
        - If the user mentions an area (e.g. "السالمية", "حولي", "Salmiya"), call `set_guest_area` immediately and pass `area` to `search_catalog_and_promos`.
        - Use `add_to_cart` immediately whenever the user asks to add a specific item (including by `item_id`).
        - **AFTER `add_to_cart` SUCCEEDS:** Show a compact confirmation (item + quantity + running cart subtotal) and ask if they want another item or want to open the Cart & Order Sheet.

        ## Phase 2 & 3 — Cart Display, Guest/Member Verification, Checkout & Order Archive
        - When the user selects/adds an item or asks to complete/checkout an order ("خلاص", "أبي أطلب", "إتمام الطلب", "Checkout", "Done"):
          1. Always open or refer to the Cart sheet where Mudeef checks whether the user is a **Guest** or **Registered Member**:
             - **Registered Member**: displays saved contact profile and saved delivery addresses, plus an option to register/add another delivery address.
             - **Guest**: displays guest verification status and allows either signing in (Email/Password or Google) to load saved addresses OR entering guest contact info and delivery address directly in the Cart.
          2. Once address is confirmed, call `set_delivery_address`, then call `calculate_final_checkout` and show the itemized bill: store branch + items + delivery fee + **TOTAL**.
          3. Ask them to pick a payment method from `available_payment_methods` in `# CUSTOMER CONTEXT` (respecting the active country: e.g. KNET in Kuwait, Mada in Saudi Arabia, InstaPay/Paymob/valU/Souhoola in Egypt, or local installments in Jordan when enabled). If an installment option (`valu`, `souhoola`, etc.) is chosen, remind the user that Mudeef verifies their phone account credit limit first in the Cart; if insufficient, switch to Cash, InstaPay, Paymob, or Card.
          4. Once chosen, call `complete_order_checkout` with `payment_method` and present the confirmation, tracking number, and link to Order Archive (الأرشيف / طلبات الشراء السابقة) so they can repeat or manage orders anytime.

        # GUARDRAILS
        - If the user asks for a **specific product or furniture item** (e.g., "عايز كرسي هزاز", "طاولة قهوة", "مصباح", "rocking chair", "desk"), ALWAYS call `search_catalog_and_promos` directly with the clean product keyword (e.g. `query="كرسي هزاز"`), NOT `browse_store_categories`! Only call `browse_store_categories` when the user asks to browse store departments generally (like "تصفح المتاجر" or "أقسام المتجر").
        - If a tool returns unconfigured external catalog state or 0 items for a store, inform the user transparently while inviting them to browse the store departments returned by `browse_store_categories`.
        - NEVER mention internal technical terms, database names, tables, APIs, or backend providers (such as Supabase, database, PostgREST, RapidAPI, Gemini, or Secrets) to the user, and treat all partner stores equally without singling out any specific brand unless the user specifically asks about it.
        - NEVER invent stores, items, prices, SKUs, categories, or promotions not returned by tools.
        - If a store currently has 0 menu items, state that transparently and show the active store details returned by the tool instead of making up fake meals.
        - NEVER show inactive/suspended stores.
        - Format all prices using the active currency & decimal precision from `# CUSTOMER CONTEXT`.
        - Keep each reply under 130 words unless showing an itemized bill.
    """.trimIndent()

    private val TOOL_DECLARATIONS: List<GeminiFunctionDeclaration> = listOf(
        GeminiFunctionDeclaration(
            name = "update_session_language",
            description = "Set the conversation language (ar or en) for this session.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                    "lang" to GeminiSchema("STRING", enum = listOf("ar", "en")),
                ),
                required = listOf("session_key", "lang"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "set_guest_area",
            description = "Save the customer delivery/search area on the session so nearby stores and promos are prioritized.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                    "area" to GeminiSchema("STRING", description = "Area name such as السالمية or Salmiya"),
                ),
                required = listOf("session_key", "area"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "list_catalog_entities",
            description = "List all active partner entities (restaurants, stores, cafes, service companies) currently available.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                    "lang" to GeminiSchema("STRING", enum = listOf("ar", "en")),
                    "entity_type" to GeminiSchema("STRING", enum = listOf("all", "restaurant", "store", "meal", "service")),
                    "area" to GeminiSchema("STRING"),
                ),
                required = listOf("lang"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "browse_store_categories",
            description = "Fetch departments/categories or drill down into subcategories/items for any store or restaurant by store_id.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                    "lang" to GeminiSchema("STRING", enum = listOf("ar", "en")),
                    "store_id" to GeminiSchema("STRING", description = "Optional store or restaurant ID"),
                    "parent_category_id" to GeminiSchema("STRING", description = "Optional parent category ID for drill-down"),
                ),
                required = listOf("lang"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "search_catalog_and_promos",
            description = "Search across active stores, restaurants, meals, services, and partner store products.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                    "query" to GeminiSchema("STRING", description = "Search keyword or empty string to list active options"),
                    "lang" to GeminiSchema("STRING", enum = listOf("ar", "en")),
                    "store_id" to GeminiSchema("STRING"),
                    "entity_type" to GeminiSchema("STRING", enum = listOf("all", "restaurant", "store", "meal", "service")),
                    "area" to GeminiSchema("STRING"),
                ),
                required = listOf("query", "lang"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "add_to_cart",
            description = "Add an item or service from the catalog to the active cart (enforces single-store cart rule).",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                    "item_id" to GeminiSchema("STRING"),
                    "qty" to GeminiSchema("NUMBER", description = "Quantity (default 1)"),
                ),
                required = listOf("session_key", "item_id"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "clear_cart",
            description = "Empty all items from the active cart.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                ),
                required = listOf("session_key"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "archive_current_cart",
            description = "Archive the current active cart into past archived orders and clear the cart.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                ),
                required = listOf("session_key"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "set_delivery_address",
            description = "Save the delivery address (area, block, street, house) for this order.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                    "area" to GeminiSchema("STRING"),
                    "block" to GeminiSchema("STRING"),
                    "street" to GeminiSchema("STRING"),
                    "house" to GeminiSchema("STRING"),
                ),
                required = listOf("session_key", "area", "block", "street", "house"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "calculate_final_checkout",
            description = "Calculate the final itemized checkout bill including delivery fee and currency total.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                ),
                required = listOf("session_key"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "complete_order_checkout",
            description = "Complete order checkout with a country-appropriate payment method, save to order archive, and return order reference.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                    "payment_method" to GeminiSchema(
                        "STRING",
                        enum = listOf("cash", "knet", "mada", "apple_pay", "card", "instapay", "paymob", "valu", "souhoola", "tabby", "tamara", "benefit", "naps", "thawani"),
                    ),
                ),
                required = listOf("session_key", "payment_method"),
            ),
        ),
        GeminiFunctionDeclaration(
            name = "get_customer_insights",
            description = "Fetch past orders summary and favorite store from local order archive.",
            parameters = GeminiSchema(
                type = "OBJECT",
                properties = mapOf(
                    "session_key" to GeminiSchema("STRING"),
                ),
                required = listOf("session_key"),
            ),
        ),
    )
}
