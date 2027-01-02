package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.SampleData
import com.example.data.SubscriptionRepository
import com.example.model.SubscriptionQuoteModel

@Composable
fun QuotesTabContent() {
    val allQuotes by SubscriptionRepository.quotes.collectAsState()
    val apps = SampleData.appsListState
    
    var selectedAppIdFilter by remember { mutableStateOf("ALL") }
    var showForm by remember { mutableStateOf(false) }
    var quoteToEdit by remember { mutableStateOf<SubscriptionQuoteModel?>(null) }
    var showPreview by remember { mutableStateOf<SubscriptionQuoteModel?>(null) }

    val filteredQuotes = remember(allQuotes, selectedAppIdFilter) {
        if (selectedAppIdFilter == "ALL") allQuotes
        else allQuotes.filter { it.mappedAppIds.contains("ALL") || it.mappedAppIds.contains(selectedAppIdFilter) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
        // Header Section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Motivational Quotes Management",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "App-wise subscription screen quotations",
                    fontSize = 11.5.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = {
                    quoteToEdit = SubscriptionQuoteModel(quote = "", mappedAppIds = if (selectedAppIdFilter == "ALL") listOf("ALL") else listOf(selectedAppIdFilter))
                    showForm = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Quote", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
        
        Spacer(modifier = Modifier.height(10.dp))
        
        // App Filter Dropdown
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.FilterList, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("App:", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF334155))
                Spacer(modifier = Modifier.width(8.dp))
                
                var expanded by remember { mutableStateOf(false) }
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        onClick = { expanded = true },
                        color = Color(0xFFF1F5F9),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val label = if (selectedAppIdFilter == "ALL") "All Applications" 
                                       else apps.find { it.id == selectedAppIdFilter }?.name ?: selectedAppIdFilter
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2563EB),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color(0xFF2563EB))
                        }
                    }
                    
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        containerColor = Color.White
                    ) {
                        DropdownMenuItem(
                            text = { Text("All Applications") },
                            onClick = { selectedAppIdFilter = "ALL"; expanded = false }
                        )
                        apps.forEach { app ->
                            DropdownMenuItem(
                                text = { Text(app.name) },
                                onClick = { selectedAppIdFilter = app.id; expanded = false }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        
        if (filteredQuotes.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.FormatQuote, contentDescription = null, modifier = Modifier.size(64.dp), tint = Color.LightGray)
                    Text("No quotes found for this selection", color = Color.Gray)
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp), 
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filteredQuotes) { quote ->
                    AdminQuoteCard(
                        quote = quote,
                        onEdit = {
                            quoteToEdit = quote
                            showForm = true
                        },
                        onToggle = { SubscriptionRepository.toggleQuote(quote.id, it) },
                        onDelete = { SubscriptionRepository.deleteQuote(quote.id) },
                        onPreview = { showPreview = quote }
                    )
                }
            }
        }
    }
    
    if (showForm && quoteToEdit != null) {
        AdminQuoteFormDialog(
            initialQuote = quoteToEdit!!,
            onDismiss = { showForm = false },
            onSave = {
                SubscriptionRepository.addOrUpdateQuote(it)
                showForm = false
            }
        )
    }

    if (showPreview != null) {
        QuotePreviewDialog(quote = showPreview!!, onDismiss = { showPreview = null })
    }
}

@Composable
fun AdminQuoteCard(
    quote: SubscriptionQuoteModel,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onPreview: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().clickable { onEdit() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Default.FormatQuote, 
                    contentDescription = null, 
                    tint = if (quote.isEnabled) Color(0xFF2563EB) else Color.Gray,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = quote.quote, 
                        fontWeight = FontWeight.Bold, 
                        fontSize = 14.sp, 
                        color = if (quote.isEnabled) Color(0xFF1E293B) else Color.Gray,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    val appLabel = when {
                        quote.mappedAppIds.contains("ALL") -> "Global (All Apps)"
                        quote.mappedAppIds.size == 1 -> SampleData.appsListState.find { it.id == quote.mappedAppIds.first() }?.name ?: quote.mappedAppIds.first()
                        else -> "Multiple (${quote.mappedAppIds.size} Apps)"
                    }
                    
                    Surface(
                        color = if (quote.isEnabled) Color(0xFFEFF6FF) else Color(0xFFF1F5F9),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = appLabel, 
                            fontSize = 11.sp, 
                            fontWeight = FontWeight.Bold, 
                            color = if (quote.isEnabled) Color(0xFF2563EB) else Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                
                Switch(
                    checked = quote.isEnabled, 
                    onCheckedChange = onToggle
                )
            }
            
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFFF1F5F9))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onPreview) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Live Preview", fontSize = 12.sp)
                }
                
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color.Red, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminQuoteFormDialog(
    initialQuote: SubscriptionQuoteModel,
    onDismiss: () -> Unit,
    onSave: (SubscriptionQuoteModel) -> Unit
) {
    var quoteText by remember { mutableStateOf(initialQuote.quote) }
    var mappedAppIds by remember { mutableStateOf(initialQuote.mappedAppIds) }
    var isEnabled by remember { mutableStateOf(initialQuote.isEnabled) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp), 
            color = Color.White, 
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState()), 
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Motivational Quote Editor", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))
                
                OutlinedTextField(
                    value = quoteText, 
                    onValueChange = { quoteText = it }, 
                    label = { Text("Quotation Text") }, 
                    placeholder = { Text("e.g. One Step for Yourself! One More Step for Your Family!") },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp)
                )
                
                AppDistributionScopeSelector(
                    selectedTargetAppIds = mappedAppIds,
                    onTargetAppIdsChanged = { mappedAppIds = it }
                )
                
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isEnabled) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
                    modifier = Modifier.fillMaxWidth().clickable { isEnabled = !isEnabled }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = isEnabled, onCheckedChange = { isEnabled = it })
                        Text(
                            text = if (isEnabled) "Active & Published" else "Disabled (Hidden from App)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isEnabled) Color(0xFF16A34A) else Color(0xFFDC2626)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (quoteText.isNotBlank()) {
                                onSave(initialQuote.copy(quote = quoteText, mappedAppIds = mappedAppIds, isEnabled = isEnabled))
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) { 
                        Text("Save & Sync Quote") 
                    }
                }
            }
        }
    }
}

@Composable
fun QuotePreviewDialog(
    quote: SubscriptionQuoteModel,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.5.dp, Color(0xFFFBBF24))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "LIVE SCREEN PREVIEW", 
                    fontSize = 10.sp, 
                    fontWeight = FontWeight.Black, 
                    color = Color(0xFFFBBF24),
                    letterSpacing = 1.sp
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(52.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFFDE047), Color(0xFFEC4899), Color(0xFF8B5CF6))
                                )
                            )
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "“${quote.quote}”",
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 20.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                    )
                }
                
                Spacer(modifier = Modifier.height(14.dp))
                
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Close Preview", color = Color.White, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
