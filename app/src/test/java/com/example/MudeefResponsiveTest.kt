package com.example

import androidx.compose.ui.unit.dp
import com.example.data.model.CountrySetting
import com.example.data.remote.SupabaseRecordMapper
import com.example.ui.theme.MudeefResponsive
import com.example.ui.theme.MudeefWindowWidthClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MudeefResponsiveTest {

    @Test
    fun `ultra narrow and compact phones use bottom bar and single column`() {
        val seMetrics = MudeefResponsive.metrics(maxWidth = 320.dp, maxHeight = 568.dp)
        assertEquals(MudeefWindowWidthClass.COMPACT_NARROW, seMetrics.widthClass)
        assertTrue(seMetrics.isNarrowPhone)
        assertTrue(seMetrics.isUltraNarrowPhone)
        assertFalse(seMetrics.isTablet)
        assertFalse(seMetrics.useNavigationRail)
        assertEquals(1, seMetrics.exploreColumns)
        assertEquals(1, seMetrics.chatMatchedItemColumns)

        val iphone15Metrics = MudeefResponsive.metrics(maxWidth = 393.dp, maxHeight = 852.dp)
        assertEquals(MudeefWindowWidthClass.COMPACT_NARROW, iphone15Metrics.widthClass)
        assertTrue(iphone15Metrics.isNarrowPhone)
        assertFalse(iphone15Metrics.isUltraNarrowPhone)
        assertFalse(iphone15Metrics.isTablet)
        assertFalse(iphone15Metrics.useNavigationRail)
        assertEquals(1, iphone15Metrics.exploreColumns)

        val proMaxMetrics = MudeefResponsive.metrics(maxWidth = 430.dp, maxHeight = 932.dp)
        assertEquals(MudeefWindowWidthClass.COMPACT, proMaxMetrics.widthClass)
        assertFalse(proMaxMetrics.isNarrowPhone)
        assertFalse(proMaxMetrics.isTablet)
        assertFalse(proMaxMetrics.useNavigationRail)
        assertEquals(1, proMaxMetrics.exploreColumns)
    }

    @Test
    fun `tablets and landscape viewports enable navigation rail and distinguish true tablets`() {
        val portraitTablet = MudeefResponsive.metrics(maxWidth = 768.dp, maxHeight = 1024.dp)
        assertEquals(MudeefWindowWidthClass.MEDIUM, portraitTablet.widthClass)
        assertTrue(portraitTablet.useNavigationRail)
        assertTrue(portraitTablet.isTabletOrLandscape)
        assertTrue(portraitTablet.isTablet)
        assertFalse(portraitTablet.isExpanded)
        assertEquals(2, portraitTablet.exploreColumns)
        assertEquals(2, portraitTablet.chatMatchedItemColumns)

        val landscapeTablet = MudeefResponsive.metrics(maxWidth = 1194.dp, maxHeight = 834.dp)
        assertEquals(MudeefWindowWidthClass.EXPANDED, landscapeTablet.widthClass)
        assertTrue(landscapeTablet.useNavigationRail)
        assertTrue(landscapeTablet.isTablet)
        assertTrue(landscapeTablet.isExpanded)
        assertEquals(3, landscapeTablet.exploreColumns)
        assertEquals(2, landscapeTablet.chatMatchedItemColumns)

        val landscapePhone = MudeefResponsive.metrics(maxWidth = 844.dp, maxHeight = 390.dp)
        assertTrue(landscapePhone.useNavigationRail)
        assertTrue(landscapePhone.isShortHeight)
        assertFalse(landscapePhone.isTablet)
    }

    @Test
    fun `country setting resolves custom partner url or defaults to mudeef me`() {
        val defaultKw = CountrySetting.kuwaitDefault()
        assertEquals("https://mudeef.me", defaultKw.resolvePartnerUrl())

        val saCustom = SupabaseRecordMapper.mapCountrySettingRow(
            mapOf(
                "country_code" to "SA",
                "establishment_url" to "https://mudeef.me/partner?country=SA",
            ),
        )!!
        assertEquals("https://mudeef.me/partner?country=SA", saCustom.resolvePartnerUrl())
        assertFalse(saCustom.extraSettings.containsKey("establishment_url"))
    }
}
