package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.model.TargetScopeType

val AdminLightColorScheme = lightColorScheme(
    primary = Color(0xFF047857),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF2563EB),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF334155),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color.White
)

@Composable
fun AdminLightTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AdminLightColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        CompositionLocalProvider(LocalContentColor provides Color(0xFF0F172A)) {
            content()
        }
    }
}

@Composable
fun adminOutlinedTextFieldColors(
    focusedBorderColor: Color = Color(0xFF047857),
    unfocusedBorderColor: Color = Color(0xFF94A3B8)
): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color(0xFF0F172A),
    unfocusedTextColor = Color(0xFF0F172A),
    disabledTextColor = Color(0xFF475569),
    errorTextColor = Color(0xFF991B1B),
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    disabledContainerColor = Color(0xFFF1F5F9),
    errorContainerColor = Color(0xFFFEF2F2),
    cursorColor = focusedBorderColor,
    focusedBorderColor = focusedBorderColor,
    unfocusedBorderColor = unfocusedBorderColor,
    focusedLabelColor = focusedBorderColor,
    unfocusedLabelColor = Color(0xFF334155),
    disabledLabelColor = Color(0xFF64748B),
    focusedPlaceholderColor = Color(0xFF64748B),
    unfocusedPlaceholderColor = Color(0xFF64748B),
    focusedLeadingIconColor = Color(0xFF334155),
    unfocusedLeadingIconColor = Color(0xFF475569),
    focusedTrailingIconColor = Color(0xFF334155),
    unfocusedTrailingIconColor = Color(0xFF475569)
)

/**
 * Universal App Target Selector for Global & Universal features.
 * Allows the Single Admin to apply content to:
 * - All Apps (Global)
 * - One App (Single Target)
 * - Multiple Selected Apps (Targeted Multi-Distribution)
 */
