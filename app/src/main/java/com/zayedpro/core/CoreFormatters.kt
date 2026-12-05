package com.zayedpro.core

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CoreFormatters {
    fun formatAmount(amount: Double, currencySymbol: String = "ر.ي"): String {
        val nf = NumberFormat.getNumberInstance(Locale("ar"))
        nf.minimumFractionDigits = 0
        nf.maximumFractionDigits = 2
        return "${nf.format(amount)} $currencySymbol"
    }

    fun formatDate(epochMillis: Long?): String {
        if (epochMillis == null || epochMillis <= 0L) return "غير محدد"
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale("ar"))
        return sdf.format(Date(epochMillis))
    }

    fun sanitizeLogMessage(raw: String?): String {
        if (raw.isNullOrBlank()) return "حدث خطأ غير متوقع"
        return raw.replace(Regex("\\d{4,}"), "****")
    }
}
