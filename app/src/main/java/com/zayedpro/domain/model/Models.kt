package com.zayedpro.domain.model

enum class TransactionType {
    DEBT,
    PAYMENT,
    REVERSAL
}

enum class ReversalTarget {
    DEBT,
    PAYMENT
}

data class Customer(
    val id: String = "",
    val ownerUid: String = "",
    val fullName: String = "",
    val phone: String = "",
    val category: String = "عام",
    val governorate: String = "",
    val city: String = "",
    val village: String = "",
    val market: String = "",
    val notes: String = "",
    val createdAtEpochMillis: Long = 0L
)

data class DebtTransaction(
    val id: String = "",
    val ownerUid: String = "",
    val customerId: String = "",
    val type: TransactionType = TransactionType.DEBT,
    val reversalTarget: ReversalTarget? = null,
    val referenceTransactionId: String? = null,
    val amount: Double = 0.0,
    val dueDateEpochMillis: Long? = null,
    val note: String = "",
    val attachmentUrl: String? = null,
    val createdAtEpochMillis: Long = 0L
)

data class ReminderSettings(
    val enabled: Boolean = true,
    val daysBeforeDue: Int = 2,
    val notifyOverdue: Boolean = true,
    val currencySymbol: String = "ر.ي"
)

data class AccountSummary(
    val totalDebts: Double,
    val totalPayments: Double,
    val remainingBalance: Double,
    val overdueAmount: Double = 0.0,
    val dueSoonAmount: Double = 0.0
)

object FinancialLedgerEngine {
    fun calculateSummary(
        transactions: List<DebtTransaction>,
        nowEpochMillis: Long = System.currentTimeMillis(),
        dueSoonWindowMillis: Long = 3L * 24 * 60 * 60 * 1000
    ): AccountSummary {
        var debts = 0.0
        var payments = 0.0

        for (tx in transactions) {
            when (tx.type) {
                TransactionType.DEBT -> debts += tx.amount
                TransactionType.PAYMENT -> payments += tx.amount
                TransactionType.REVERSAL -> {
                    when (tx.reversalTarget) {
                        ReversalTarget.PAYMENT -> payments = (payments - tx.amount).coerceAtLeast(0.0)
                        ReversalTarget.DEBT, null -> debts = (debts - tx.amount).coerceAtLeast(0.0)
                    }
                }
            }
        }

        val remaining = (debts - payments).coerceAtLeast(0.0)
        var overdue = 0.0
        var dueSoon = 0.0

        if (remaining > 0.0) {
            for (tx in transactions) {
                val due = tx.dueDateEpochMillis ?: continue
                if (tx.type == TransactionType.DEBT && tx.amount > 0.0) {
                    if (due < nowEpochMillis) {
                        overdue += tx.amount
                    } else if (due - nowEpochMillis <= dueSoonWindowMillis) {
                        dueSoon += tx.amount
                    }
                }
            }
            overdue = overdue.coerceAtMost(remaining)
            dueSoon = dueSoon.coerceAtMost((remaining - overdue).coerceAtLeast(0.0))
        }

        return AccountSummary(
            totalDebts = debts,
            totalPayments = payments,
            remainingBalance = remaining,
            overdueAmount = overdue,
            dueSoonAmount = dueSoon
        )
    }

    fun validateNewDebt(amount: Double, customerId: String): Result<Unit> {
        if (customerId.isBlank()) return Result.failure(IllegalArgumentException("يجب تحديد العميل"))
        if (!amount.isFinite() || amount <= 0.0) {
            return Result.failure(IllegalArgumentException("قيمة الدين يجب أن تكون أكبر من الصفر"))
        }
        return Result.success(Unit)
    }

    fun validatePayment(currentRemainingBalance: Double, paymentAmount: Double): Result<Unit> {
        if (!paymentAmount.isFinite() || paymentAmount <= 0.0) {
            return Result.failure(IllegalArgumentException("قيمة الدفعة يجب أن تكون أكبر من الصفر"))
        }
        if (paymentAmount > currentRemainingBalance + 1e-6) {
            return Result.failure(IllegalArgumentException("قيمة الدفعة تتجاوز الرصيد المتبقي"))
        }
        return Result.success(Unit)
    }

    fun buildReversalTransaction(
        original: DebtTransaction,
        reversalId: String,
        createdAtEpochMillis: Long,
        reasonNote: String
    ): Result<DebtTransaction> {
        if (original.type == TransactionType.REVERSAL) {
            return Result.failure(IllegalArgumentException("لا يمكن عكس قيد عكسي مباشرة"))
        }
        val target = when (original.type) {
            TransactionType.DEBT -> ReversalTarget.DEBT
            TransactionType.PAYMENT -> ReversalTarget.PAYMENT
            TransactionType.REVERSAL -> ReversalTarget.DEBT
        }
        val cleanReason = reasonNote.trim().ifEmpty { "قيد عكسي تصحيحي" }
        return Result.success(
            DebtTransaction(
                id = reversalId,
                ownerUid = original.ownerUid,
                customerId = original.customerId,
                type = TransactionType.REVERSAL,
                reversalTarget = target,
                referenceTransactionId = original.id,
                amount = original.amount,
                note = "عكس القيد #${original.id}: $cleanReason",
                createdAtEpochMillis = createdAtEpochMillis
            )
        )
    }
}
