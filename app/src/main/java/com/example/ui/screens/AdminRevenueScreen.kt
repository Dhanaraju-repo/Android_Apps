package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.itemsIndexed
import com.example.data.SampleData
import com.example.model.TransactionModel
import com.example.model.PaymentStatus
import com.example.ui.components.AdminPaginationControls
import java.text.SimpleDateFormat
import java.util.*

internal enum class RevenueReportPeriod { DAILY, MONTHLY }

internal fun buildRevenueCsv(
    transactions: List<TransactionModel>,
    period: RevenueReportPeriod,
    nowMillis: Long
): String {
    val start = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (period == RevenueReportPeriod.MONTHLY) {
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val end = (start.clone() as Calendar).apply {
        add(if (period == RevenueReportPeriod.DAILY) Calendar.DAY_OF_MONTH else Calendar.MONTH, 1)
    }
    val timestampFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val columns = listOf(
        "Transaction ID", "Date", "App ID", "User ID", "User Name", "Plan ID",
        "Plan Name", "Amount", "Discount", "Net Amount", "Payment Method", "Status"
    )
    return buildString {
        appendLine(columns.joinToString(",") { csvCell(it) })
        transactions.asSequence()
            .filter { it.timestamp >= start.timeInMillis && it.timestamp < end.timeInMillis }
            .sortedBy { it.timestamp }
            .forEach { transaction ->
                appendLine(
                    listOf(
                        transaction.id,
                        timestampFormat.format(Date(transaction.timestamp)),
                        transaction.appId,
                        transaction.userId,
                        transaction.userName,
                        transaction.planId,
                        transaction.planName,
                        transaction.amount.toString(),
                        transaction.discountAmount.toString(),
                        (transaction.amount - transaction.discountAmount).toString(),
                        transaction.paymentMethod.name,
                        transaction.status.name
                    ).joinToString(",") { csvCell(it) }
                )
            }
    }
}

private fun csvCell(value: String): String = "\"${value.replace("\"", "\"\"")}\""

@Composable
fun AdminRevenueTab() {
    val context = LocalContext.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Summary", "Transactions", "Subscriptions", "Reports")

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 8.dp,
            containerColor = Color.White,
            contentColor = Color(0xFF2563EB),
            indicator = { tabPositions ->
                if (selectedTabIndex < tabPositions.size) {
                    TabRowDefaults.Indicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = Color(0xFF2563EB),
                        height = 3.dp
                    )
                }
            },
            divider = { HorizontalDivider(color = Color(0xFFE2E8F0)) }
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTabIndex == index) Color(0xFF2563EB) else Color(0xFF64748B)
                        )
                    }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .background(Color(0xFFF8FAFC))
        ) {
            when (selectedTabIndex) {
                0 -> RevenueSummaryTab()
                1 -> RevenueTransactionsTab()
                2 -> RevenueSubscriptionsTab()
                3 -> RevenueReportsTab()
            }
        }
    }
}

@Composable
fun RevenueSummaryTab() {
    val transactions = SampleData.transactionsState
    val totalRevenue = remember(transactions.size) {
        transactions.filter { it.status == PaymentStatus.SUCCESS }.sumOf { it.amount - it.discountAmount }
    }
    val successCount = remember(transactions.size) { transactions.count { it.status == PaymentStatus.SUCCESS } }
    val failedCount = remember(transactions.size) { transactions.count { it.status == PaymentStatus.FAILED } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "Revenue Dashboard",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RevenueMetricCard(
                    title = "Total Revenue",
                    value = "₹${"%.2f".format(totalRevenue)}",
                    icon = Icons.Default.CurrencyRupee,
                    color = Color(0xFF10B981),
                    modifier = Modifier.weight(1f)
                )
                RevenueMetricCard(
                    title = "Success Payments",
                    value = "$successCount",
                    icon = Icons.Default.CheckCircle,
                    color = Color(0xFF3B82F6),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            RevenueMetricCard(
                title = "Failed Payments",
                value = "$failedCount",
                icon = Icons.Default.Cancel,
                color = Color(0xFFEF4444),
                modifier = Modifier.fillMaxWidth()
            )
        }
        
        item {
            Surface(
                color = Color(0xFFFEF2F2),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFFECACA)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFFDC2626))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Security Rule Active", fontWeight = FontWeight.Bold, color = Color(0xFF991B1B), fontSize = 13.5.sp)
                        Text("Do not manually mark payments as SUCCESS. Always verify through the payment provider.", color = Color(0xFFB91C1C), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun RevenueMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = value, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
            Text(text = title, fontSize = 12.sp, color = Color(0xFF64748B))
        }
    }
}

