package com.zayedpro.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import com.zayedpro.domain.model.Customer
import com.zayedpro.domain.model.DebtTransaction
import com.zayedpro.domain.model.FinancialLedgerEngine
import com.zayedpro.domain.model.ReminderSettings
import com.zayedpro.domain.model.TransactionType
import com.zayedpro.domain.repository.AttachmentRepository
import com.zayedpro.domain.repository.AuthRepository
import com.zayedpro.domain.repository.CustomerRepository
import com.zayedpro.domain.repository.LedgerRepository
import com.zayedpro.domain.repository.SettingsRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirebaseAuthRepository(
    private val auth: FirebaseAuth
) : AuthRepository {
    override val currentUserId: String?
        get() = auth.currentUser?.uid

    override fun observeAuthState(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.uid)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    override suspend fun signOut() {
        auth.signOut()
    }
}

class FirebaseCustomerRepository(
    private val firestore: FirebaseFirestore
) : CustomerRepository {

    private fun customersCollection(ownerUid: String) =
        firestore.collection("users").document(ownerUid).collection("customers")

    override fun observeCustomers(ownerUid: String): Flow<List<Customer>> = callbackFlow {
        val reg = customersCollection(ownerUid)
            .orderBy("fullName", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(Customer::class.java)?.copy(id = doc.id, ownerUid = ownerUid)
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    override suspend fun upsertCustomer(ownerUid: String, customer: Customer): Result<Customer> {
        return runCatching {
            require(ownerUid.isNotBlank()) { "هوية المستخدم غير صالحة" }
            require(customer.fullName.isNotBlank()) { "اسم العميل مطلوب" }
            val docId = customer.id.ifBlank { customersCollection(ownerUid).document().id }
            val safeCustomer = customer.copy(
                id = docId,
                ownerUid = ownerUid,
                fullName = customer.fullName.trim(),
                phone = customer.phone.trim(),
                createdAtEpochMillis = if (customer.createdAtEpochMillis == 0L) System.currentTimeMillis() else customer.createdAtEpochMillis
            )
            customersCollection(ownerUid).document(docId).set(safeCustomer).await()
            safeCustomer
        }
    }

    override suspend fun deleteCustomerSafely(
        ownerUid: String,
        customerId: String,
        currentTransactions: List<DebtTransaction>
    ): Result<Unit> {
        return runCatching {
            require(ownerUid.isNotBlank() && customerId.isNotBlank()) { "بيانات الحذف غير مكتملة" }
            val customerTx = currentTransactions.filter { it.customerId == customerId }
            val balance = FinancialLedgerEngine.calculateSummary(customerTx).remainingBalance
            require(balance <= 1e-6) { "لا يمكن حذف عميل عليه رصيد متبقي غير مسدد" }
            customersCollection(ownerUid).document(customerId).delete().await()
        }
    }
}

class FirebaseLedgerRepository(
    private val firestore: FirebaseFirestore
) : LedgerRepository {

    private fun transactionsCollection(ownerUid: String) =
        firestore.collection("users").document(ownerUid).collection("transactions")

    override fun observeTransactions(ownerUid: String, customerId: String?): Flow<List<DebtTransaction>> = callbackFlow {
        var query: Query = transactionsCollection(ownerUid)
            .orderBy("createdAtEpochMillis", Query.Direction.DESCENDING)
        if (!customerId.isNullOrBlank()) {
            query = query.whereEqualTo("customerId", customerId)
        }
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val items = snap?.documents?.mapNotNull { doc ->
                doc.toObject(DebtTransaction::class.java)?.copy(id = doc.id, ownerUid = ownerUid)
            }.orEmpty()
            trySend(items)
        }
        awaitClose { reg.remove() }
    }

    override suspend fun recordDebt(ownerUid: String, transaction: DebtTransaction): Result<DebtTransaction> {
        return runCatching {
            require(ownerUid.isNotBlank()) { "هوية المستخدم غير صالحة" }
            FinancialLedgerEngine.validateNewDebt(transaction.amount, transaction.customerId).getOrThrow()
            val docId = transaction.id.ifBlank { transactionsCollection(ownerUid).document().id }
            val safeTx = transaction.copy(
                id = docId,
                ownerUid = ownerUid,
                type = TransactionType.DEBT,
                createdAtEpochMillis = if (transaction.createdAtEpochMillis == 0L) System.currentTimeMillis() else transaction.createdAtEpochMillis
            )
            firestore.runTransaction { tx ->
                tx.set(transactionsCollection(ownerUid).document(docId), safeTx)
            }.await()
            safeTx
        }
    }

    override suspend fun recordPayment(ownerUid: String, transaction: DebtTransaction): Result<DebtTransaction> {
        return runCatching {
            require(ownerUid.isNotBlank() && transaction.customerId.isNotBlank()) { "بيانات الدفعة غير مكتملة" }
            require(transaction.amount.isFinite() && transaction.amount > 0.0) { "قيمة الدفعة يجب أن تكون أكبر من الصفر" }
            val docId = transaction.id.ifBlank { transactionsCollection(ownerUid).document().id }
            val safePayment = transaction.copy(
                id = docId,
                ownerUid = ownerUid,
                type = TransactionType.PAYMENT,
                createdAtEpochMillis = if (transaction.createdAtEpochMillis == 0L) System.currentTimeMillis() else transaction.createdAtEpochMillis
            )
            val existingSnapshot = transactionsCollection(ownerUid)
                .whereEqualTo("customerId", transaction.customerId)
                .get()
                .await()

            val existing = existingSnapshot.documents.mapNotNull { doc ->
                doc.toObject(DebtTransaction::class.java)?.copy(
                    id = doc.id,
                    ownerUid = ownerUid
                )
            }

            val currentBalance =
                FinancialLedgerEngine.calculateSummary(existing).remainingBalance

            FinancialLedgerEngine.validatePayment(
                currentBalance,
                transaction.amount
            ).getOrThrow()

            firestore.runTransaction { tx ->
                tx.set(
                    transactionsCollection(ownerUid).document(docId),
                    safePayment
                )
            }.await()
            safePayment
        }
    }

    override suspend fun recordReversal(
        ownerUid: String,
        original: DebtTransaction,
        reasonNote: String
    ): Result<DebtTransaction> {
        return runCatching {
            require(ownerUid.isNotBlank()) { "هوية المستخدم غير صالحة" }
            val docId = transactionsCollection(ownerUid).document().id
            val reversal = FinancialLedgerEngine.buildReversalTransaction(
                original = original.copy(ownerUid = ownerUid),
                reversalId = docId,
                createdAtEpochMillis = System.currentTimeMillis(),
                reasonNote = reasonNote
            ).getOrThrow()
            firestore.runTransaction { tx ->
                tx.set(transactionsCollection(ownerUid).document(docId), reversal)
            }.await()
            reversal
        }
    }
}

class FirebaseAttachmentRepository(
    private val storage: FirebaseStorage
) : AttachmentRepository {
    override suspend fun uploadReceiptImage(
        ownerUid: String,
        customerId: String,
        bytes: ByteArray,
        mimeType: String
    ): Result<String> {
        return runCatching {
            require(ownerUid.isNotBlank() && customerId.isNotBlank()) { "بيانات المرفق غير مكتملة" }
            require(mimeType.startsWith("image/")) { "يُسمح برفع ملفات الصور فقط" }
            require(bytes.isNotEmpty() && bytes.size < 5 * 1024 * 1024) { "حجم الصورة يجب أن يكون أقل من 5 ميجابايت" }

            val ext = when (mimeType.lowercase()) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val path = "users/$ownerUid/attachments/$customerId/${UUID.randomUUID()}.$ext"
            val ref = storage.reference.child(path)
            ref.putBytes(bytes).await()
            ref.downloadUrl.await().toString()
        }
    }

    override suspend fun deleteAttachmentByUrl(ownerUid: String, fileUrl: String): Result<Unit> {
        return runCatching {
            require(ownerUid.isNotBlank() && fileUrl.isNotBlank()) { "رابط المرفق غير صالح" }
            val ref = storage.getReferenceFromUrl(fileUrl)
            require(ref.path.startsWith("users/$ownerUid/")) { "غير مصرح بحذف هذا المرفق" }
            ref.delete().await()
        }
    }
}

class FirebaseSettingsRepository(
    private val firestore: FirebaseFirestore
) : SettingsRepository {
    private fun settingsDoc(ownerUid: String) =
        firestore.collection("users").document(ownerUid)
            .collection("reminder_settings").document("default")

    override fun observeReminderSettings(ownerUid: String): Flow<ReminderSettings> = callbackFlow {
        val reg = settingsDoc(ownerUid).addSnapshotListener { snap, _ ->
            val settings = snap?.toObject(ReminderSettings::class.java) ?: ReminderSettings()
            trySend(settings)
        }
        awaitClose { reg.remove() }
    }

    override suspend fun saveReminderSettings(ownerUid: String, settings: ReminderSettings): Result<Unit> {
        return runCatching {
            require(ownerUid.isNotBlank()) { "هوية المستخدم غير صالحة" }
            settingsDoc(ownerUid).set(settings).await()
        }
    }
}
