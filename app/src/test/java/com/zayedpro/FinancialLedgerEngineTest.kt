package com.zayedpro

import com.zayedpro.domain.model.Customer
import com.zayedpro.domain.model.DebtTransaction
import com.zayedpro.domain.model.FinancialLedgerEngine
import com.zayedpro.domain.model.ReversalTarget
import com.zayedpro.domain.model.TransactionType
import com.zayedpro.features.reports.ReportExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialLedgerEngineTest {

    @Test
    fun `partial payments and debt calculation remain accurate`() {
        val txs = listOf(
            DebtTransaction(id = "1", customerId = "c1", type = TransactionType.DEBT, amount = 1000.0, createdAtEpochMillis = 100L),
            DebtTransaction(id = "2", customerId = "c1", type = TransactionType.PAYMENT, amount = 400.0, createdAtEpochMillis = 200L),
            DebtTransaction(id = "3", customerId = "c1", type = TransactionType.PAYMENT, amount = 250.0, createdAtEpochMillis = 300L)
        )
        val summary = FinancialLedgerEngine.calculateSummary(txs)
        assertEquals(1000.0, summary.totalDebts, 0.001)
        assertEquals(650.0, summary.totalPayments, 0.001)
        assertEquals(350.0, summary.remainingBalance, 0.001)
    }

    @Test
    fun `overpayment is rejected`() {
        val result = FinancialLedgerEngine.validatePayment(currentRemainingBalance = 200.0, paymentAmount = 201.0)
        assertTrue(result.isFailure)
    }

    @Test
    fun `reversal balances original debt without deleting history`() {
        val originalDebt = DebtTransaction(
            id = "d1",
            ownerUid = "u1",
            customerId = "c1",
            type = TransactionType.DEBT,
            amount = 500.0,
            createdAtEpochMillis = 100L
        )
        val reversal = FinancialLedgerEngine.buildReversalTransaction(
            original = originalDebt,
            reversalId = "r1",
            createdAtEpochMillis = 200L,
            reasonNote = "خطأ في الإدخال"
        ).getOrThrow()

        assertEquals(TransactionType.REVERSAL, reversal.type)
        assertEquals(ReversalTarget.DEBT, reversal.reversalTarget)
        assertEquals("d1", reversal.referenceTransactionId)

        val summary = FinancialLedgerEngine.calculateSummary(listOf(originalDebt, reversal))
        assertEquals(0.0, summary.remainingBalance, 0.001)
    }

    @Test
    fun `csv statement contains totals and customer data`() {
        val customer = Customer(id = "c1", fullName = "عميل اختبار", phone = "770000000")
        val txs = listOf(
            DebtTransaction(id = "1", customerId = "c1", type = TransactionType.DEBT, amount = 300.0, createdAtEpochMillis = 1000L)
        )
        val csv = ReportExporter.buildCsvStatement(customer, txs, "ر.ي")
        assertTrue(csv.contains("عميل اختبار"))
        assertTrue(csv.contains("300.0"))
    }
}
