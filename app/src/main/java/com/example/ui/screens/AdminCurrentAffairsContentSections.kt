package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.MonthlyCurrentAffairsModel
import com.example.util.FirebaseSyncManager
import kotlinx.coroutines.launch
import java.util.UUID

// =============================================================================
// 1. ARTICLES MANAGER SECTION
// =============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminArticlesManagerSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val articles = SampleData.currentAffairsState

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("All") }
    var editingArticle by remember { mutableStateOf<CurrentAffair?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    val categories = remember {
        listOf("All", "AP Current Affairs", "National", "International", "Economy", "Science & Technology", "Environment", "Polity", "Sports", "Schemes")
    }

    val filtered = remember(articles.size, searchQuery, selectedCategoryFilter) {
        articles.filter { art ->
            val matchCat = selectedCategoryFilter == "All" || art.category.equals(selectedCategoryFilter, ignoreCase = true)
            val matchSearch = searchQuery.isBlank() ||
                art.title.contains(searchQuery, ignoreCase = true) ||
                art.content.contains(searchQuery, ignoreCase = true)
            matchCat && matchSearch
        }
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Articles Management",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "Create, edit, publish/unpublish in-depth articles for students",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                }

                Button(
                    onClick = { isCreatingNew = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Article", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Search & Category row
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search articles...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF64748B)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categories) { cat ->
                    val isSel = cat == selectedCategoryFilter
                    FilterChip(
                        selected = isSel,
                        onClick = { selectedCategoryFilter = cat },
                        label = { Text(cat, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF065F46),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Divider(color = Color(0xFFE2E8F0))

            // Articles List
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No articles match the current filter or search.",
                        color = Color(0xFF64748B),
                        fontSize = 13.sp
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filtered.forEach { article ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (article.status.equals("PUBLISHED", ignoreCase = true)) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                                        ) {
                                            Text(
                                                text = article.status.uppercase(),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (article.status.equals("PUBLISHED", ignoreCase = true)) Color(0xFF15803D) else Color(0xFFB45309),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }

                                        Text(
                                            text = "${article.month} ${article.year} • ${article.category}",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                val nextStatus = if (article.status == "PUBLISHED") "DRAFT" else "PUBLISHED"
                                                val updated = article.copy(status = nextStatus)
                                                SampleData.upsertCurrentAffairLocalOnly(updated)
                                                Toast.makeText(context, "Status set to $nextStatus", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (article.status == "PUBLISHED") Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = "Toggle status",
                                                tint = if (article.status == "PUBLISHED") Color(0xFF059669) else Color(0xFF94A3B8),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { editingArticle = article },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                                        }

                                        IconButton(
                                            onClick = {
                                                SampleData.deleteCurrentAffairLocalOnly(article.id)
                                                Toast.makeText(context, "Article deleted", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = article.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF0F172A)
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                Text(
                                    text = article.content,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Article Editor Dialog (Create or Edit)
    if (isCreatingNew || editingArticle != null) {
        ArticleEditorDialog(
            initialArticle = editingArticle,
            onDismiss = {
                isCreatingNew = false
                editingArticle = null
            },
            onSave = { saved ->
                SampleData.upsertCurrentAffairLocalOnly(saved)
                isCreatingNew = false
                editingArticle = null
                Toast.makeText(context, "Article saved and published", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun ArticleEditorDialog(
    initialArticle: CurrentAffair?,
    onDismiss: () -> Unit,
    onSave: (CurrentAffair) -> Unit
) {
    var title by remember { mutableStateOf(initialArticle?.title ?: "") }
    var month by remember { mutableStateOf(initialArticle?.month ?: "October") }
    var year by remember { mutableStateOf(initialArticle?.year ?: "2026") }
    var category by remember { mutableStateOf(initialArticle?.category ?: "AP Current Affairs") }
    var content by remember { mutableStateOf(initialArticle?.content ?: "") }
    var keyPointsText by remember { mutableStateOf(initialArticle?.keyPoints?.joinToString("\n") ?: "") }
    var explanation by remember { mutableStateOf(initialArticle?.explanation ?: "") }
    var imageUrl by remember { mutableStateOf(initialArticle?.imageUrl ?: "") }
    var status by remember { mutableStateOf(initialArticle?.status ?: "PUBLISHED") }

    val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val categories = listOf("AP Current Affairs", "National", "International", "Economy", "Science & Technology", "Environment", "Polity", "Sports", "Schemes")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(18.dp),
            color = Color.White
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialArticle == null) "Create New Article" else "Edit Article",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Divider(color = Color(0xFFE2E8F0))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Article Title *", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("e.g. AP Clean Energy Policy 2026", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Month", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(months) { m ->
                                    FilterChip(
                                        selected = m == month,
                                        onClick = { month = m },
                                        label = { Text(m.take(3), fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                    }

                    Text("Category", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(categories) { cat ->
                            FilterChip(
                                selected = cat == category,
                                onClick = { category = cat },
                                label = { Text(cat, fontSize = 10.5.sp) }
                            )
                        }
                    }

                    Text("Article Content (Detailed Notes) *", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        placeholder = { Text("Write full article paragraphs here...", fontSize = 12.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                        shape = RoundedCornerShape(8.dp)
                    )

                    Text("Key Exam Takeaways (One point per line)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = keyPointsText,
                        onValueChange = { keyPointsText = it },
                        placeholder = { Text("Key Point 1\nKey Point 2\nKey Point 3", fontSize = 12.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp),
                        shape = RoundedCornerShape(8.dp)
                    )

                    Text("Exam Relevance / Explanations", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = explanation,
                        onValueChange = { explanation = it },
                        placeholder = { Text("Why this topic is important for exams...", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp)
                    )

                    Text("Image URL (Optional)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = imageUrl,
                        onValueChange = { imageUrl = it },
                        placeholder = { Text("https://images.unsplash.com/...", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Publication Status:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        FilterChip(
                            selected = status == "PUBLISHED",
                            onClick = { status = "PUBLISHED" },
                            label = { Text("PUBLISHED", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = status == "DRAFT",
                            onClick = { status = "DRAFT" },
                            label = { Text("DRAFT", fontSize = 11.sp) }
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(0.8.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(8.dp)) {
                            Text("Cancel", fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (title.isBlank()) return@Button
                                val keyPointsList = keyPointsText.lines().map { it.trim() }.filter { it.isNotBlank() }
                                val id = initialArticle?.id ?: UUID.randomUUID().toString()
                                val ca = CurrentAffair(
                                    id = id,
                                    appId = initialArticle?.appId?.ifBlank { "ALL" } ?: "ALL",
                                    mappedAppIds = initialArticle?.mappedAppIds ?: listOf("ALL"),
                                    month = month,
                                    year = year,
                                    category = category,
                                    title = title.trim(),
                                    content = content.trim(),
                                    keyPoints = keyPointsList,
                                    explanation = explanation.trim().ifBlank { null },
                                    imageUrl = imageUrl.trim().ifBlank { null },
                                    publishedDate = initialArticle?.publishedDate ?: java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date()),
                                    readTimeMinutes = ((content.length / 500) + 2).coerceIn(2, 10),
                                    status = status,
                                    isSharedMultiApp = true
                                )
                                onSave(ca)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            shape = RoundedCornerShape(8.dp),
                            enabled = title.isNotBlank() && content.isNotBlank()
                        ) {
                            Text("Save Article", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 2. IMPORTANT FACTS MANAGER SECTION
// =============================================================================
@Composable
fun AdminImportantFactsSection() {
    val context = LocalContext.current
    val monthlyList = SampleData.getMonthlyCurrentAffairs()
    var selectedMonthId by remember(monthlyList) {
        mutableStateOf(monthlyList.firstOrNull()?.id ?: "")
    }
    val currentMonth = remember(selectedMonthId, monthlyList) {
        monthlyList.find { it.id == selectedMonthId } ?: monthlyList.firstOrNull()
    }

    var newFactText by remember { mutableStateOf("") }
    var editingFactIndex by remember { mutableIntStateOf(-1) }
    var editingFactText by remember { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Important Facts Management",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color(0xFF0F172A)
            )
            Text(
                text = "Add, edit, reorder month-wise bullet facts shown on the Important Facts screen",
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )

            // Month selection chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(monthlyList) { m ->
                    val isSel = m.id == selectedMonthId
                    FilterChip(
                        selected = isSel,
                        onClick = { selectedMonthId = m.id },
                        label = { Text("${m.month} ${m.year}", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFB45309),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Divider(color = Color(0xFFE2E8F0))

            if (currentMonth != null) {
                // Add new fact
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newFactText,
                        onValueChange = { newFactText = it },
                        placeholder = { Text("Enter a new important fact for ${currentMonth.month}...", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp)
                    )
                    Button(
                        onClick = {
                            if (newFactText.isNotBlank()) {
                                val updatedFacts = currentMonth.importantFacts + newFactText.trim()
                                val updatedMonth = currentMonth.copy(importantFacts = updatedFacts)
                                SampleData.upsertMonthlyCurrentAffairsLocalOnly(updatedMonth)
                                newFactText = ""
                                Toast.makeText(context, "Fact added to ${currentMonth.month}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                        shape = RoundedCornerShape(8.dp),
                        enabled = newFactText.isNotBlank()
                    ) {
                        Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Facts List
                val facts = currentMonth.importantFacts
                if (facts.isEmpty()) {
                    Text(
                        text = "No facts added for ${currentMonth.month} ${currentMonth.year} yet.",
                        color = Color(0xFF64748B),
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        facts.forEachIndexed { idx, fact ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFFEFCE8),
                                border = BorderStroke(0.8.dp, Color(0xFFFDE047))
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("${idx + 1}.", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFB45309))
                                        Text(fact, fontSize = 12.5.sp, color = Color(0xFF1E293B))
                                    }

                                    Row {
                                        IconButton(
                                            onClick = {
                                                val mutable = facts.toMutableList()
                                                mutable.removeAt(idx)
                                                val updatedMonth = currentMonth.copy(importantFacts = mutable)
                                                SampleData.upsertMonthlyCurrentAffairsLocalOnly(updatedMonth)
                                            },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 3. QUICK STUDY NOTES MANAGER SECTION
// =============================================================================
@Composable
fun AdminQuickStudySection() {
    val context = LocalContext.current
    val monthlyList = SampleData.getMonthlyCurrentAffairs()
    var selectedMonthId by remember(monthlyList) {
        mutableStateOf(monthlyList.firstOrNull()?.id ?: "")
    }
    val currentMonth = remember(selectedMonthId, monthlyList) {
        monthlyList.find { it.id == selectedMonthId } ?: monthlyList.firstOrNull()
    }

    var summaryText by remember(currentMonth) {
        mutableStateOf(currentMonth?.quickStudySummary ?: "")
    }
    var notesText by remember(currentMonth) {
        mutableStateOf(currentMonth?.quickStudyNotes?.joinToString("\n") ?: "")
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Quick Study Notes Management",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color(0xFF0F172A)
            )
            Text(
                text = "Configure the month-wise high-yield exam pointers and executive summary",
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )

            // Month selection chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(monthlyList) { m ->
                    val isSel = m.id == selectedMonthId
                    FilterChip(
                        selected = isSel,
                        onClick = { selectedMonthId = m.id },
                        label = { Text("${m.month} ${m.year}", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF065F46),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Divider(color = Color(0xFFE2E8F0))

            if (currentMonth != null) {
                Text("Executive Summary for ${currentMonth.month} ${currentMonth.year}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = summaryText,
                    onValueChange = { summaryText = it },
                    placeholder = { Text("Brief overall summary of the month's key exam topics...", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                )

                Text("High-Yield Revision Points (One bullet point per line)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    placeholder = { Text("Revision point 1\nRevision point 2\nRevision point 3", fontSize = 12.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                    shape = RoundedCornerShape(8.dp)
                )

                Button(
                    onClick = {
                        val parsedNotes = notesText.lines().map { it.trim() }.filter { it.isNotBlank() }
                        val updated = currentMonth.copy(
                            quickStudySummary = summaryText.trim(),
                            quickStudyNotes = parsedNotes
                        )
                        SampleData.upsertMonthlyCurrentAffairsLocalOnly(updated)
                        Toast.makeText(context, "Quick study updated for ${currentMonth.month}", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF065F46)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save Quick Study Notes", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =============================================================================
// 4. MONTHLY EDITIONS & PDFS MANAGER SECTION
// =============================================================================
@Composable
fun AdminMonthlyEditionsSection() {
    val context = LocalContext.current
    val monthlyList = SampleData.getMonthlyCurrentAffairs()
    var editingMonth by remember { mutableStateOf<MonthlyCurrentAffairsModel?>(null) }
    var isCreatingNewMonth by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Monthly Editions & PDF Compendiums",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "Manage monthly magazine editions, cover posters, and PDF links",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                }

                Button(
                    onClick = { isCreatingNewMonth = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Month", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Divider(color = Color(0xFFE2E8F0))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                monthlyList.forEach { m ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "${m.month} ${m.year}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (m.isActive) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                                        ) {
                                            Text(
                                                text = if (m.isActive) "ACTIVE" else "INACTIVE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (m.isActive) Color(0xFF15803D) else Color(0xFFDC2626),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${m.sets.size} Sets • ${m.sets.sumOf { it.questions.size }} MCQs • ${m.importantFacts.size} Facts",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = {
                                            val toggled = m.copy(isActive = !m.isActive)
                                            SampleData.upsertMonthlyCurrentAffairsLocalOnly(toggled)
                                            Toast.makeText(context, "Status toggled", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (m.isActive) Icons.Default.ToggleOn else Icons.Default.ToggleOff,
                                            contentDescription = "Toggle active",
                                            tint = if (m.isActive) Color(0xFF059669) else Color(0xFF94A3B8),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { editingMonth = m },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                                    }

                                    IconButton(
                                        onClick = {
                                            SampleData.deleteMonthlyCurrentAffairsLocalOnly(m.id)
                                            Toast.makeText(context, "Monthly edition removed", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // PDF Status Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = if (m.pdfUrl.isNotBlank()) Color(0xFFDB2777) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (m.pdfUrl.isNotBlank()) "PDF Attached: ${m.pdfUrl.take(45)}..." else "No PDF uploaded for this month",
                                    fontSize = 11.sp,
                                    color = if (m.pdfUrl.isNotBlank()) Color(0xFFBE185D) else Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isCreatingNewMonth || editingMonth != null) {
        MonthEditorDialog(
            initialMonth = editingMonth,
            onDismiss = {
                isCreatingNewMonth = false
                editingMonth = null
            },
            onSave = { saved ->
                SampleData.upsertMonthlyCurrentAffairsLocalOnly(saved)
                isCreatingNewMonth = false
                editingMonth = null
                Toast.makeText(context, "Monthly edition saved", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun MonthEditorDialog(
    initialMonth: MonthlyCurrentAffairsModel?,
    onDismiss: () -> Unit,
    onSave: (MonthlyCurrentAffairsModel) -> Unit
) {
    var month by remember { mutableStateOf(initialMonth?.month ?: "October") }
    var year by remember { mutableStateOf(initialMonth?.year ?: "2026") }
    var title by remember { mutableStateOf(initialMonth?.title ?: "$month $year Current Affairs") }
    var pdfUrl by remember { mutableStateOf(initialMonth?.pdfUrl ?: "") }
    var cardImageUrl by remember { mutableStateOf(initialMonth?.cardImageUrl ?: "") }
    var isActive by remember { mutableStateOf(initialMonth?.isActive ?: true) }

    val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .wrapContentHeight()
                .padding(vertical = 10.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.White
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialMonth == null) "Create Monthly Edition" else "Edit ${initialMonth.month} ${initialMonth.year}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Divider(color = Color(0xFFE2E8F0))

                Text("Month & Year", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(months) { m ->
                        FilterChip(
                            selected = m == month,
                            onClick = {
                                month = m
                                if (title.contains("Current Affairs")) {
                                    title = "$m $year Current Affairs"
                                }
                            },
                            label = { Text(m.take(3), fontSize = 10.sp) }
                        )
                    }
                }

                Text("Edition Title", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                )

                Text("Monthly PDF Magazine URL", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = pdfUrl,
                    onValueChange = { pdfUrl = it },
                    placeholder = { Text("https://example.com/monthly.pdf", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                )

                Text("Cover Card Artwork URL", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = cardImageUrl,
                    onValueChange = { cardImageUrl = it },
                    placeholder = { Text("https://images.unsplash.com/...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                    Text(text = if (isActive) "Active (Visible to Students)" else "Inactive", fontSize = 12.5.sp)
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(8.dp)) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val id = initialMonth?.id ?: "ca-month-${month.lowercase()}-$year"
                            val model = (initialMonth ?: MonthlyCurrentAffairsModel(
                                id = id,
                                month = month,
                                year = year,
                                title = title
                            )).copy(
                                month = month,
                                year = year,
                                title = title,
                                pdfUrl = pdfUrl.trim(),
                                cardImageUrl = cardImageUrl.trim(),
                                isActive = isActive
                            )
                            onSave(model)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Save Edition")
                    }
                }
            }
        }
    }
}
