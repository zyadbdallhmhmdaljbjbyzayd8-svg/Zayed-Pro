package com.zayedpro.domain.usecase

import com.zayedpro.domain.model.AccountSummary
import com.zayedpro.domain.model.Customer
import com.zayedpro.domain.model.DebtTransaction
import com.zayedpro.domain.model.FinancialLedgerEngine
import com.zayedpro.domain.model.TransactionType
import com.zayedpro.domain.repository.CustomerRepository
import com.zayedpro.domain.repository.LedgerRepository

class SearchCustomersUseCase {
    operator fun invoke(customers: List<Customer>, query: String, categoryFilter: String = "الكل"): List<Customer> {
        val q = query.trim().lowercase()
        return customers.filter { customer ->
            val matchesCategory = categoryFilter == "الكل" || customer.category == categoryFilter
            val matchesQuery = q.isEmpty() ||
                customer.fullName.lowercase().contains(q) ||
                customer.phone.lowercase().contains(q) ||
                customer.governorate.lowercase().contains(q) ||
                customer.market.lowercase().contains(q)
            matchesCategory && matchesQuery
        }
    }
}

class RecordDebtUseCase(private val ledgerRepository: LedgerRepository) {
    suspend operator fun invoke(
        ownerUid: String,
        customerId: String,
        amount: Double,
        dueDateEpochMillis: Long?,
        note: String,
        attachmentUrl: String? = null
    ): Result<DebtTransaction> {
        val validation = FinancialLedgerEngine.validateNewDebt(amount, customerId)
        if (validation.isFailure) {
            return Result.failure(validation.exceptionOrNull()!!)
        }
        val tx = DebtTransaction(
            ownerUid = ownerUid,
            customerId = customerId,
            type = TransactionType.DEBT,
            amount = amount,
            dueDateEpochMillis = dueDateEpochMillis,
            note = note.trim(),
            attachmentUrl = attachmentUrl,
            createdAtEpochMillis = System.currentTimeMillis()
        )
        return ledgerRepository.recordDebt(ownerUid, tx)
    }
}

class RecordPaymentUseCase(private val ledgerRepository: LedgerRepository) {
    suspend operator fun invoke(
        ownerUid: String,
        customerId: String,
        currentRemainingBalance: Double,
        paymentAmount: Double,
        note: String
    ): Result<DebtTransaction> {
        val validation = FinancialLedgerEngine.validatePayment(currentRemainingBalance, paymentAmount)
        if (validation.isFailure) {
            return Result.failure(validation.exceptionOrNull()!!)
        }
        val tx = DebtTransaction(
            ownerUid = ownerUid,
            customerId = customerId,
            type = TransactionType.PAYMENT,
            amount = paymentAmount,
            note = note.trim(),
            createdAtEpochMillis = System.currentTimeMillis()
        )
        return ledgerRepository.recordPayment(ownerUid, tx)
    }
}

class ReverseTransactionUseCase(private val ledgerRepository: LedgerRepository) {
    suspend operator fun invoke(
        ownerUid: String,
        original: DebtTransaction,
        reasonNote: String
    ): Result<DebtTransaction> {
        return ledgerRepository.recordReversal(ownerUid, original, reasonNote)
    }
}

class BuildCustomerStatementUseCase(private val customerRepository: CustomerRepository) {
    data class CustomerStatement(
        val customer: Customer,
        val summary: AccountSummary,
        val transactions: List<DebtTransaction>
    )

    fun build(customer: Customer, allTransactions: List<DebtTransaction>): CustomerStatement {
        val customerTx = allTransactions
            .filter { it.customerId == customer.id }
            .sortedByDescending { it.createdAtEpochMillis }
        val summary = FinancialLedgerEngine.calculateSummary(customerTx)
        return CustomerStatement(
            customer = customer,
            summary = summary,
            transactions = customerTx
        )
    }
}
