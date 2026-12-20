package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.QuestionReportModel
import androidx.compose.foundation.lazy.itemsIndexed
import com.example.ui.components.AdminPaginationControls
import com.example.ui.components.AppBadgeChip
import com.example.ui.components.AppSpecificContextBar
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AdminQuestionReportsTab() {
    var selectedAppId by remember { mutableStateOf(SampleData.currentActiveAppId.value) }

    val allReports = SampleData.questionReportsState
    // Strict App Isolation: Filter reports strictly by selectedAppId (memoized)
    val appReports = remember(allReports.size, selectedAppId) {
        allReports.filter { it.appId == selectedAppId }.reversed()
    }
    var reportPage by remember(selectedAppId) { mutableIntStateOf(0) }
    var reportPageSize by remember { mutableIntStateOf(25) }
    val pagedReports = remember(appReports, reportPage, reportPageSize) {
        val start = (reportPage * reportPageSize).coerceAtMost(appReports.size)
        val end = (start + reportPageSize).coerceAtMost(appReports.size)
        appReports.subList(start, end)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // App Selector Context Bar (Mandatory Requirement 11)
        item {
            AppSpecificContextBar(
                selectedAppId = selectedAppId,
                onAppSelected = { newAppId ->
                    selectedAppId = newAppId
                    SampleData.setActiveApp(newAppId, preserveAdminSession = true)
                }
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Question Reports & Flags",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "Review and address problematic questions reported by users in this app",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
        }

        if (appReports.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            "No pending question reports for ${SampleData.appsListState.find { it.id == selectedAppId }?.name ?: "this app"}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }
        } else {
            item {
                AdminPaginationControls(
                    currentPage = reportPage,
                    totalItems = appReports.size,
                    pageSize = reportPageSize,
                    onPageChange = { reportPage = it },
                    onPageSizeChange = {
                        reportPageSize = it
                        reportPage = 0
                    }
                )
            }
            itemsIndexed(
                items = pagedReports,
                key = { index, report -> "${reportPage}_${index}_${report.id}" }
            ) { _, report ->
                ReportCard(report)
            }
        }
    }
}

@Composable
private fun ReportCard(report: QuestionReportModel) {
    val dateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    val dateStr = dateFormat.format(Date(report.reportedAt))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header: Status, App Badge and Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                ) {
                    Surface(
                        color = Color(0xFFFEE2E2),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = report.status,
                                color = Color(0xFFB91C1C),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    AppBadgeChip(appId = report.appId)
                }
                Text(
                    text = dateStr,
                    fontSize = 10.5.sp,
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Reason Section
            Surface(
                color = Color(0xFFFFF7ED),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFFFEDD5)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Report,
                            contentDescription = null,
                            tint = Color(0xFFEA580C),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "User's Reason:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF9A3412)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = report.reportReason,
                        fontSize = 13.sp,
                        color = Color(0xFF7C2D12),
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Context: Subject > Unit > Topic
            Text(
                text = "${report.subjectName} › ${report.unitName} › ${report.topicName}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF2563EB)
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Question Text
            Text(
                text = report.questionText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B),
                lineHeight = 19.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Options Preview
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                report.options.forEach { (key, value) ->
                    val isCorrect = key == report.correctOption
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isCorrect) Color(0xFFF0FDF4) else Color(0xFFF8FAFC))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$key.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isCorrect) Color(0xFF16A34A) else Color(0xFF64748B)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = value,
                            fontSize = 12.sp,
                            color = if (isCorrect) Color(0xFF15803D) else Color(0xFF334155),
                            modifier = Modifier.weight(1f)
                        )
                        if (isCorrect) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Footer: Reporter and Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "By: ${report.reporterEmail}",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )

                TextButton(
                    onClick = { SampleData.questionReportsState.remove(report) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDC2626)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Dismiss Report", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
