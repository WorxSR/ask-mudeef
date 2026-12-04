package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class MudeefWindowWidthClass {
    COMPACT_NARROW,
    COMPACT,
    MEDIUM,
    EXPANDED,
}

@Immutable
data class MudeefLayoutMetrics(
    val widthClass: MudeefWindowWidthClass,
    val isNarrowPhone: Boolean,
    val isUltraNarrowPhone: Boolean,
    val isTabletOrLandscape: Boolean,
    val isTablet: Boolean,
    val isExpanded: Boolean,
    val isShortHeight: Boolean,
    val useNavigationRail: Boolean,
    val horizontalPadding: Dp,
    val headerHorizontalPadding: Dp,
    val headerPillSpacing: Dp,
    val exploreColumns: Int,
    val chatMatchedItemColumns: Int,
    val chatMaxContentWidth: Dp,
    val exploreMaxContentWidth: Dp,
    val userBubbleMaxWidth: Dp,
    val authMaxWidth: Dp,
)

/**
 * Computes responsive layout breakpoints and spacing across small phones (e.g. 320-390dp),
 * standard phones, landscape phones, and tablets.
 */
object MudeefResponsive {
    fun metrics(maxWidth: Dp, maxHeight: Dp): MudeefLayoutMetrics {
        val widthClass = when {
            maxWidth < 400.dp -> MudeefWindowWidthClass.COMPACT_NARROW
            maxWidth < 600.dp -> MudeefWindowWidthClass.COMPACT
            maxWidth < 840.dp -> MudeefWindowWidthClass.MEDIUM
            else -> MudeefWindowWidthClass.EXPANDED
        }
        val isNarrowPhone = maxWidth < 400.dp
        val isUltraNarrowPhone = maxWidth < 370.dp
        val isTabletOrLandscape = maxWidth >= 600.dp
        val isTablet = minOf(maxWidth, maxHeight) >= 600.dp
        val isExpanded = maxWidth >= 840.dp
        val isShortHeight = maxHeight < 520.dp

        val horizontalPadding = when (widthClass) {
            MudeefWindowWidthClass.COMPACT_NARROW -> 12.dp
            MudeefWindowWidthClass.COMPACT -> 18.dp
            MudeefWindowWidthClass.MEDIUM -> 24.dp
            MudeefWindowWidthClass.EXPANDED -> 28.dp
        }
        val exploreColumns = when {
            maxWidth >= 960.dp -> 3
            maxWidth >= 600.dp -> 2
            else -> 1
        }
        val chatMatchedItemColumns = if (maxWidth >= 620.dp) 2 else 1
        val chatMaxContentWidth = when (widthClass) {
            MudeefWindowWidthClass.COMPACT_NARROW, MudeefWindowWidthClass.COMPACT -> Dp.Unspecified
            MudeefWindowWidthClass.MEDIUM -> 740.dp
            MudeefWindowWidthClass.EXPANDED -> 880.dp
        }
        val exploreMaxContentWidth = if (isTabletOrLandscape) 1200.dp else Dp.Unspecified
        val userBubbleMaxWidth = (maxWidth * 0.80f).coerceIn(220.dp, 460.dp)
        val authMaxWidth = if (isTabletOrLandscape) 540.dp else 520.dp

        return MudeefLayoutMetrics(
            widthClass = widthClass,
            isNarrowPhone = isNarrowPhone,
            isUltraNarrowPhone = isUltraNarrowPhone,
            isTabletOrLandscape = isTabletOrLandscape,
            isTablet = isTablet,
            isExpanded = isExpanded,
            isShortHeight = isShortHeight,
            useNavigationRail = isTabletOrLandscape,
            horizontalPadding = horizontalPadding,
            headerHorizontalPadding = if (isNarrowPhone) 12.dp else 18.dp,
            headerPillSpacing = if (isNarrowPhone) 4.dp else 6.dp,
            exploreColumns = exploreColumns,
            chatMatchedItemColumns = chatMatchedItemColumns,
            chatMaxContentWidth = chatMaxContentWidth,
            exploreMaxContentWidth = exploreMaxContentWidth,
            userBubbleMaxWidth = userBubbleMaxWidth,
            authMaxWidth = authMaxWidth,
        )
    }
}
