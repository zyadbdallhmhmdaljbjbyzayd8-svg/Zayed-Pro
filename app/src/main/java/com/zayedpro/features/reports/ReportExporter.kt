package com.zayedpro.features.reports

import com.zayedpro.domain.model.Customer
import com.zayedpro.domain.model.DebtTransaction
import com.zayedpro.domain.model.FinancialLedgerEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {
    fun buildCsvStatement(
        customer: Customer,
        transactions: List<DebtTransaction>,
        currencySymbol: String
    ): String {
        val summary = FinancialLedgerEngine.calculateSummary(transactions)
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder()
        // UTF-8 BOM لضمان قراءة العربية بشكل صحيح في برامج الجداول
        sb.append('\uFEFF')
        sb.appendLine("العميل,الهاتف,نوع العملية,المبلغ ($currencySymbol),التاريخ,ملاحظة")
        for (tx in transactions) {
            val dateStr = sdf.format(Date(tx.createdAtEpochMillis))
            val safeNote = tx.note.replace("\"", "\"\"")
            sb.appendLine("\"${customer.fullName}\",\"${customer.phone}\",\"${tx.type.name}\",\"${tx.amount}\",\"$dateStr\",\"$safeNote\"")
        }
        sb.appendLine()
        sb.appendLine("إجمالي الديون ($currencySymbol),${summary.totalDebts}")
        sb.appendLine("إجمالي المدفوعات ($currencySymbol),${summary.totalPayments}")
        sb.appendLine("الرصيد المتبقي ($currencySymbol),${summary.remainingBalance}")
        return sb.toString()
    }
}
