package com.zayedpro.features.reports

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.zayedpro.core.CoreFormatters
import com.zayedpro.domain.model.Customer
import com.zayedpro.domain.model.DebtTransaction
import com.zayedpro.domain.model.FinancialLedgerEngine
import java.io.File
import java.io.FileOutputStream

object StatementReportBuilder {

    fun buildTextSummary(
        customer: Customer,
        transactions: List<DebtTransaction>,
        currencySymbol: String
    ): String {
        val summary = FinancialLedgerEngine.calculateSummary(transactions)
        val location = listOf(customer.governorate, customer.city, customer.village, customer.market)
            .filter { it.isNotBlank() }
            .joinToString(" - ")

        return buildString {
            appendLine("كشف حساب — Zayed Pro")
            appendLine("العميل: ${customer.fullName}")
            if (customer.phone.isNotBlank()) appendLine("الهاتف: ${customer.phone}")
            if (location.isNotBlank()) appendLine("الموقع: $location")
            appendLine("إجمالي الديون: ${CoreFormatters.formatAmount(summary.totalDebts, currencySymbol)}")
            appendLine("إجمالي المدفوعات: ${CoreFormatters.formatAmount(summary.totalPayments, currencySymbol)}")
            appendLine("الرصيد المتبقي: ${CoreFormatters.formatAmount(summary.remainingBalance, currencySymbol)}")
            appendLine("عدد العمليات: ${transactions.size}")
        }
    }

    fun exportStatementPdf(
        context: Context,
        customer: Customer,
        transactions: List<DebtTransaction>,
        currencySymbol: String
    ): Result<File> {
        return runCatching {
            val summary = FinancialLedgerEngine.calculateSummary(transactions)
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val titlePaint = Paint().apply {
                textSize = 18f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val bodyPaint = Paint().apply {
                textSize = 13f
                textAlign = Paint.Align.RIGHT
            }

            val rightX = 555f
            var y = 60f
            canvas.drawText("Zayed Pro - كشف حساب العميل", rightX, y, titlePaint)
            y += 32f
            canvas.drawText("الاسم: ${customer.fullName}", rightX, y, bodyPaint)
            y += 22f
            canvas.drawText("الهاتف: ${customer.phone}", rightX, y, bodyPaint)
            y += 26f
            canvas.drawText("إجمالي الديون: ${CoreFormatters.formatAmount(summary.totalDebts, currencySymbol)}", rightX, y, bodyPaint)
            y += 22f
            canvas.drawText("إجمالي المدفوعات: ${CoreFormatters.formatAmount(summary.totalPayments, currencySymbol)}", rightX, y, bodyPaint)
            y += 22f
            canvas.drawText("الرصيد المتبقي: ${CoreFormatters.formatAmount(summary.remainingBalance, currencySymbol)}", rightX, y, bodyPaint)
            y += 30f

            for (tx in transactions.take(25)) {
                if (y > 790f) break
                val line = "${tx.type.name} | ${CoreFormatters.formatAmount(tx.amount, currencySymbol)} | ${CoreFormatters.formatDate(tx.createdAtEpochMillis)} | ${tx.note}"
                canvas.drawText(line.take(90), rightX, y, bodyPaint)
                y += 20f
            }

            doc.finishPage(page)
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val file = File(reportsDir, "statement_${customer.id.ifBlank { "customer" }}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()
            file
        }
    }
}
