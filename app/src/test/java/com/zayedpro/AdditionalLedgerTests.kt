package com.zayedpro

import com.zayedpro.domain.model.Customer
import com.zayedpro.domain.model.DebtTransaction
import com.zayedpro.domain.model.FinancialLedgerEngine
import com.zayedpro.domain.usecase.SearchCustomersUseCase
import com.zayedpro.features.reports.StatementReportBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdditionalLedgerTests {

    @Test
    fun `search customers matches name or phone`() {
        val search = SearchCustomersUseCase()
        val list = listOf(
            Customer(id = "1", fullName = "طارق الجبجبي", phone = "771234567"),
            Customer(id = "2", fullName = "سالم باعباد", phone = "739876543")
        )
        assertEquals(1, search(list, "طارق").size)
        assertEquals(1, search(list, "739").size)
    }

    @Test
    fun `statement summary includes balance and customer name`() {
        val customer = Customer(id = "c1", fullName = "أحمد صالح", phone = "770000111")
        val text = StatementReportBuilder.buildTextSummary(customer, emptyList(), "ر.ي")
        assertTrue(text.contains("أحمد صالح"))
        assertTrue(text.contains("0"))
    }

    @Test
    fun `negative or zero debt is rejected`() {
        val check = FinancialLedgerEngine.validateNewDebt(amount = 0.0, customerId = "c1")
        assertTrue(check.isFailure)
    }
}
