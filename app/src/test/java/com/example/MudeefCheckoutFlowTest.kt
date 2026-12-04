package com.example

import com.example.data.local.ArchivedOrderEntity
import com.example.data.model.CartItem
import com.example.data.model.CountrySetting
import com.example.data.model.MudeefMoshi
import com.example.data.model.PaymentMethodOption
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import com.example.data.model.formatCurrencyAmount
import com.example.data.model.toDomain
import com.example.data.repository.MudeefPromptAndTools
import com.example.data.repository.MudeefSessionContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MudeefCheckoutFlowTest {

    @Test
    fun `country payment methods filter properly per region`() {
        val kw = CountrySetting.kuwaitDefault()
        val kwMethods = PaymentMethodOption.forCountry(kw)
        assertTrue(kwMethods.any { it.id == "knet" })
        assertTrue(kwMethods.any { it.id == "cash" })
        assertFalse(kwMethods.any { it.id == "instapay" })

        val eg = CountrySetting(
            id = "eg",
            countryCode = "EG",
            currencyCode = "EGP",
            currencyDecimals = 2,
            paymentMethods = listOf("cash", "instapay"),
        )
        val egMethods = PaymentMethodOption.forCountry(eg)
        assertEquals(listOf("cash", "instapay"), egMethods.map { it.id })
        assertEquals("إنستاباي (InstaPay)", egMethods[1].label(preferArabic = true))
    }

    @Test
    fun `currency formatting respects country decimal precision`() {
        assertEquals("4.500 KWD", formatCurrencyAmount(4.5, decimals = 3, currency = "KWD"))
        assertEquals("125.50 SAR", formatCurrencyAmount(125.5, decimals = 2, currency = "SAR"))
        assertEquals("120 EGP", formatCurrencyAmount(120.0, decimals = 0, currency = "EGP"))
    }

    @Test
    fun `archived order entity preserves tracking payment breakdown and draft flag`() {
        val items = listOf(
            CartItem(
                itemId = "item:1",
                storeId = "1",
                storeName = "مطعم نابولي",
                name = "Margherita Pizza",
                nameAr = "بيتزا مارغريتا",
                price = 4.5,
                currency = "KWD",
                qty = 2,
            ),
        )
        val confirmedEntity = ArchivedOrderEntity(
            id = "ord-1",
            storeId = "1",
            storeName = "مطعم نابولي",
            itemsJson = MudeefMoshi.encodeCartItems(items),
            totalAmount = 10.0,
            currency = "KWD",
            customerArea = "السالمية",
            customerAddress = "السالمية، ق 4",
            status = "submitted_supabase",
            trackingNumber = "MDF-A1B2C3",
            subtotal = 9.0,
            deliveryFee = 1.0,
            paymentMethod = "knet",
            customerName = "علي محمد",
            customerPhone = "+96599887766",
            createdAt = 1_700_000_000_000L,
        )
        val domainOrder = confirmedEntity.toDomain()
        assertFalse(domainOrder.isDraft)
        assertEquals("MDF-A1B2C3", domainOrder.trackingNumber)
        assertEquals(9.0, domainOrder.subtotal, 0.001)
        assertEquals(1.0, domainOrder.deliveryFee, 0.001)
        assertEquals(10.0, domainOrder.totalAmount, 0.001)
        assertEquals("knet", domainOrder.paymentMethod)
        assertEquals(1, domainOrder.items.size)

        val draftDomain = confirmedEntity.copy(id = "ord-2", status = "archived", trackingNumber = "").toDomain()
        assertTrue(draftDomain.isDraft)
    }

    @Test
    fun `system prompt distinguishes guest and registered verification in cart flow`() {
        val guestPrompt = MudeefPromptAndTools.buildSystemPrompt(
            MudeefSessionContext(
                sessionKey = "s_guest",
                countryCode = "KW",
                lang = "ar",
                currentUser = null,
            ),
        )
        assertTrue(guestPrompt.contains("status: guest"))
        assertTrue(guestPrompt.contains("show Cart first"))

        val authedPrompt = MudeefPromptAndTools.buildSystemPrompt(
            MudeefSessionContext(
                sessionKey = "s_user",
                countryCode = "KW",
                lang = "ar",
                currentUser = UserSession(
                    userId = "u1",
                    email = "nora@mudeef.me",
                    fullName = "نورة السالم",
                    phone = "+96550001111",
                    accessToken = "tok",
                ),
                savedAddresses = listOf(
                    SavedAddress(
                        id = "a1",
                        label = "البيت",
                        area = "قرطبة",
                        block = "3",
                        street = "1",
                        house = "12",
                        isDefault = true,
                    ),
                ),
            ),
        )
        assertTrue(authedPrompt.contains("status: authenticated"))
        assertTrue(authedPrompt.contains("قرطبة"))
    }
}
