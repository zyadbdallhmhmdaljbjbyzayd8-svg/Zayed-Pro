package com.zayedpro

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.zayedpro.core.CoreFormatters
import com.zayedpro.data.worker.ReminderScheduler
import com.zayedpro.domain.model.Customer
import com.zayedpro.domain.model.DebtTransaction
import com.zayedpro.domain.model.FinancialLedgerEngine
import com.zayedpro.domain.model.ReminderSettings
import com.zayedpro.domain.model.TransactionType
import com.zayedpro.domain.usecase.BuildCustomerStatementUseCase
import com.zayedpro.domain.usecase.RecordDebtUseCase
import com.zayedpro.domain.usecase.RecordPaymentUseCase
import com.zayedpro.domain.usecase.SearchCustomersUseCase
import com.zayedpro.features.reports.ReportExporter
import com.zayedpro.features.reports.StatementReportBuilder
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReminderScheduler.scheduleDailyCheck(this)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ZayedProCompleteScreen()
                }
            }
        }
    }
}

@Composable
fun ZayedProCompleteScreen() {
    val context = LocalContext.current
    val customers = remember { mutableStateListOf<Customer>() }
    val transactions = remember { mutableStateListOf<DebtTransaction>() }
    var settings by remember { mutableStateOf(ReminderSettings()) }

    var activeTab by remember { mutableStateOf("dashboard") }
    var selectedCustomerId by remember { mutableStateOf<String?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var governorate by remember { mutableStateOf("") }
    var market by remember { mutableStateOf("") }

    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var currencyInput by remember { mutableStateOf(settings.currencySymbol) }
    var statusMessage by remember { mutableStateOf("جاهز لإدارة العملاء والديون والمدفوعات والتقارير") }

    val searchUseCase = remember { SearchCustomersUseCase() }
    val statementUseCase = remember {
        BuildCustomerStatementUseCase(
            object : com.zayedpro.domain.repository.CustomerRepository {
                override fun observeCustomers(ownerUid: String) = kotlinx.coroutines.flow.flowOf(customers.toList())
                override suspend fun upsertCustomer(ownerUid: String, customer: Customer) = Result.success(customer)
                override suspend fun deleteCustomerSafely(
                    ownerUid: String,
                    customerId: String,
                    currentTransactions: List<DebtTransaction>
                ) = Result.success(Unit)
            }
        )
    }

    val overallSummary = FinancialLedgerEngine.calculateSummary(transactions)
    val filteredCustomers = searchUseCase(customers, searchQuery)
    val currentCustomer = customers.firstOrNull { it.id == selectedCustomerId } ?: customers.firstOrNull()
    val currentStatement = currentCustomer?.let { statementUseCase.build(it, transactions) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Zayed Pro — إدارة العملاء والديون",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { activeTab = "dashboard" }, modifier = Modifier.weight(1f)) { Text("الرئيسية") }
            Button(onClick = { activeTab = "customers" }, modifier = Modifier.weight(1f)) { Text("العملاء") }
            Button(onClick = { activeTab = "ledger" }, modifier = Modifier.weight(1f)) { Text("العمليات") }
            Button(onClick = { activeTab = "reports" }, modifier = Modifier.weight(1f)) { Text("التقارير") }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("العملاء: ${customers.size} | المتأخرات: ${CoreFormatters.formatAmount(overallSummary.overdueAmount, settings.currencySymbol)}")
                Text("إجمالي الديون: ${CoreFormatters.formatAmount(overallSummary.totalDebts, settings.currencySymbol)}")
                Text("إجمالي المدفوعات: ${CoreFormatters.formatAmount(overallSummary.totalPayments, settings.currencySymbol)}")
                Text("الرصيد المتبقي: ${CoreFormatters.formatAmount(overallSummary.remainingBalance, settings.currencySymbol)}", fontWeight = FontWeight.Bold)
            }
        }

        Text(text = statusMessage, style = MaterialTheme.typography.bodyMedium)

        when (activeTab) {
            "customers" -> {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("بحث بالاسم أو الهاتف أو الموقع") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("اسم العميل") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("رقم الهاتف") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = governorate,
                        onValueChange = { governorate = it },
                        label = { Text("المحافظة") },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = market,
                    onValueChange = { market = it },
                    label = { Text("السوق أو الحي") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (fullName.isBlank()) {
                            statusMessage = "يرجى إدخال اسم العميل"
                        } else {
                            val newCustomer = Customer(
                                id = UUID.randomUUID().toString(),
                                fullName = fullName.trim(),
                                phone = phone.trim(),
                                governorate = governorate.trim(),
                                market = market.trim(),
                                createdAtEpochMillis = System.currentTimeMillis()
                            )
                            customers.add(0, newCustomer)
                            selectedCustomerId = newCustomer.id
                            fullName = ""
                            phone = ""
                            governorate = ""
                            market = ""
                            statusMessage = "تمت إضافة العميل: ${newCustomer.fullName}"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("حفظ العميل")
                }

                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(filteredCustomers, key = { it.id }) { item ->
                        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.fullName, fontWeight = FontWeight.Bold)
                                    if (item.phone.isNotBlank()) Text("هاتف: ${item.phone}")
                                    if (item.governorate.isNotBlank() || item.market.isNotBlank()) {
                                        Text("${item.governorate} - ${item.market}")
                                    }
                                }
                                OutlinedButton(onClick = {
                                    selectedCustomerId = item.id
                                    activeTab = "ledger"
                                }) {
                                    Text("كشف/عملية")
                                }
                            }
                        }
                    }
                }
            }

            "ledger" -> {
                val targetCustomer = currentCustomer
                val targetBalance = currentStatement?.summary?.remainingBalance ?: overallSummary.remainingBalance
                Text(
                    text = "العميل النشط: ${targetCustomer?.fullName ?: "غير محدد"} | رصيد العميل: ${CoreFormatters.formatAmount(targetBalance, settings.currencySymbol)}",
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("المبلغ") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("ملاحظة / بيان العملية") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val cid = targetCustomer?.id ?: "default-customer"
                            val amt = amountInput.toDoubleOrNull() ?: -1.0
                            val check = FinancialLedgerEngine.validateNewDebt(amt, cid)
                            if (check.isFailure) {
                                statusMessage = check.exceptionOrNull()?.message ?: "خطأ في تسجيل الدين"
                            } else {
                                transactions.add(
                                    0,
                                    DebtTransaction(
                                        id = UUID.randomUUID().toString(),
                                        customerId = cid,
                                        type = TransactionType.DEBT,
                                        amount = amt,
                                        note = noteInput.trim(),
                                        createdAtEpochMillis = System.currentTimeMillis()
                                    )
                                )
                                amountInput = ""
                                noteInput = ""
                                statusMessage = "تم تسجيل الدين بنجاح"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("تسجيل دين") }

                    Button(
                        onClick = {
                            val cid = targetCustomer?.id ?: "default-customer"
                            val amt = amountInput.toDoubleOrNull() ?: -1.0
                            val check = FinancialLedgerEngine.validatePayment(targetBalance, amt)
                            if (check.isFailure) {
                                statusMessage = check.exceptionOrNull()?.message ?: "خطأ في تسجيل الدفعة"
                            } else {
                                transactions.add(
                                    0,
                                    DebtTransaction(
                                        id = UUID.randomUUID().toString(),
                                        customerId = cid,
                                        type = TransactionType.PAYMENT,
                                        amount = amt,
                                        note = noteInput.trim(),
                                        createdAtEpochMillis = System.currentTimeMillis()
                                    )
                                )
                                amountInput = ""
                                noteInput = ""
                                statusMessage = "تم تسجيل الدفعة بنجاح"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("تسجيل دفعة") }
                }

                Spacer(modifier = Modifier.height(4.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(transactions, key = { it.id }) { tx ->
                        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${tx.type.name}: ${CoreFormatters.formatAmount(tx.amount, settings.currencySymbol)}", fontWeight = FontWeight.Bold)
                                    if (tx.note.isNotBlank()) Text(tx.note)
                                    Text(CoreFormatters.formatDate(tx.createdAtEpochMillis))
                                }
                                if (tx.type != TransactionType.REVERSAL) {
                                    OutlinedButton(onClick = {
                                        val rev = FinancialLedgerEngine.buildReversalTransaction(
                                            original = tx,
                                            reversalId = UUID.randomUUID().toString(),
                                            createdAtEpochMillis = System.currentTimeMillis(),
                                            reasonNote = "تصحيح قيد"
                                        ).getOrNull()
                                        if (rev != null) {
                                            transactions.add(0, rev)
                                            statusMessage = "تم إنشاء قيد عكسي دون حذف السجل الأصلي"
                                        }
                                    }) {
                                        Text("قيد عكسي")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "reports" -> {
                val targetCustomer = currentCustomer ?: Customer(id = "default", fullName = "عميل عام", phone = "")
                val customerTx = transactions.filter { it.customerId == targetCustomer.id }
                val summaryText = StatementReportBuilder.buildTextSummary(targetCustomer, customerTx, settings.currencySymbol)
                val csvText = ReportExporter.buildCsvStatement(targetCustomer, customerTx, settings.currencySymbol)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val pdfResult = StatementReportBuilder.exportStatementPdf(context, targetCustomer, customerTx, settings.currencySymbol)
                            statusMessage = if (pdfResult.isSuccess) {
                                "تم تصدير ملف PDF: ${pdfResult.getOrNull()?.name}"
                            } else {
                                "تعذر تصدير PDF: ${CoreFormatters.sanitizeLogMessage(pdfResult.exceptionOrNull()?.message)}"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("تصدير PDF") }

                    Button(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "$summaryText\n\nCSV:\n$csvText")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "مشاركة كشف الحساب"))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("مشاركة التقرير") }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = summaryText,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            else -> {
                OutlinedTextField(
                    value = currencyInput,
                    onValueChange = { currencyInput = it },
                    label = { Text("رمز العملة (مثل: ر.ي أو ر.س)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val cleanCurrency = currencyInput.trim().ifEmpty { "ر.ي" }
                        settings = settings.copy(currencySymbol = cleanCurrency)
                        statusMessage = "تم حفظ إعدادات العملة والتنبيهات"
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("حفظ الإعدادات")
                }
            }
        }
    }
}