@Composable
fun RevenueTransactionsTab() {
    val transactions = SampleData.transactionsState
    val apps = SampleData.appsListState
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedAppFilter by remember { mutableStateOf("ALL") }
    var selectedDateFilter by remember { mutableStateOf("ALL") } // "ALL", "TODAY", "7_DAYS", "30_DAYS"
    var selectedStatusFilter by remember { mutableStateOf<PaymentStatus?>(null) }
    var selectedGatewayFilter by remember { mutableStateOf("ALL") } // "ALL", "RAZORPAY", "GOOGLE_PLAY"
    var txPage by remember { mutableIntStateOf(0) }
    var txPageSize by remember { mutableIntStateOf(25) }

    val filteredTransactions = remember(
        transactions.size,
        searchQuery,
        selectedAppFilter,
        selectedDateFilter,
        selectedStatusFilter,
        selectedGatewayFilter
    ) {
        val q = searchQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        transactions.filter { txn ->
            // Only SUCCESS and FAILED transactions (plus any active records matching filter)
            val isRelevantStatus = txn.status == PaymentStatus.SUCCESS || txn.status == PaymentStatus.FAILED || selectedStatusFilter != null
            val resolvedGateway = if (txn.id.contains("play", ignoreCase = true) || txn.id.startsWith("gpa.", ignoreCase = true)) {
                "GOOGLE_PLAY"
            } else {
                "RAZORPAY"
            }
            val matchesQuery = q.isEmpty() ||
                txn.userName.lowercase().contains(q) ||
                txn.userId.lowercase().contains(q) ||
                txn.id.lowercase().contains(q)

            val matchesApp = selectedAppFilter == "ALL" || txn.appId.equals(selectedAppFilter, ignoreCase = true)
            val matchesStatus = selectedStatusFilter == null || txn.status == selectedStatusFilter
            val matchesGateway = selectedGatewayFilter == "ALL" || resolvedGateway == selectedGatewayFilter
            val matchesDate = when (selectedDateFilter) {
                "TODAY" -> (now - txn.timestamp) <= 24L * 60 * 60 * 1000
                "7_DAYS" -> (now - txn.timestamp) <= 7L * 24 * 60 * 60 * 1000
                "30_DAYS" -> (now - txn.timestamp) <= 30L * 24 * 60 * 60 * 1000
                else -> true
            }

            isRelevantStatus && matchesQuery && matchesApp && matchesStatus && matchesGateway && matchesDate
        }
    }

    val pagedTransactions = remember(filteredTransactions.size, txPage, txPageSize) {
        val start = (txPage * txPageSize).coerceAtMost(filteredTransactions.size)
        val end = (start + txPageSize).coerceAtMost(filteredTransactions.size)
        filteredTransactions.subList(start, end)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Payment Transaction History (SUCCESS & FAILED)",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = Color(0xFF0F172A)
                    )

                    // 1. Search by Candidate Name, Gmail ID, or Transaction ID
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            txPage = 0
                        },
                        placeholder = { Text("Search by Candidate Name, Gmail ID, or Transaction ID...", fontSize = 12.5.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF64748B)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = ""; txPage = 0 }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    // 2. Payment Status & Payment Gateway Filters
                    Text("Filter by Status & Gateway", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedStatusFilter == null,
                                onClick = { selectedStatusFilter = null; txPage = 0 },
                                label = { Text("All Status", fontSize = 11.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedStatusFilter == PaymentStatus.SUCCESS,
                                onClick = {
                                    selectedStatusFilter = if (selectedStatusFilter == PaymentStatus.SUCCESS) null else PaymentStatus.SUCCESS
                                    txPage = 0
                                },
                                label = { Text("SUCCESS", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFFDCFCE7),
                                    selectedLabelColor = Color(0xFF15803D)
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedStatusFilter == PaymentStatus.FAILED,
                                onClick = {
                                    selectedStatusFilter = if (selectedStatusFilter == PaymentStatus.FAILED) null else PaymentStatus.FAILED
                                    txPage = 0
                                },
                                label = { Text("FAILED", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFFFEE2E2),
                                    selectedLabelColor = Color(0xFFB91C1C)
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedGatewayFilter == "ALL",
                                onClick = { selectedGatewayFilter = "ALL"; txPage = 0 },
                                label = { Text("All Gateways", fontSize = 11.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedGatewayFilter == "RAZORPAY",
                                onClick = {
                                    selectedGatewayFilter = if (selectedGatewayFilter == "RAZORPAY") "ALL" else "RAZORPAY"
                                    txPage = 0
                                },
                                label = { Text("Razorpay", fontSize = 11.sp) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedGatewayFilter == "GOOGLE_PLAY",
                                onClick = {
                                    selectedGatewayFilter = if (selectedGatewayFilter == "GOOGLE_PLAY") "ALL" else "GOOGLE_PLAY"
                                    txPage = 0
                                },
                                label = { Text("Google Play", fontSize = 11.sp) }
                            )
                        }
                    }

                    // 3. Date Range Filter
                    Text("Filter by Date", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(
                            "ALL" to "All Dates",
                            "TODAY" to "Today",
                            "7_DAYS" to "Last 7 Days",
                            "30_DAYS" to "Last 30 Days"
                        ).forEach { (key, label) ->
                            item {
                                FilterChip(
                                    selected = selectedDateFilter == key,
                                    onClick = { selectedDateFilter = key; txPage = 0 },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    // 4. App Filter
                    Text("Filter by App", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedAppFilter == "ALL",
                                onClick = { selectedAppFilter = "ALL"; txPage = 0 },
                                label = { Text("All Apps", fontSize = 11.sp) }
                            )
                        }
                        items(apps, key = { it.id }) { app ->
                            FilterChip(
                                selected = selectedAppFilter.equals(app.id, ignoreCase = true),
                                onClick = {
                                    selectedAppFilter = if (selectedAppFilter.equals(app.id, ignoreCase = true)) "ALL" else app.id
                                    txPage = 0
                                },
                                label = { Text(app.shortName, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        }

        item {
            AdminPaginationControls(
                currentPage = txPage,
                totalItems = filteredTransactions.size,
                pageSize = txPageSize,
                onPageChange = { txPage = it },
                onPageSizeChange = {
                    txPageSize = it
                    txPage = 0
                }
            )
        }

        if (filteredTransactions.isEmpty()) {
            item {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                        Text("No transactions match the selected filters.", color = Color(0xFF64748B), fontSize = 13.sp)
                    }
                }
            }
        }

        itemsIndexed(
            items = pagedTransactions,
            key = { index, txn -> "${txPage}_${index}_${txn.id}" }
        ) { _, txn ->
            val resolvedAppName = apps.find { it.id.equals(txn.appId, ignoreCase = true) }?.name ?: txn.appId.uppercase()
            val resolvedGatewayLabel = if (txn.id.contains("play", ignoreCase = true) || txn.id.startsWith("gpa.", ignoreCase = true)) {
                "Google Play"
            } else {
                "Razorpay"
            }
            val isSuccess = txn.status == PaymentStatus.SUCCESS
            val statusLabel = if (isSuccess) "SUCCESS" else "FAILED"
            val statusColor = if (isSuccess) Color(0xFF10B981) else Color(0xFFEF4444)
            val netPayable = (txn.amount - txn.discountAmount).coerceAtLeast(0.0)

            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (isSuccess) Color(0xFFD1FAE5) else Color(0xFFFECACA)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Header Row: 8. Transaction ID & 9. Payment Status (SUCCESS - Green, FAILED - Red)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = Color(0xFF475569),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Transaction ID: ${txn.id}",
                                fontWeight = FontWeight.Black,
                                fontSize = 12.5.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            color = statusColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = statusLabel,
                                color = statusColor,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    // Details Grid showing all 9 required fields clearly
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "1. Candidate Name: ${txn.userName.ifBlank { "Aspirant Candidate" }}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E293B)
                            )
                            Text(
                                text = "2. Gmail ID: ${txn.userId}",
                                fontSize = 12.sp,
                                color = Color(0xFF334155)
                            )
                            Text(
                                text = "3. Date & Time: ${dateFormat.format(Date(txn.timestamp))}",
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B)
                            )
                            Text(
                                text = "4. App Name: $resolvedAppName",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF2563EB)
                            )
                        }

                        Column(
                            modifier = Modifier.padding(start = 8.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "5. Plan: ${txn.planName}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "7. Gateway: $resolvedGatewayLabel",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0284C7)
                            )
                            Text(
                                text = "6. Amount: ₹${"%.2f".format(netPayable)}",
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                color = statusColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RevenueSubscriptionsTab() {
    val transactions = SampleData.transactionsState.filter { it.status == PaymentStatus.SUCCESS }
    val allPlans by com.example.data.SubscriptionRepository.plans.collectAsState()
    val plans = remember(allPlans) { allPlans.filter { !it.isSoftDeleted }.sortedBy { it.displayOrder } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Revenue by Plan", fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
        }
        items(plans, key = { it.storageKey() }) { plan ->
            val planTxns = transactions.filter {
                it.planId == plan.id || it.planName.equals(plan.name, ignoreCase = true)
            }
            val totalRevenue = planTxns.sumOf { it.amount - it.discountAmount }
            
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(plan.name, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${planTxns.size} Purchases", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                    Text("₹${"%.2f".format(totalRevenue)}", fontWeight = FontWeight.Black, color = Color(0xFF10B981))
                }
            }
        }
    }
}


@Composable
fun RevenueReportsTab() {
    val context = LocalContext.current
    var pendingCsv by remember { mutableStateOf<String?>(null) }
    val createCsvDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val report = pendingCsv
        pendingCsv = null
        if (uri != null && report != null) {
            val result = runCatching {
                val output = context.contentResolver.openOutputStream(uri)
                    ?: error("Unable to open the selected file")
                output.use { it.write(report.toByteArray(Charsets.UTF_8)) }
            }
            Toast.makeText(
                context,
                if (result.isSuccess) "Revenue CSV saved" else "Unable to save revenue CSV",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun export(period: RevenueReportPeriod) {
        val now = System.currentTimeMillis()
        pendingCsv = buildRevenueCsv(SampleData.transactionsState.toList(), period, now)
        val dateStamp = SimpleDateFormat(
            if (period == RevenueReportPeriod.DAILY) "yyyyMMdd" else "yyyyMM",
            Locale.US
        ).format(Date(now))
        val prefix = if (period == RevenueReportPeriod.DAILY) "daily" else "monthly"
        createCsvDocument.launch("$prefix-revenue-$dateStamp.csv")
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Export Reports", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Save daily or monthly transaction reports as CSV for accounting and tax purposes.", color = Color(0xFF64748B), fontSize = 14.sp)
        
        Button(
            onClick = { export(RevenueReportPeriod.DAILY) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Description, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Export Daily Report")
        }
        
        Button(
            onClick = { export(RevenueReportPeriod.MONTHLY) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Description, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Export Monthly Report")
        }
    }
}