@Composable
fun AppTargetSelector(
    scope: TargetScopeType,
    selectedAppIds: List<String>,
    onScopeChange: (TargetScopeType) -> Unit,
    onAppToggled: (String, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onSingleAppSelected: (String) -> Unit = { onAppToggled(it, true) },
    modifier: Modifier = Modifier,
    title: String = "App Target / Apply To Selector",
    subtitle: String = "Target all competitive apps or selectively assign to specific apps"
) {
    val allApps = SampleData.appsListState
    val cleanSelectedIds = remember(selectedAppIds) { selectedAppIds.filter { it != "ALL" } }
    val badgeLabel = when (scope) {
        TargetScopeType.ALL_APPS -> "All Apps (${allApps.size})"
        TargetScopeType.SINGLE_APP -> {
            val singleApp = allApps.find { it.id == cleanSelectedIds.firstOrNull() }
            singleApp?.code?.ifBlank { singleApp.name } ?: "1 App"
        }
        TargetScopeType.SELECT_APPS -> "${cleanSelectedIds.size} Selected"
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF3E6)),
        border = BorderStroke(1.dp, Color(0xFFE0D1B8)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Horizontal Header Row (full readability, never wraps status badge vertically)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE3F2EC)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hub,
                            contentDescription = null,
                            tint = Color(0xFF0F6A53),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1A2A24),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                fontSize = 10.sp,
                                color = Color(0xFF4F5D57),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when (scope) {
                        TargetScopeType.ALL_APPS -> Color(0xFFD9F2E6)
                        TargetScopeType.SINGLE_APP -> Color(0xFFFFE9D6)
                        TargetScopeType.SELECT_APPS -> Color(0xFFEDE7FA)
                    },
                    border = BorderStroke(
                        1.dp,
                        when (scope) {
                            TargetScopeType.ALL_APPS -> Color(0xFF9CD9BE)
                            TargetScopeType.SINGLE_APP -> Color(0xFFF3C69F)
                            TargetScopeType.SELECT_APPS -> Color(0xFFCEBFEF)
                        }
                    )
                ) {
                    Text(
                        text = badgeLabel,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        color = when (scope) {
                            TargetScopeType.ALL_APPS -> Color(0xFF0E5E45)
                            TargetScopeType.SINGLE_APP -> Color(0xFF9A4612)
                            TargetScopeType.SELECT_APPS -> Color(0xFF5B31A6)
                        },
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                    )
                }
            }

            // Compact Horizontal 3-Way Selector Row: All Apps | One App | Multiple
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val scopeOptions = listOf(
                    Triple(TargetScopeType.ALL_APPS, "All Apps", Icons.Default.Public),
                    Triple(TargetScopeType.SINGLE_APP, "One App", Icons.Default.PhoneAndroid),
                    Triple(TargetScopeType.SELECT_APPS, "Multiple", Icons.Default.Checklist)
                )
                scopeOptions.forEach { (optionScope, label, icon) ->
                    val isSelected = scope == optionScope
                    val selectedBg = when (optionScope) {
                        TargetScopeType.ALL_APPS -> Color(0xFFD9F2E6)
                        TargetScopeType.SINGLE_APP -> Color(0xFFFFE9D6)
                        TargetScopeType.SELECT_APPS -> Color(0xFFEDE7FA)
                    }
                    val selectedBorder = when (optionScope) {
                        TargetScopeType.ALL_APPS -> Color(0xFF0F766E)
                        TargetScopeType.SINGLE_APP -> Color(0xFFC25E1A)
                        TargetScopeType.SELECT_APPS -> Color(0xFF6D28D9)
                    }
                    val selectedContent = when (optionScope) {
                        TargetScopeType.ALL_APPS -> Color(0xFF0A4F47)
                        TargetScopeType.SINGLE_APP -> Color(0xFF7C2D12)
                        TargetScopeType.SELECT_APPS -> Color(0xFF4C1D95)
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isSelected) selectedBg else Color(0xFFF4ECDE),
                        border = BorderStroke(
                            if (isSelected) 1.3.dp else 1.dp,
                            if (isSelected) selectedBorder else Color(0xFFDFD2BC)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clickable { onScopeChange(optionScope) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) selectedContent else Color(0xFF52605A),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isSelected) selectedContent else Color(0xFF2B3A34)
                            )
                        }
                    }
                }
            }

            // Single App Picker (Search + Paginated 25/page)
            AnimatedVisibility(
                visible = scope == TargetScopeType.SINGLE_APP,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                var singleSearchQuery by remember { mutableStateOf("") }
                var singlePage by remember { mutableIntStateOf(0) }
                val pageSize = 25
                val filteredSingleApps = remember(allApps.size, singleSearchQuery) {
                    val q = singleSearchQuery.trim().lowercase()
                    if (q.isEmpty()) allApps
                    else allApps.filter {
                        it.name.lowercase().contains(q) ||
                            it.code.lowercase().contains(q) ||
                            it.examCategory.lowercase().contains(q) ||
                            it.id.lowercase().contains(q)
                    }
                }
                val totalPages = ((filteredSingleApps.size + pageSize - 1) / pageSize).coerceAtLeast(1)
                val safePage = singlePage.coerceIn(0, totalPages - 1)
                val pageItems = remember(filteredSingleApps, safePage) {
                    filteredSingleApps.drop(safePage * pageSize).take(pageSize)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFF4EA), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Select target app (${filteredSingleApps.size} available)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF6B3E26),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    OutlinedTextField(
                        value = singleSearchQuery,
                        onValueChange = {
                            singleSearchQuery = it
                            singlePage = 0
                        },
                        placeholder = { Text("Search app by name, code, or exam...", fontSize = 11.5.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        trailingIcon = {
                            if (singleSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { singleSearchQuery = ""; singlePage = 0 }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search", modifier = Modifier.size(14.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = adminOutlinedTextFieldColors(
                            focusedBorderColor = Color(0xFFC25E1A),
                            unfocusedBorderColor = Color(0xFFE7C7AD)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    pageItems.forEach { appItem ->
                        val isSelected = cleanSelectedIds.contains(appItem.id)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) Color(0xFFFFE9D6) else Color(0xFFFFFAF4),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFFC25E1A) else Color(0xFFEAD7C5)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSingleAppSelected(appItem.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onSingleAppSelected(appItem.id) },
                                        colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFC25E1A)),
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(Color(appItem.primaryColorHex))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = appItem.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = Color(0xFF1F2937),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${appItem.code} • ${appItem.examCategory}",
                                            fontSize = 10.sp,
                                            color = Color(0xFF6B7280),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFD9F2E6)
                                    ) {
                                        Text(
                                            text = "TARGET",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0E5E45),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredSingleApps.size > pageSize) {
                        AdminPaginationControls(
                            currentPage = safePage,
                            totalItems = filteredSingleApps.size,
                            pageSize = pageSize,
                            onPageChange = { singlePage = it }
                        )
                    }
                }
            }

            // Expandable Checkbox List for "Multiple Apps" (Compact horizontal Select All & Clear All)
            AnimatedVisibility(
                visible = scope == TargetScopeType.SELECT_APPS,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                var multiSearchQuery by remember { mutableStateOf("") }
                var multiPage by remember { mutableIntStateOf(0) }
                val pageSize = 25
                val filteredMultiApps = remember(allApps.size, multiSearchQuery) {
                    val q = multiSearchQuery.trim().lowercase()
                    if (q.isEmpty()) allApps
                    else allApps.filter {
                        it.name.lowercase().contains(q) ||
                            it.code.lowercase().contains(q) ||
                            it.examCategory.lowercase().contains(q) ||
                            it.id.lowercase().contains(q)
                    }
                }
                val totalPages = ((filteredMultiApps.size + pageSize - 1) / pageSize).coerceAtLeast(1)
                val safePage = multiPage.coerceIn(0, totalPages - 1)
                val pageItems = remember(filteredMultiApps, safePage) {
                    filteredMultiApps.drop(safePage * pageSize).take(pageSize)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF3EEFA), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Compact Horizontal Multi-App Action Bar (Select All & Clear All never wrap)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${cleanSelectedIds.size}/${allApps.size} selected",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4C1D95),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFD9F2EC),
                                border = BorderStroke(1.dp, Color(0xFF81C7B8)),
                                modifier = Modifier
                                    .heightIn(min = 30.dp)
                                    .clickable { onSelectAll() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DoneAll,
                                        contentDescription = null,
                                        tint = Color(0xFF0F5C4D),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Select All",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F5C4D),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFCE7EA),
                                border = BorderStroke(1.dp, Color(0xFFECABB6)),
                                modifier = Modifier
                                    .heightIn(min = 30.dp)
                                    .clickable { onDeselectAll() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ClearAll,
                                        contentDescription = null,
                                        tint = Color(0xFF9F1239),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Clear All",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF9F1239),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = multiSearchQuery,
                        onValueChange = {
                            multiSearchQuery = it
                            multiPage = 0
                        },
                        placeholder = { Text("Search apps to select...", fontSize = 11.5.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        trailingIcon = {
                            if (multiSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { multiSearchQuery = ""; multiPage = 0 }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search", modifier = Modifier.size(14.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = adminOutlinedTextFieldColors(
                            focusedBorderColor = Color(0xFF6D28D9),
                            unfocusedBorderColor = Color(0xFFD6C7EC)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    pageItems.forEach { appItem ->
                        val isChecked = cleanSelectedIds.contains(appItem.id) || selectedAppIds.contains("ALL")
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isChecked) Color(0xFFECE4FA) else Color(0xFFFAF7FD),
                            border = BorderStroke(
                                1.dp,
                                if (isChecked) Color(0xFF7C3AED).copy(alpha = 0.65f) else Color(0xFFDFD5EE)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAppToggled(appItem.id, !isChecked) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            onAppToggled(appItem.id, checked)
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF6D28D9)),
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(Color(appItem.primaryColorHex))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = appItem.name,
                                            fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = Color(0xFF1F2937),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${appItem.code} • ${appItem.examCategory}",
                                            fontSize = 10.sp,
                                            color = Color(0xFF6B7280),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (appItem.isActive) Color(0xFFD9F2E6) else Color(0xFFFCE7EA)
                                ) {
                                    Text(
                                        text = if (appItem.isActive) "LIVE" else "DRAFT",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (appItem.isActive) Color(0xFF0E5E45) else Color(0xFF9F1239),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (filteredMultiApps.size > pageSize) {
                        AdminPaginationControls(
                            currentPage = safePage,
                            totalItems = filteredMultiApps.size,
                            pageSize = pageSize,
                            onPageChange = { multiPage = it }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reusable Pagination Controls Bar for Admin Panel Large Lists (25-50 items per page)
 */
@Composable
fun AdminPaginationControls(
    currentPage: Int,
    totalItems: Int,
    pageSize: Int,
    onPageChange: (Int) -> Unit,
    onPageSizeChange: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val safePageSize = pageSize.coerceAtLeast(1)
    val totalPages = ((totalItems + safePageSize - 1) / safePageSize).coerceAtLeast(1)
    val safeCurrentPage = currentPage.coerceIn(0, totalPages - 1)
    val startItem = if (totalItems == 0) 0 else safeCurrentPage * safePageSize + 1
    val endItem = minOf(totalItems, (safeCurrentPage + 1) * safePageSize)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFFFDF5),
        border = BorderStroke(1.dp, Color(0xFFE2D8C3)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Showing $startItem–$endItem of $totalItems",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF062C22)
                )
                Text(
                    text = "Page ${safeCurrentPage + 1} of $totalPages",
                    fontSize = 10.sp,
                    color = Color(0xFF4D5E56)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onPageSizeChange != null) {
                    listOf(25, 50).forEach { sizeOption ->
                        val isSelected = safePageSize == sizeOption
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) Color(0xFF047857) else Color(0xFFE8F3EE),
                            modifier = Modifier.clickable {
                                onPageSizeChange(sizeOption)
                                onPageChange(0)
                            }
                        ) {
                            Text(
                                text = "$sizeOption/p",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else Color(0xFF062C22),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { if (safeCurrentPage > 0) onPageChange(safeCurrentPage - 1) },
                    enabled = safeCurrentPage > 0,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Prev", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { if (safeCurrentPage < totalPages - 1) onPageChange(safeCurrentPage + 1) },
                    enabled = safeCurrentPage < totalPages - 1,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF047857),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Next", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Convenient List<String> overload of AppTargetSelector
 */
@Composable
fun AppTargetSelector(
    selectedTargetAppIds: List<String>,
    onTargetAppIdsChanged: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "App Target / Apply To Selector",
    subtitle: String = "Target all competitive apps, a single app, or multiple selected apps"
) {
    val allApps = SampleData.appsListState
    val initialScope = when {
        selectedTargetAppIds.isEmpty() || selectedTargetAppIds.contains("ALL") -> TargetScopeType.ALL_APPS
        selectedTargetAppIds.size == 1 -> TargetScopeType.SINGLE_APP
        else -> TargetScopeType.SELECT_APPS
    }

    var scopeState by remember { mutableStateOf(initialScope) }

    LaunchedEffect(selectedTargetAppIds) {
        if (selectedTargetAppIds.contains("ALL")) {
            scopeState = TargetScopeType.ALL_APPS
        } else if (selectedTargetAppIds.size > 1 && scopeState != TargetScopeType.SELECT_APPS) {
            scopeState = TargetScopeType.SELECT_APPS
        }
    }

    AppTargetSelector(
        scope = scopeState,
        selectedAppIds = if (scopeState == TargetScopeType.ALL_APPS) listOf("ALL") else selectedTargetAppIds,
        onScopeChange = { newScope ->
            scopeState = newScope
            when (newScope) {
                TargetScopeType.ALL_APPS -> onTargetAppIdsChanged(listOf("ALL"))
                TargetScopeType.SINGLE_APP -> {
                    val fallbackId = selectedTargetAppIds.firstOrNull { it != "ALL" }
                        ?: allApps.firstOrNull()?.id
                        ?: SampleData.currentActiveAppId.value
                    onTargetAppIdsChanged(listOf(fallbackId))
                }
                TargetScopeType.SELECT_APPS -> {
                    val currentList = selectedTargetAppIds.filter { it != "ALL" }
                    if (currentList.isNotEmpty()) onTargetAppIdsChanged(currentList)
                    else onTargetAppIdsChanged(allApps.map { it.id })
                }
            }
        },
        onAppToggled = { appId, checked ->
            val cleanList = selectedTargetAppIds.filter { it != "ALL" }.toMutableList()
            if (checked) {
                if (!cleanList.contains(appId)) cleanList.add(appId)
            } else {
                cleanList.remove(appId)
            }
            onTargetAppIdsChanged(cleanList)
        },
        onSingleAppSelected = { singleId ->
            onTargetAppIdsChanged(listOf(singleId))
        },
        onSelectAll = {
            onTargetAppIdsChanged(allApps.map { it.id })
        },
        onDeselectAll = {
            onTargetAppIdsChanged(emptyList())
        },
        title = title,
        subtitle = subtitle,
        modifier = modifier
    )
}

/**
 * Visual badge indicating the target app scope of a resource
 */
@Composable
fun AppTargetScopeBadge(
    targetAppIds: List<String>,
    modifier: Modifier = Modifier
) {
    val isAll = targetAppIds.isEmpty() || targetAppIds.contains("ALL")
    val isSingle = !isAll && targetAppIds.size == 1
    val singleApp = if (isSingle) SampleData.appsListState.find { it.id == targetAppIds.first() } else null
    val badgeText = when {
        isAll -> "🌐 All Apps"
        isSingle -> "📱 ${singleApp?.name ?: targetAppIds.first()}"
        else -> "📱 ${targetAppIds.size} Apps"
    }
    val badgeColor = when {
        isAll -> Color(0xFF10B981)
        isSingle -> Color(0xFF2563EB)
        else -> Color(0xFF7C3AED)
    }
    val badgeBg = when {
        isAll -> Color(0xFFECFDF5)
        isSingle -> Color(0xFFEFF6FF)
        else -> Color(0xFFF3E8FF)
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = badgeBg,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = badgeText,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
        }
    }
}

private data class AdminDropdownPastelPalette(
    val container: Color,
    val border: Color,
    val badgeBg: Color,
    val badgeText: Color
)

private val AdminAppDropdownPastels = listOf(
    AdminDropdownPastelPalette(Color(0xFFFAF3E6), Color(0xFFE0D1B8), Color(0xFFF0DFC2), Color(0xFF6B3E11)), // Champagne
    AdminDropdownPastelPalette(Color(0xFFFFEFE2), Color(0xFFF3C69F), Color(0xFFFBDAC0), Color(0xFF9A3412)), // Peach
    AdminDropdownPastelPalette(Color(0xFFF2EEFC), Color(0xFFD5C8F2), Color(0xFFE3D9FA), Color(0xFF5B21B6)), // Lavender
    AdminDropdownPastelPalette(Color(0xFFEBF5EA), Color(0xFFBBDDB8), Color(0xFFD4EBD1), Color(0xFF166534)), // Sage
    AdminDropdownPastelPalette(Color(0xFFFDECF0), Color(0xFFF2BFD0), Color(0xFFF8D6E1), Color(0xFF9D174D)), // Blush
    AdminDropdownPastelPalette(Color(0xFFFFECE8), Color(0xFFF5BDB0), Color(0xFFFCD6CD), Color(0xFFC2410C))  // Soft Coral
)

/**
 * Reusable pastel-premium compact Apps Dropdown Menu used across all Admin Panel screens.
 * Supports instant search, pagination, optional "All Apps" entry, horizontal non-clipping app names,
 * and distinct selected-app highlighting.
 */
@Composable
fun PremiumAdminAppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    apps: List<AppTenantModel>,
    selectedAppId: String?,
    onSelectApp: (AppTenantModel) -> Unit,
    includeAllAppsOption: Boolean = false,
    onSelectAllApps: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember(expanded) { mutableStateOf("") }
    var menuPage by remember(expanded, searchQuery) { mutableIntStateOf(0) }
    val pageSize = 20

    val filteredApps = remember(apps.size, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter {
            it.name.lowercase().contains(q) ||
                it.shortName.lowercase().contains(q) ||
                it.code.lowercase().contains(q) ||
                it.examCategory.lowercase().contains(q) ||
                it.id.lowercase().contains(q)
        }
    }
    val totalPages = ((filteredApps.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = menuPage.coerceIn(0, totalPages - 1)
    val pagedApps = remember(filteredApps, safePage) {
        val start = (safePage * pageSize).coerceAtMost(filteredApps.size)
        val end = (start + pageSize).coerceAtMost(filteredApps.size)
        filteredApps.subList(start, end)
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(14.dp),
        containerColor = Color(0xFFFAF6EE),
        border = BorderStroke(1.2.dp, Color(0xFFDFCEB4)),
        shadowElevation = 6.dp,
        modifier = modifier.widthIn(min = 276.dp, max = 340.dp)
    ) {
        // Compact Pastel Header & Search
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = null,
                        tint = Color(0xFF0F766E),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Select Application",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1F2937),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFE4F4F0),
                    border = BorderStroke(1.dp, Color(0xFFADD9CE))
                ) {
                    Text(
                        text = "${filteredApps.size} Apps",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F766E),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            if (apps.size > 6) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        menuPage = 0
                    },
                    placeholder = {
                        Text(
                            text = "Search app name or code...",
                            fontSize = 11.5.sp,
                            color = Color(0xFF6B5B45),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = ""; menuPage = 0 },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = Color(0xFF6B5B45),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, color = Color(0xFF1F2937)),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFFFFBF4),
                        unfocusedContainerColor = Color(0xFFFFFBF4),
                        focusedBorderColor = Color(0xFF0F766E),
                        unfocusedBorderColor = Color(0xFFE0D1B8)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (totalPages > 1) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFFF3E8D6),
                    border = BorderStroke(1.dp, Color(0xFFE0CCA9)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { if (safePage > 0) menuPage = safePage - 1 },
                            enabled = safePage > 0,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("◀ Prev", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (safePage > 0) Color(0xFF0F766E) else Color(0xFF9CA3AF))
                        }
                        Text(
                            text = "Page ${safePage + 1} / $totalPages",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF3F2E1A)
                        )
                        TextButton(
                            onClick = { if (safePage < totalPages - 1) menuPage = safePage + 1 },
                            enabled = safePage < totalPages - 1,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Next ▶", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (safePage < totalPages - 1) Color(0xFF0F766E) else Color(0xFF9CA3AF))
                        }
                    }
                }
            }
        }

        if (includeAllAppsOption && onSelectAllApps != null) {
            val isAllSelected = selectedAppId == null || selectedAppId == "ALL"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Surface(
                    onClick = {
                        onSelectAllApps()
                        onDismissRequest()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isAllSelected) Color(0xFFDDF3EC) else Color(0xFFEDE7FA),
                    border = BorderStroke(
                        if (isAllSelected) 1.5.dp else 1.dp,
                        if (isAllSelected) Color(0xFF0F766E) else Color(0xFFD2C4F0)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (isAllSelected) Color(0xFF0F766E) else Color(0xFF6D28D9)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "All Applications (${apps.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAllSelected) Color(0xFF064E3B) else Color(0xFF3B1D73),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAllSelected) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF0F766E)
                            ) {
                                Text(
                                    text = "Active",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (pagedApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No matching applications",
                    fontSize = 12.sp,
                    color = Color(0xFF6B5B45),
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            pagedApps.forEachIndexed { idx, app ->
                val isSelected = selectedAppId == app.id
                val pastel = AdminAppDropdownPastels[idx % AdminAppDropdownPastels.size]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.5.dp)
                ) {
                    Surface(
                        onClick = {
                            onSelectApp(app)
                            onDismissRequest()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) Color(0xFFDDF3EC) else pastel.container,
                        border = BorderStroke(
                            if (isSelected) 1.5.dp else 1.dp,
                            if (isSelected) Color(0xFF0F766E) else pastel.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isSelected) Color(0xFF0F766E) else Color(app.primaryColorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (app.shortName.ifBlank { app.name }).take(2).uppercase(),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.name,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                    color = if (isSelected) Color(0xFF064E3B) else Color(0xFF1F2937),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${app.code.ifBlank { app.shortName }} • ${app.examCategory}",
                                    fontSize = 10.sp,
                                    color = if (isSelected) Color(0xFF0F766E) else Color(0xFF57534E),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFF0F766E)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = "Active",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = pastel.badgeBg
                                ) {
                                    Text(
                                        text = app.code.ifBlank { app.shortName }.take(6),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = pastel.badgeText,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Standard App Filter Dropdown for list headers (Pastel-Premium Compact Design)
 */
@Composable
fun AdminAppFilterDropdown(
    selectedAppFilter: String?,
    onAppFilterChanged: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val allApps = SampleData.appsListState
    val currentApp = remember(selectedAppFilter, allApps.size) { allApps.find { it.id == selectedAppFilter } }
    val isAll = selectedAppFilter == null || selectedAppFilter == "ALL"
    val label = if (isAll) "All Apps (${allApps.size})" else (currentApp?.name ?: selectedAppFilter ?: "App")

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = if (isAll) Color(0xFFFAF3E6) else Color(0xFFE4F4F0),
            border = BorderStroke(1.2.dp, if (isAll) Color(0xFFE0D1B8) else Color(0xFF0F766E))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isAll) Icons.Default.Public else Icons.Default.PhoneAndroid,
                    contentDescription = null,
                    tint = if (isAll) Color(0xFF8A4F17) else Color(0xFF0F766E),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isAll) Color(0xFF3F2E1A) else Color(0xFF064E3B),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    contentDescription = "Select App",
                    tint = if (isAll) Color(0xFF8A4F17) else Color(0xFF0F766E),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        PremiumAdminAppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            apps = allApps,
            selectedAppId = selectedAppFilter,
            onSelectApp = { app -> onAppFilterChanged(app.id) },
            includeAllAppsOption = true,
            onSelectAllApps = { onAppFilterChanged(null) }
        )
    }
}

/**
 * App Specific Context Bar
 * Displayed at the top of every APP-SPECIFIC section (Syllabus, MCQs, Users, Reports, App Dashboard, App Revenue)
 * Strictly guarantees that an Admin selecting App A sees ONLY App A's data!
 */
@Composable
fun AppSpecificContextBar(
    selectedAppId: String,
    onAppSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val appsList = SampleData.appsListState
    val currentApp = remember(selectedAppId, appsList.size) {
        appsList.find { it.id == selectedAppId } ?: appsList.first()
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF3E6)),
        border = BorderStroke(1.2.dp, Color(0xFFDFCEB4)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0F766E))
                    )
                    Text(
                        text = "APP-SPECIFIC CONTEXT",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF0F766E),
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFFFDECF0),
                    border = BorderStroke(1.dp, Color(0xFFF2BFD0))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color(0xFF9F1239),
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "ISOLATED",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF9F1239),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(currentApp.primaryColorHex)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhoneAndroid,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentApp.name,
                            color = Color(0xFF1F2937),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentApp.code} • ${currentApp.examCategory}",
                            color = Color(0xFF57534E),
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Compact Pastel-Premium App Selector Dropdown
                Box {
                    Surface(
                        onClick = { expanded = true },
                        color = Color(0xFFE4F4F0),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, Color(0xFF0F766E))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Switch App",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF064E3B),
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                contentDescription = "Switch App",
                                tint = Color(0xFF0F766E),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    PremiumAdminAppDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        apps = appsList,
                        selectedAppId = selectedAppId,
                        onSelectApp = { app -> onAppSelected(app.id) }
                    )
                }
            }
        }
    }
}

/**
 * Visual badge for App Identity across list views
 */
@Composable
fun AppBadgeChip(
    appId: String,
    modifier: Modifier = Modifier
) {
    val app = SampleData.appsListState.find { it.id == appId }
    val appName = app?.name ?: appId
    val appColor = Color(app?.primaryColorHex ?: 0xFF2563EB)

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = appColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, appColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(appColor)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = appName,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = appColor
            )
        }
    }
}
