package com.zayedpro.domain.model

enum class TransactionType {
    DEBT,
    PAYMENT,
    REVERSAL
}

data class Customer(
    val id: String,
    val ownerUid: String,
    val fullName: String,
    val phone: String,
    val category: String = "عام",
    val governorate: String = "",
    val city: String = "",
    val village: String = "",
    val market: String = "",
    val notes: String = ""
)

data class DebtTransaction(
    val id: String,
    val ownerUid: String,
    val customerId: String,
    val type: TransactionType,
    val amount: Double,
    val referenceTransactionId: String? = null,
    val dueDateEpochMillis: Long? = null,
    val note: String = "",
    val attachmentUrl: String? = null,
    val createdAtEpochMillis: Long
)

data class AccountSummary(
    val totalDebts: Double,
    val totalPayments: Double,
    val remainingBalance: Double
)

object FinancialLedgerCalculator {
    fun calculateSummary(transactions: List<DebtTransaction>): AccountSummary {
        var debts = 0.0
        var payments = 0.0

        for (tx in transactions) {
            when (tx.type) {
                TransactionType.DEBT -> debts += tx.amount
                TransactionType.PAYMENT -> payments += tx.amount
                TransactionType.REVERSAL -> {
                    if (tx.note.contains("PAYMENT_REVERSAL")) {
                        payments = (payments - tx.amount).coerceAtLeast(0.0)
                    } else {
                        debts = (debts - tx.amount).coerceAtLeast(0.0)
                    }
                }
            }
        }

        val remaining = (debts - payments).coerceAtLeast(0.0)
        return AccountSummary(
            totalDebts = debts,
            totalPayments = payments,
            remainingBalance = remaining
        )
    }

    fun validatePayment(currentRemainingBalance: Double, paymentAmount: Double): Result<Unit> {
        if (paymentAmount <= 0.0 || paymentAmount.isNaN() || paymentAmount.isInfinite()) {
            return Result.failure(IllegalArgumentException("قيمة الدفعة يجب أن تكون أكبر من الصفر"))
        }
        if (paymentAmount > currentRemainingBalance + 1e-6) {
            return Result.failure(IllegalArgumentException("قيمة الدفعة تتجاوز الرصيد المتبقي"))
        }
        return Result.success(Unit)
    }
}
