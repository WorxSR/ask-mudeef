package com.example.ui.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateFormatters {
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val priceFormat = DecimalFormat("#,##0.##")

    fun formatSyncTime(timestamp: Long?): String {
        if (timestamp == null) return "—"
        return timeFormat.format(Date(timestamp))
    }

    fun formatPrice(price: Double?, currency: String): String? {
        if (price == null) return null
        return "${priceFormat.format(price)} $currency"
    }

    fun formatRating(rating: Double?): String? {
        if (rating == null) return null
        return String.format(Locale.US, "%.1f", rating)
    }
}
