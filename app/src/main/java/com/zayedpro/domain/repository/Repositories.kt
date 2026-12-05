package com.zayedpro.domain.repository

import com.zayedpro.domain.model.AccountSummary
import com.zayedpro.domain.model.Customer
import com.zayedpro.domain.model.DebtTransaction
import com.zayedpro.domain.model.ReminderSettings
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUserId: String?
    fun observeAuthState(): Flow<String?>
    suspend fun signOut()
}

interface CustomerRepository {
    fun observeCustomers(ownerUid: String): Flow<List<Customer>>
    suspend fun upsertCustomer(ownerUid: String, customer: Customer): Result<Customer>
    suspend fun deleteCustomerSafely(ownerUid: String, customerId: String, currentTransactions: List<DebtTransaction>): Result<Unit>
}

interface LedgerRepository {
    fun observeTransactions(ownerUid: String, customerId: String? = null): Flow<List<DebtTransaction>>
    suspend fun recordDebt(ownerUid: String, transaction: DebtTransaction): Result<DebtTransaction>
    suspend fun recordPayment(ownerUid: String, transaction: DebtTransaction): Result<DebtTransaction>
    suspend fun recordReversal(ownerUid: String, original: DebtTransaction, reasonNote: String): Result<DebtTransaction>
}

interface AttachmentRepository {
    suspend fun uploadReceiptImage(ownerUid: String, customerId: String, bytes: ByteArray, mimeType: String): Result<String>
    suspend fun deleteAttachmentByUrl(ownerUid: String, fileUrl: String): Result<Unit>
}

interface SettingsRepository {
    fun observeReminderSettings(ownerUid: String): Flow<ReminderSettings>
    suspend fun saveReminderSettings(ownerUid: String, settings: ReminderSettings): Result<Unit>
}

data class DashboardMetrics(
    val customersCount: Int,
    val summary: AccountSummary
)
