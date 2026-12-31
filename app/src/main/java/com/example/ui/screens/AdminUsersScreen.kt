package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.AdminUserModel
import com.example.model.SubscriptionSource
import com.example.model.UserAccountStatus
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.itemsIndexed
import com.example.ui.components.AdminPaginationControls
import com.example.ui.components.AppBadgeChip
import com.example.ui.components.AppSpecificContextBar
import com.example.util.AdminSessionManager
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.launch

@Composable
fun AdminUsersTab() {
    var selectedUser by remember { mutableStateOf<AdminUserModel?>(null) }

    if (selectedUser != null) {
        UserDetailsScreen(user = selectedUser!!, onBack = { selectedUser = null })
    } else {
        AdminUsersListScreen(onUserSelect = { selectedUser = it })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminUsersListScreen(onUserSelect: (AdminUserModel) -> Unit) {
    var selectedAppId by remember { mutableStateOf(SampleData.currentActiveAppId.value) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var isBackendLoading by remember(selectedAppId) { mutableStateOf(false) }
    var backendError by remember(selectedAppId) { mutableStateOf<String?>(null) }
    var backendSummary by remember(selectedAppId) { mutableStateOf<com.example.repository.PlatformAnalyticsSummary?>(null) }
    var backendUsers by remember(selectedAppId) { mutableStateOf<List<AdminUserModel>>(emptyList()) }
    var backendDirectoryLoaded by remember(selectedAppId) { mutableStateOf(false) }
    var loadGeneration by remember { mutableIntStateOf(0) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    val tabs = listOf("All Users", "Active", "Premium", "Blocked")

    LaunchedEffect(selectedAppId, reloadNonce) {
        val currentGen = ++loadGeneration
        val requestedAppNorm = com.example.util.TenantAuthManager.normalizeInternalAppId(selectedAppId)
        isBackendLoading = true
        backendError = null
        val summaryRes = com.example.repository.AdminAnalyticsRepository.fetchSummary(selectedAppId)
        if (currentGen != loadGeneration) return@LaunchedEffect
        summaryRes.onSuccess { summary ->
            backendSummary = summary
            if (!summary.available && !summary.error.isNullOrBlank()) {
                backendError = summary.error
            }
        }.onFailure { err ->
            backendError = err.message ?: "Unable to load server analytics."
        }
        val usersRes = com.example.repository.AdminAnalyticsRepository.fetchUsersPage(
            appId = selectedAppId,
            pageSize = 50
        )
        if (currentGen != loadGeneration) return@LaunchedEffect
        usersRes.onSuccess { page ->
            if (page.available) {
                backendDirectoryLoaded = true
                backendUsers = page.users
                page.users.forEach { remoteUser ->
                    if (SampleData.adminUsersState.none {
                            it.id == remoteUser.id &&
                                com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) ==
                                com.example.util.TenantAuthManager.normalizeInternalAppId(remoteUser.appId)
                        }
                    ) {
                        SampleData.adminUsersState.add(remoteUser)
                    }
                }
            } else if (!page.error.isNullOrBlank()) {
                backendError = backendError ?: page.error
            }
        }.onFailure { err ->
            backendError = backendError ?: (err.message ?: "Unable to load user directory.")
        }
        if (currentGen == loadGeneration) {
            isBackendLoading = false
        }
    }

    val selectedAppNorm = com.example.util.TenantAuthManager.normalizeInternalAppId(selectedAppId)
    val allAdminUsers = if (backendDirectoryLoaded) backendUsers else SampleData.adminUsersState
    // Strict App Isolation: Filter users strictly by normalized immutable appId.
    val appUsers = allAdminUsers.filter {
        com.example.util.TenantAuthManager.normalizeInternalAppId(it.appId) == selectedAppNorm
    }

    val tabFilteredUsers = remember(appUsers, selectedTabIndex) {
        when (selectedTabIndex) {
            1 -> appUsers.filter { it.status == UserAccountStatus.ACTIVE }
            2 -> appUsers.filter { it.isPremium }
            3 -> appUsers.filter { it.status == UserAccountStatus.BLOCKED }
            else -> appUsers
        }
    }

    val filteredUsers = remember(tabFilteredUsers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) tabFilteredUsers
        else tabFilteredUsers.filter { user ->
            user.email.lowercase().contains(q) ||
                user.name.lowercase().contains(q) ||
                user.id.lowercase().contains(q)
        }
    }

    var currentPage by remember(selectedAppId, selectedTabIndex, searchQuery) { mutableIntStateOf(0) }
    var pageSize by remember { mutableIntStateOf(25) }
    val pagedUsers = remember(filteredUsers, currentPage, pageSize) {
        val start = (currentPage * pageSize).coerceAtMost(filteredUsers.size)
        val end = (start + pageSize).coerceAtMost(filteredUsers.size)
        filteredUsers.subList(start, end)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F4FB))
    ) {
        // App Selector Context Bar (Strict Data Isolation)
        Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            AppSpecificContextBar(
                selectedAppId = selectedAppId,
                onAppSelected = { newAppId ->
                    selectedAppId = newAppId
                    SampleData.setActiveApp(newAppId, preserveAdminSession = true)
                }
            )
        }

        // Stats Header for the Selected App (prefers real server-side counts; never fabricates)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val summary = backendSummary?.takeIf { it.available }
            val totalLabel = summary?.totalRegisteredUsers?.toString() ?: if (isBackendLoading) "…" else "${appUsers.size}"
            val activeLabel = summary?.activeUsers30d?.toString() ?: if (isBackendLoading) "…" else "${appUsers.count { it.status == UserAccountStatus.ACTIVE }}"
            val proLabel = summary?.activeSubscriptions?.toString() ?: if (isBackendLoading) "…" else "${appUsers.count { it.isPremium }}"
            UserStatCard("Total", totalLabel, Color(0xFF0369A1), Modifier.weight(1f))
            UserStatCard("Active (30d)", activeLabel, Color(0xFF047857), Modifier.weight(1f))
            UserStatCard("Premium", proLabel, Color(0xFFC2410C), Modifier.weight(1f))
        }
        backendError?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .background(Color(0xFFFFF7ED), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Backend analytics unavailable: $err",
                    fontSize = 11.sp,
                    color = Color(0xFF9A3412),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { reloadNonce++ }) {
                    Text("Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Search Bar by Registered Gmail ID, Name or Firebase UID
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search by Candidate Gmail ID, Name or UID...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF5B21B6), modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFFFDF8FF),
                unfocusedContainerColor = Color(0xFFF6F2FF),
                focusedBorderColor = Color(0xFF5B21B6),
                unfocusedBorderColor = Color(0xFFC4B5FD)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 8.dp,
            containerColor = Color(0xFFEDE9FE),
            contentColor = Color(0xFF5B21B6),
            indicator = { tabPositions ->
                if (selectedTabIndex < tabPositions.size) {
                    TabRowDefaults.PrimaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = Color(0xFF5B21B6),
                        height = 3.dp,
                        shape = RectangleShape
                    )
                }
            },
            divider = { HorizontalDivider(color = Color(0xFFC4B5FD)) }
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTabIndex == index) Color(0xFF5B21B6) else Color(0xFF475569),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }

        if (filteredUsers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) "No users matching \"$searchQuery\" in ${SampleData.appsListState.find { it.id == selectedAppId }?.name ?: "this app"}."
                           else "No users found in this category for ${SampleData.appsListState.find { it.id == selectedAppId }?.name ?: "this app"}.",
                    color = Color(0xFF94A3B8),
                    fontSize = 13.sp
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    AdminPaginationControls(
                        currentPage = currentPage,
                        totalItems = filteredUsers.size,
                        pageSize = pageSize,
                        onPageChange = { currentPage = it },
                        onPageSizeChange = {
                            pageSize = it
                            currentPage = 0
                        }
                    )
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    val isExpanded = maxWidth >= 600.dp
                    if (isExpanded) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = pagedUsers,
                                key = { index, user -> "${currentPage}_${index}_${user.id}_${user.email}" }
                            ) { _, user ->
                                UserListItemCard(user = user, onClick = { onUserSelect(user) })
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = pagedUsers,
                                key = { index, user -> "${currentPage}_${index}_${user.id}_${user.email}" }
                            ) { _, user ->
                                UserListItemCard(user = user, onClick = { onUserSelect(user) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserStatCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Black, color = color, maxLines = 1, softWrap = false)
            Text(title, fontSize = 10.5.sp, color = Color(0xFF334155), maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun UserListItemCard(user: AdminUserModel, onClick: () -> Unit) {
    Surface(
        color = Color(0xFFFDF8FF),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier.size(42.dp).clip(CircleShape).background(Color(0xFFEFF6FF)),
                contentAlignment = Alignment.Center
            ) {
                Text(user.name.take(1).uppercase(), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = user.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    AppBadgeChip(appId = user.appId)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Email, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = user.email,
                        fontSize = 12.sp,
                        color = Color(0xFF1E293B),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "UID: ${user.id.take(18)}...",
                        fontSize = 10.5.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (user.isPremium) {
                        Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(4.dp)) {
                            Text("👑 ${user.subscriptionPlan ?: "Premium"}", color = Color(0xFFB45309), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    } else {
                        Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(4.dp)) {
                            Text("Free User", color = Color(0xFF475569), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    
                    val statusColor = when (user.status) {
                        UserAccountStatus.ACTIVE -> Color(0xFF10B981)
                        UserAccountStatus.BLOCKED -> Color(0xFFEF4444)
                        UserAccountStatus.PENDING -> Color(0xFFF59E0B)
                    }
                    val statusBg = statusColor.copy(alpha = 0.1f)
                    Surface(color = statusBg, shape = RoundedCornerShape(4.dp)) {
                        Text(if (user.isPremium) "ACTIVE PREMIUM" else user.status.name, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
                if (user.isPremium) {
                    val dateFmt = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
                    val actDate = user.activatedAt?.let { dateFmt.format(java.util.Date(it)) } ?: dateFmt.format(java.util.Date(user.registeredAt))
                    val expDate = user.expiresAt?.let { if (it > 0) dateFmt.format(java.util.Date(it)) else "Lifetime" } ?: "Open"
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("Activated: $actDate • Expires: $expDate", fontSize = 10.sp, color = Color(0xFF047857), fontWeight = FontWeight.Medium)
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFCBD5E1))
        }
    }
}

@Composable
fun UserDetailsScreen(user: AdminUserModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    val dateOnlyFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    var currentUser by remember(user.id) {
        mutableStateOf(SampleData.adminUsersState.find { it.id == user.id } ?: user)
    }

    var showAssignDialog by remember { mutableStateOf(false) }
    var showExtendDialog by remember { mutableStateOf(false) }
    var showRevokeDialog by remember { mutableStateOf(false) }
    var isUpdatingSubscription by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFFF8FAFC))) {
        // Header
        Surface(
            color = Color.White,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Candidate Account & Subscription",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentUser.email,
                        fontSize = 11.5.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Profile Card (UID & Registered Gmail)
            item {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(54.dp).clip(CircleShape).background(Color(0xFFEFF6FF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(currentUser.name.take(1).uppercase(), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(currentUser.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    AppBadgeChip(appId = currentUser.appId)
                                }
                                Text("Linked Candidate Account", fontSize = 11.sp, color = Color(0xFF10B981), fontWeight = FontWeight.SemiBold)
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFE2E8F0))

                        DetailRow(Icons.Default.Email, "Registered Gmail ID", currentUser.email)
                        DetailRow(Icons.Default.Fingerprint, "Firebase UID", currentUser.id)
                        DetailRow(Icons.Default.DateRange, "Registered At", dateFormat.format(Date(currentUser.registeredAt)))
                        DetailRow(Icons.Default.AccessTime, "Last Active At", dateFormat.format(Date(currentUser.lastActiveAt)))
                    }
                }
            }

            // Subscription Status Card
            item {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (currentUser.isPremium) Color(0xFFFDE68A) else Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = if (currentUser.isPremium) Color(0xFFD97706) else Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Subscription Entitlement",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = if (currentUser.isPremium) Color(0xFFFEF3C7) else Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (currentUser.isPremium) "ACTIVE PREMIUM" else "FREE TIER",
                                    color = if (currentUser.isPremium) Color(0xFFB45309) else Color(0xFF64748B),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFE2E8F0))

                        DetailRow(Icons.Default.Email, "Registered Gmail ID", currentUser.email)
                        DetailRow(Icons.Default.Fingerprint, "Firebase UID", currentUser.id)
                        DetailRow(Icons.Default.CardMembership, "Subscription Plan", currentUser.subscriptionPlan ?: if (currentUser.isPremium) "APPSC Pro Pass" else "Free Account")
                        
                        val actDateFormatted = currentUser.activatedAt?.let { dateFormat.format(Date(it)) } 
                            ?: if (currentUser.isPremium) dateFormat.format(Date(currentUser.registeredAt)) else "Not Activated"
                        DetailRow(Icons.Default.DateRange, "Activation Date", actDateFormatted)

                        val expDateFormatted = if (currentUser.isPremium) {
                            val exp = currentUser.expiresAt ?: 0L
                            if (exp > System.currentTimeMillis()) {
                                dateFormat.format(Date(exp))
                            } else if (exp > 0L) {
                                "${dateFormat.format(Date(exp))} (Expired)"
                            } else {
                                "Active (Lifetime / Open)"
                            }
                        } else {
                            "Not Active"
                        }
                        DetailRow(Icons.Default.EventBusy, "Expiry Date", expDateFormatted)

                        DetailRow(
                            Icons.Default.Verified,
                            "Subscription Status",
                            if (currentUser.isPremium) "ACTIVE PREMIUM" else "FREE TIER"
                        )

                        if (!currentUser.grantedByAdmin.isNullOrBlank()) {
                            DetailRow(Icons.Default.AdminPanelSettings, "Provisioned By", currentUser.grantedByAdmin!!)
                        }
                        if (!currentUser.grantReason.isNullOrBlank()) {
                            DetailRow(Icons.AutoMirrored.Filled.Notes, "Admin Notes", currentUser.grantReason!!)
                        }
                    }
                }
            }

            // Subscription Lifecycle Actions (Assign, Extend, Revoke)
            item {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Subscription Actions (UID & Gmail Bound)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))
                        Text("Assign, extend, update, or revoke access synchronized across Android and Web.", fontSize = 11.sp, color = Color(0xFF64748B))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showAssignDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CardMembership, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (currentUser.isPremium) "Update Plan" else "Assign Plan",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = { showExtendDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.MoreTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Extend Days",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (currentUser.isPremium) {
                            OutlinedButton(
                                onClick = { showRevokeDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                border = BorderStroke(1.dp, Color(0xFFDC2626)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Revoke Subscription Immediately", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Practice Stats
            item {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Practice History", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A), modifier = Modifier.padding(bottom = 10.dp))
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("${currentUser.totalMcqsAttempted}", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))
                                Text("MCQs Attempted", fontSize = 11.5.sp, color = Color(0xFF64748B))
                            }
                            Column {
                                Text("${currentUser.totalMockTestsAttempted}", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF0F172A))
                                Text("Mock Tests", fontSize = 11.5.sp, color = Color(0xFF64748B))
                            }
                            Column {
                                Text("${currentUser.averageAccuracy}%", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF2563EB))
                                Text("Accuracy", fontSize = 11.5.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }
            }

            // Notification Broadcast
            item {
                Button(
                    onClick = {
                        val now = System.currentTimeMillis()
                        val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                        val planSummary = if (currentUser.isPremium) {
                            val planTitle = currentUser.subscriptionPlan?.takeIf { it.isNotBlank() } ?: "Premium Membership"
                            val expiryText = currentUser.expiresAt?.takeIf { it > 0L }?.let {
                                " Valid until ${dateFmt.format(Date(it))}."
                            }.orEmpty()
                            "Your $planTitle subscription is now active.$expiryText Enjoy full access to all subjects, mock tests, and an ad-free learning experience."
                        } else {
                            "Your account details and preferences have been updated by the administrator. Please check your profile for the latest status."
                        }
                        val adminSender = AdminSessionManager.getAdminEmail(context)
                            .takeIf { it.isNotBlank() }
                            ?.let { "Learning Academy Admin ($it)" }
                            ?: "Learning Academy Admin"
                        val directNotification = com.example.model.AdminNotificationModel(
                            id = "notif-user-${currentUser.id.take(12)}-$now",
                            title = if (currentUser.isPremium) {
                                "Premium Subscription Assigned"
                            } else {
                                "Account Update for ${currentUser.name}"
                            },
                            message = "Hello ${currentUser.name},\n\n$planSummary\n\nIf you have any questions, please reach out through Help & Support or Contact Us.",
                            description = if (currentUser.isPremium) {
                                "Direct subscription assignment notification from Learning Academy Admin."
                            } else {
                                "Direct account update from Learning Academy Admin."
                            },
                            category = if (currentUser.isPremium) {
                                com.example.model.NotificationCategory.SUBSCRIPTION
                            } else {
                                com.example.model.NotificationCategory.IMPORTANT
                            },
                            audience = com.example.model.NotificationAudience.SPECIFIC,
                            status = com.example.model.NotificationStatus.SENT,
                            targetAppIds = listOf(currentUser.appId),
                            targetUserId = currentUser.id,
                            targetUserEmail = currentUser.email,
                            senderName = adminSender,
                            notificationType = if (currentUser.isPremium) "SUBSCRIPTION_ASSIGNED" else "ADMIN_DIRECT",
                            deepLink = if (currentUser.isPremium) "subscription" else null,
                            sentAt = now,
                            priority = "HIGH",
                            iconName = if (currentUser.isPremium) "star" else "siren",
                            isRead = false,
                            actionText = if (currentUser.isPremium) "View Subscription" else "Read Message"
                        )
                        SampleData.adminNotificationsState.add(0, directNotification)
                        com.example.util.FirebaseSyncManager.syncNotificationToFirestore(directNotification)
                        Toast.makeText(context, "Notification sent directly to ${currentUser.name}", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send Direct Push Notification", fontSize = 13.sp)
                }
            }

            // Account Status (Block / Unblock)
            item {
                if (currentUser.status == UserAccountStatus.BLOCKED) {
                    OutlinedButton(
                        onClick = {
                            val idx = SampleData.adminUsersState.indexOfFirst { it.id == currentUser.id }
                            if (idx != -1) {
                                val updated = currentUser.copy(status = UserAccountStatus.ACTIVE)
                                SampleData.adminUsersState[idx] = updated
                                currentUser = updated
                            }
                            Toast.makeText(context, "User ${currentUser.name} Unblocked & Synchronized", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Unblock Account", fontSize = 13.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            val idx = SampleData.adminUsersState.indexOfFirst { it.id == currentUser.id }
                            if (idx != -1) {
                                val updated = currentUser.copy(status = UserAccountStatus.BLOCKED)
                                SampleData.adminUsersState[idx] = updated
                                currentUser = updated
                            }
                            Toast.makeText(context, "User ${currentUser.name} Blocked & Synchronized", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Block Account", fontSize = 13.sp)
                    }
                }
            }
        }
    }

    // Assign Plan Dialog
    if (showAssignDialog) {
        val repoPlans by com.example.data.SubscriptionRepository.plans.collectAsState()
        val oneDayPassPrices by com.example.data.SubscriptionRepository.oneDayPassPriceByApp.collectAsState()
        val authoritativePlans = remember(currentUser.appId, repoPlans, oneDayPassPrices) {
            com.example.data.SubscriptionRepository.getAuthoritativePlansForApp(
                appId = currentUser.appId,
                includeInactive = false,
                includeOneDayPass = false
            )
        }
        val appDisplayName = remember(currentUser.appId) {
            SampleData.appsListState.find { it.id.equals(currentUser.appId, ignoreCase = true) }?.name
                ?: currentUser.appId
        }
        var selectedPlanId by remember(authoritativePlans) {
            mutableStateOf(
                authoritativePlans.find { it.isBestValue }?.id
                    ?: authoritativePlans.firstOrNull()?.id
                    ?: ""
            )
        }
        val selectedPlan = authoritativePlans.find { it.id == selectedPlanId } ?: authoritativePlans.firstOrNull()
        val previewNow = remember(selectedPlan?.id) { System.currentTimeMillis() }
        val previewExpiry = remember(selectedPlan?.durationDays, previewNow) {
            previewNow + ((selectedPlan?.durationDays ?: 30).toLong() * 86_400_000L)
        }
        val previewDateFmt = remember { java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()) }

        AlertDialog(
            onDismissRequest = { if (!isUpdatingSubscription) showAssignDialog = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Assign Authoritative Plan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Candidate: ${currentUser.email}", fontSize = 12.sp, color = Color(0xFF475569))
                    Surface(
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "Exam App: $appDisplayName (${currentUser.appId})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1D4ED8),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (authoritativePlans.isEmpty()) {
                        Surface(
                            color = Color(0xFFFEF2F2),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No active subscription plans found for ${currentUser.appId}. Create or enable a plan first.",
                                fontSize = 12.sp,
                                color = Color(0xFF991B1B),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        authoritativePlans.forEach { plan ->
                            val isSelected = selectedPlan?.id == plan.id
                            Surface(
                                color = if (isSelected) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF2563EB) else Color(0xFFE2E8F0)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedPlanId = plan.id }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${plan.iconEmoji} ${plan.name}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = if (isSelected) Color(0xFF1D4ED8) else Color(0xFF0F172A),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${plan.currencySymbol}${plan.price} ${plan.currency}",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 13.5.sp,
                                            color = Color(0xFF047857)
                                        )
                                    }
                                    Text(
                                        text = "Plan ID: ${plan.id} • ${plan.subtitle.ifBlank { "Full App Access" }}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    Text(
                                        text = "Duration: ${plan.durationDays} Days • Status: ${plan.status.name}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF059669),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (plan.features.isNotEmpty()) {
                                        Text(
                                            text = "Features: ${plan.features.take(3).joinToString(" • ")}",
                                            fontSize = 10.5.sp,
                                            color = Color(0xFF475569),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (selectedPlan != null) {
                            Surface(
                                color = Color(0xFFF0FDF4),
                                border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Confirmation Summary",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color(0xFF166534)
                                    )
                                    Text(
                                        text = "Plan: ${selectedPlan.name} (${selectedPlan.id})",
                                        fontSize = 11.sp,
                                        color = Color(0xFF15803D)
                                    )
                                    Text(
                                        text = "Authoritative Price: ${selectedPlan.currencySymbol}${selectedPlan.price} ${selectedPlan.currency} • Duration: ${selectedPlan.durationDays} Days",
                                        fontSize = 11.sp,
                                        color = Color(0xFF15803D)
                                    )
                                    Text(
                                        text = "Validity: ${previewDateFmt.format(java.util.Date(previewNow))} → ${previewDateFmt.format(java.util.Date(previewExpiry))}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF14532D)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosen = selectedPlan ?: return@Button
                        val adminEmail = AdminSessionManager.getAdminEmail(context)
                        scope.launch {
                            isUpdatingSubscription = true
                            try {
                                val entitlement = com.example.service.SubscriptionPaymentVerificationService
                                    .getInstance(context)
                                    .manageAdminSubscription(
                                        userId = currentUser.id,
                                        planId = chosen.id,
                                        planTitle = chosen.name,
                                        durationDays = chosen.durationDays,
                                        expectedPriceRupees = chosen.price,
                                        action = "GRANT",
                                        reason = "Authoritative plan ${chosen.id} assigned by tenant administrator",
                                        appId = currentUser.appId
                                    )
                                currentUser = currentUser.copy(
                                    isPremium = true,
                                    subscriptionPlan = entitlement.planTitle,
                                    activatedAt = entitlement.startDate,
                                    expiresAt = entitlement.expiryTimestamp,
                                    subscriptionSource = SubscriptionSource.ADMIN_GRANTED,
                                    grantedByAdmin = adminEmail
                                )
                                SampleData.assignOrUpdateUserSubscription(
                                    userId = currentUser.id,
                                    userEmail = currentUser.email,
                                    planTitle = entitlement.planTitle,
                                    durationDays = chosen.durationDays,
                                    adminEmail = adminEmail,
                                    action = "ASSIGN",
                                    appId = currentUser.appId,
                                    reason = "Plan ${chosen.id} assigned by $adminEmail",
                                    planId = chosen.id,
                                    amountRupees = entitlement.amountRupees
                                )
                                SampleData.ensureAdminUser(currentUser)
                                showAssignDialog = false
                                Toast.makeText(
                                    context,
                                    "${chosen.name} (${chosen.currencySymbol}${chosen.price}) assigned to ${currentUser.email}.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } catch (error: Exception) {
                                Toast.makeText(
                                    context,
                                    error.localizedMessage ?: "The tenant-scoped subscription update failed.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                isUpdatingSubscription = false
                            }
                        }
                    },
                    enabled = !isUpdatingSubscription && selectedPlan != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(if (isUpdatingSubscription) "Assigning..." else "Confirm & Assign")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAssignDialog = false },
                    enabled = !isUpdatingSubscription
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Extend Subscription Dialog
    if (showExtendDialog) {
        val extensionOptions = listOf(30, 60, 90, 180, 360)
        var selectedDays by remember { mutableIntStateOf(30) }
        val baseTime = maxOf(System.currentTimeMillis(), currentUser.expiresAt ?: 0L)
        val previewNewExpiry = baseTime + selectedDays.toLong() * 86_400_000L
        val dateFmt = remember { java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()) }

        AlertDialog(
            onDismissRequest = { if (!isUpdatingSubscription) showExtendDialog = false },
            title = {
                Column {
                    Text("Extend Subscription Validity", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Candidate: ${currentUser.email} • App: ${currentUser.appId}", fontSize = 12.sp, color = Color(0xFF64748B))
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select additional days to extend validity. Automatically adds to existing expiry.", fontSize = 12.sp, color = Color(0xFF64748B))
                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(extensionOptions) { days ->
                            FilterChip(
                                selected = selectedDays == days,
                                onClick = { selectedDays = days },
                                label = { Text("+$days d", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    Surface(
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "New Expiry Preview: ${dateFmt.format(java.util.Date(previewNewExpiry))} (+$selectedDays Days)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF065F46),
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val adminEmail = AdminSessionManager.getAdminEmail(context)
                        scope.launch {
                            isUpdatingSubscription = true
                            try {
                                val entitlement = com.example.service.SubscriptionPaymentVerificationService
                                    .getInstance(context)
                                    .manageAdminSubscription(
                                        userId = currentUser.id,
                                        planId = "",
                                        planTitle = currentUser.subscriptionPlan ?: "Pro Extension",
                                        durationDays = selectedDays,
                                        action = "EXTEND",
                                        reason = "Subscription extension",
                                        appId = currentUser.appId
                                    )
                                currentUser = currentUser.copy(
                                    isPremium = true,
                                    subscriptionPlan = entitlement.planTitle,
                                    activatedAt = entitlement.startDate,
                                    expiresAt = entitlement.expiryTimestamp,
                                    subscriptionSource = SubscriptionSource.ADMIN_GRANTED,
                                    grantedByAdmin = adminEmail
                                )
                                SampleData.ensureAdminUser(currentUser)
                                showExtendDialog = false
                                Toast.makeText(context, "Subscription extended for ${currentUser.email}.", Toast.LENGTH_SHORT).show()
                            } catch (error: Exception) {
                                Toast.makeText(
                                    context,
                                    error.localizedMessage ?: "The tenant-scoped subscription update failed.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                isUpdatingSubscription = false
                            }
                        }
                    },
                    enabled = !isUpdatingSubscription,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text(if (isUpdatingSubscription) "Updating..." else "Confirm Extension")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExtendDialog = false },
                    enabled = !isUpdatingSubscription
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Revoke Subscription Dialog
    if (showRevokeDialog) {
        var reasonText by remember { mutableStateOf("Manual administrative revocation") }

        AlertDialog(
            onDismissRequest = { showRevokeDialog = false },
            title = { Text("Revoke Subscription?", fontWeight = FontWeight.Bold, color = Color(0xFFDC2626)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Are you sure you want to revoke Premium subscription for ${currentUser.email} (UID: ${currentUser.id})?", fontSize = 13.sp)
                    OutlinedTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = { Text("Revocation Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val adminEmail = AdminSessionManager.getAdminEmail(context)
                        scope.launch {
                            isUpdatingSubscription = true
                            try {
                                com.example.service.SubscriptionPaymentVerificationService
                                    .getInstance(context)
                                    .manageAdminSubscription(
                                        userId = currentUser.id,
                                        planTitle = "",
                                        durationDays = 0,
                                        action = "REVOKE",
                                        reason = reasonText,
                                        appId = currentUser.appId
                                    )
                                currentUser = currentUser.copy(
                                    isPremium = false,
                                    subscriptionPlan = null,
                                    expiresAt = 0L,
                                    subscriptionSource = SubscriptionSource.NONE,
                                    grantReason = "Revoked by $adminEmail: $reasonText"
                                )
                                SampleData.ensureAdminUser(currentUser)
                                showRevokeDialog = false
                                Toast.makeText(context, "Subscription revoked for ${currentUser.email}.", Toast.LENGTH_SHORT).show()
                            } catch (error: Exception) {
                                Toast.makeText(
                                    context,
                                    error.localizedMessage ?: "The tenant-scoped subscription update failed.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                isUpdatingSubscription = false
                            }
                        }
                    },
                    enabled = !isUpdatingSubscription,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Revoke Access")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(17.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = Color(0xFF64748B),
            fontSize = 12.5.sp,
            modifier = Modifier.weight(0.9f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF0F172A),
            fontSize = 13.sp,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.1f)
        )
    }
}
