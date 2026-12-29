package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SampleData
import com.example.model.SupportFaq
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.components.UnifiedLuxuryScreenTopBar
import com.example.util.ContactSupportManager
import kotlinx.coroutines.launch

enum class HelpSupportTab(val title: String) {
    CONTACT("Contact Us"),
    REPORT_ISSUE("Report Issue"),
    HELP_CENTER("Help Center")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpSupportScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    initialTab: HelpSupportTab = HelpSupportTab.CONTACT
) {
    LightStatusBarIcons()

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val config by ContactSupportManager.configState
    val activeApp = SampleData.getActiveApp()
    val packageInfo = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (e: Exception) {
            null
        }
    }
    val appVersion = packageInfo?.versionName ?: "1.0.0"

    LaunchedEffect(Unit) {
        ContactSupportManager.init(context)
    }

    var selectedTab by remember { mutableStateOf(initialTab) }

    // Luxurious Color Palette
    val ivoryBackground = Color(0xFFFFFDF5)
    val cardBackground = Color(0xFFFFFFFF)
    val purplePrimary = Color(0xFF581C87)
    val purpleSoft = Color(0xFFF5F3FF)
    val purpleBorder = Color(0xFFDDD6FE)
    val softGold = Color(0xFFD4AF37)
    val softGoldLight = Color(0xFFFEF3C7)
    val softGoldBorder = Color(0xFFFCD34D)
    val goldAccent = Color(0xFFB45309)
    val textPrimary = Color(0xFF1E293B)
    val textSecondary = Color(0xFF64748B)

    val copyAppName: () -> Unit = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("App Name", activeApp.name)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "App name copied successfully!", Toast.LENGTH_SHORT).show()
    }

    BackHandler {
        onBack()
    }

    Scaffold(
        topBar = {
            UnifiedLuxuryScreenTopBar(
                title = "Help & Support",
                subtitle = "${activeApp.name} • 24/7 Candidate Desk",
                emblemIcon = Icons.Default.SupportAgent,
                emblemBgColor = Color(0xFFFFF0CE),
                emblemBorderColor = Color(0xFFE7C47C),
                emblemTintColor = Color(0xFFD97706),
                titleColor = Color(0xFF2B1E28),
                subtitleColor = Color(0xFF6B5363),
                topBarBgColor = Color(0xFFFFF6EC),
                topBarBorderColor = Color(0xFFEBD7C2),
                headerTheme = com.example.ui.components.PremiumHeaderThemes.HelpSupport,
                onBack = onBack,
                onNavigateToHome = onNavigateToHome,
                trailingContent = {
                    IconButton(onClick = copyAppName) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy App Name",
                            tint = com.example.ui.components.PremiumHeaderThemes.HelpSupport.inkColor
                        )
                    }
                }
            )
        },
        containerColor = ivoryBackground
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // App Banner Header Card with Copy button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                color = purpleSoft,
                border = BorderStroke(1.2.dp, purpleBorder),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = softGoldLight,
                            border = BorderStroke(1.dp, softGoldBorder),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.SupportAgent,
                                    contentDescription = null,
                                    tint = purplePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = activeApp.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = purplePrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Exam: ${activeApp.examName} • v$appVersion",
                                fontSize = 11.sp,
                                color = textSecondary
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = copyAppName,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, softGold),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = goldAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Copy Name",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = goldAccent
                        )
                    }
                }
            }

            // Tab Row
            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = ivoryBackground,
                contentColor = purplePrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                HelpSupportTab.values().forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = {
                            Text(
                                text = tab.title,
                                fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp,
                                color = if (selectedTab == tab) purplePrimary else textSecondary
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Tab Content
            AnimatedContent(
                targetState = selectedTab,
                label = "HelpSupportTabTransition"
            ) { tab ->
                when (tab) {
                    HelpSupportTab.CONTACT -> ContactSupportTabSection(
                        appName = activeApp.name,
                        appVersion = appVersion,
                        config = config,
                        onCopyAppName = copyAppName
                    )
                    HelpSupportTab.REPORT_ISSUE -> ReportIssueTabSection(
                        appName = activeApp.name,
                        appVersion = appVersion,
                        config = config
                    )
                    HelpSupportTab.HELP_CENTER -> HelpCenterTabSection(
                        appName = activeApp.name,
                        config = config
                    )
                }
            }
        }
    }
}

/**
 * SECTION A: CONTACT SUPPORT
 */
@Composable
private fun ContactSupportTabSection(
    appName: String,
    appVersion: String,
    config: com.example.model.ContactUsConfig,
    onCopyAppName: () -> Unit
) {
    val context = LocalContext.current
    val purplePrimary = Color(0xFF581C87)
    val textPrimary = Color(0xFF1E293B)
    val textSecondary = Color(0xFF64748B)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE8DCC4)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Official Support Channels",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = purplePrimary
                    )
                    Text(
                        text = "Have questions regarding access, tests, or subscriptions? Connect directly through your preferred channel. The app name will be pre-filled automatically.",
                        fontSize = 12.5.sp,
                        color = textSecondary,
                        lineHeight = 17.sp
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Email Support
                    if (config.isEmailSupportEnabled) {
                        SupportChannelCard(
                            title = "Email Support Desk",
                            subtitle = config.supportEmail,
                            detail = "Response within 12-24 hours • Attach screenshots & details",
                            icon = Icons.Default.Email,
                            iconTint = Color(0xFF0284C7),
                            buttonText = "Send Email",
                            buttonColor = Color(0xFF0284C7),
                            onClick = {
                                ContactSupportManager.openEmailSupport(
                                    context = context,
                                    issueCategory = "Candidate Support Inquiry",
                                    customDetails = "",
                                    extraContext = "App: $appName (v$appVersion)"
                                )
                            }
                        )
                    }

                    // WhatsApp Support
                    if (config.isWhatsAppEnabled) {
                        SupportChannelCard(
                            title = "WhatsApp Support Desk",
                            subtitle = config.whatsappNumber,
                            detail = "Instant chat assistance • Quick queries & transaction checks",
                            icon = Icons.Default.Chat,
                            iconTint = Color(0xFF16A34A),
                            buttonText = "Chat on WhatsApp",
                            buttonColor = Color(0xFF16A34A),
                            onClick = {
                                ContactSupportManager.openWhatsAppSupport(
                                    context = context,
                                    issueCategory = "Support Request",
                                    customDetails = "",
                                    extraContext = "App: $appName (v$appVersion)"
                                )
                            }
                        )
                    }

                    // Telegram Support
                    if (config.isTelegramEnabled) {
                        SupportChannelCard(
                            title = "Telegram Channel & Helpdesk",
                            subtitle = config.telegramLink,
                            detail = "Community updates, alerts & direct messaging support",
                            icon = Icons.Default.Send,
                            iconTint = Color(0xFF0088CC),
                            buttonText = "Open Telegram",
                            buttonColor = Color(0xFF0088CC),
                            onClick = {
                                ContactSupportManager.openTelegramSupport(context)
                            }
                        )
                    }
                }
            }
        }

        item {
            // Working hours info
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFEF3C7),
                border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = Color(0xFF92400E),
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Operating Hours",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = Color(0xFF78350F)
                        )
                        Text(
                            text = "Monday to Saturday • 9:00 AM – 8:00 PM IST\nEmergency payment resolution tickets processed on Sundays.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF92400E)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportChannelCard(
    title: String,
    subtitle: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    buttonText: String,
    buttonColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFFDF9),
        border = BorderStroke(1.dp, Color(0xFFE8DCC4)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = iconTint.copy(alpha = 0.12f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1E293B))
                    Text(subtitle, fontSize = 12.sp, color = iconTint, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(detail, fontSize = 11.5.sp, color = Color(0xFF64748B))
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(40.dp)
            ) {
                Text(buttonText, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color.White)
            }
        }
    }
}

/**
 * SECTION B: REPORT AN ISSUE
 */
@Composable
private fun ReportIssueTabSection(
    appName: String,
    appVersion: String,
    config: com.example.model.ContactUsConfig
) {
    val context = LocalContext.current
    var issueTitle by remember { mutableStateOf("") }
    var issueDescription by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Bug / Crash") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var isSubmitted by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        selectedImageUri = uri
    }

    val categories = listOf("Bug / Crash", "Question / MCQ Error", "Payment Issue", "Content Missing", "UI / Glitch", "Other")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE8DCC4)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Report a Problem or Feedback",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF581C87)
                    )
                    Text(
                        text = "Found a bug, typo, or broken feature? Submit your issue directly to our developer team. System specifications and app version will be included.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF64748B)
                    )

                    // Category chips
                    Text("Select Category:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val isSelected = selectedCategory == cat
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, fontSize = 11.5.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF581C87),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    // Title
                    OutlinedTextField(
                        value = issueTitle,
                        onValueChange = { issueTitle = it },
                        label = { Text("Issue Title / Summary", fontSize = 12.sp) },
                        placeholder = { Text("e.g. Question 42 has an incorrect answer key", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    // Description
                    OutlinedTextField(
                        value = issueDescription,
                        onValueChange = { issueDescription = it },
                        label = { Text("Detailed Description", fontSize = 12.sp) },
                        placeholder = { Text("Explain what happened and what you expected to see...", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth().height(110.dp),
                        shape = RoundedCornerShape(12.dp)
                    )

                    // Attachment Button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                photoPickerLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AttachFile,
                                    contentDescription = null,
                                    tint = Color(0xFF581C87)
                                )
                                Text(
                                    text = if (selectedImageUri != null) "Screenshot Attached ✓" else "Attach Screenshot (Optional)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (selectedImageUri != null) Color(0xFF16A34A) else Color(0xFF475569)
                                )
                            }
                            if (selectedImageUri != null) {
                                TextButton(onClick = { selectedImageUri = null }) {
                                    Text("Remove", fontSize = 11.sp, color = Color.Red)
                                }
                            }
                        }
                    }

                    // Submission Options
                    Text("Submit via:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))

                    val issuePayload = "[$selectedCategory] $issueTitle\n\nDetails:\n$issueDescription\n\nApp: $appName (v$appVersion)"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (issueDescription.isBlank() && issueTitle.isBlank()) {
                                    Toast.makeText(context, "Please enter some details before submitting", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                ContactSupportManager.openEmailSupport(
                                    context = context,
                                    issueCategory = "Issue Report: $selectedCategory",
                                    customDetails = issuePayload,
                                    extraContext = "App: $appName (v$appVersion)"
                                )
                                isSubmitted = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Email, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Email", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                if (issueDescription.isBlank() && issueTitle.isBlank()) {
                                    Toast.makeText(context, "Please enter some details before submitting", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                ContactSupportManager.openWhatsAppSupport(
                                    context = context,
                                    issueCategory = "Issue Report: $selectedCategory",
                                    customDetails = issuePayload,
                                    extraContext = "App: $appName (v$appVersion)"
                                )
                                isSubmitted = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Chat, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                if (issueDescription.isBlank() && issueTitle.isBlank()) {
                                    Toast.makeText(context, "Please enter some details before submitting", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                ContactSupportManager.openTelegramSupport(
                                    context = context,
                                    issueCategory = "Issue Report: $selectedCategory",
                                    customDetails = issuePayload,
                                    extraContext = "App: $appName (v$appVersion)"
                                )
                                isSubmitted = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0088CC)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Send, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Telegram", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (isSubmitted) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFDCFCE7),
                            border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Support channel opened! Send your message to submit ticket.",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF14532D),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * SECTION C: HELP CENTER (FAQs, Account & Payments)
 */
@Composable
private fun HelpCenterTabSection(
    appName: String,
    config: com.example.model.ContactUsConfig
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("All Topics") }

    val categorizedFaqs = remember {
        listOf(
            "Login & Account" to SupportFaq("faq_1", "How do I sign in or resolve login issues?", "Our app uses 1-click Google Sign-In with your verified Gmail ID for seamless, instant access. If you face issues, ensure your Google Play services are updated or clear cache in Settings.", order = 1),
            "Login & Account" to SupportFaq("faq_2", "Can I log in on multiple devices?", "No. To protect your account integrity and test data security, licenses are restricted to one active smartphone device. Signing into a new device will sign you out of previous ones.", order = 2),
            "Payments & VIP" to SupportFaq("faq_3", "Google Play purchase completed but subscription is still locked?", "Check your subscription status in the app and confirm that you are signed in with the Google account that made the purchase. If access is still unavailable, contact support with your Google Play order ID.", order = 3),
            "Payments & VIP" to SupportFaq("faq_4", "How do I pay for an Android app subscription?", "Android app subscriptions are purchased through Google Play Billing. The payment methods available to you are shown in Google Play checkout.", order = 4),
            "Tests & Practice" to SupportFaq("faq_5", "How do I take Full-Length Mock Tests?", "Go to Mock Tests from your Home or Drawer, select a scheduled or generated mock test, review exam rules, and tap Start Test. Timer and negative marking are applied automatically.", order = 5),
            "Tests & Practice" to SupportFaq("faq_6", "Can I practice questions offline without internet?", "Yes! You can download practice sets and materials to your device using the Offline Downloads feature, accessible anytime via the side menu.", order = 6),
            "Tests & Practice" to SupportFaq("faq_7", "How do I report an error in a question or key?", "Use the Report Issue tab right here in this Help & Support section, or tap the Flag icon on any question card to notify our syllabus experts.", order = 7),
            "Login & Account" to SupportFaq("faq_8", "How do I reset my test scores or practice history?", "Open your Profile screen from the menu and navigate to 'Clear Progress & Reports' to reset specific categories independently.", order = 8)
        )
    }

    val filteredFaqs = remember(searchQuery, selectedCategoryFilter) {
        categorizedFaqs
            .filter { (category, faq) ->
                val matchesCategory = selectedCategoryFilter == "All Topics" ||
                    category.equals(selectedCategoryFilter, ignoreCase = true)
                val matchesQuery = searchQuery.isBlank() ||
                    faq.question.contains(searchQuery, ignoreCase = true) ||
                    faq.answer.contains(searchQuery, ignoreCase = true)
                matchesCategory && matchesQuery
            }
            .map { it.second }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search help topics, FAQs...", fontSize = 12.5.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF581C87)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFFD4AF37),
                    unfocusedBorderColor = Color(0xFFE2E8F0),
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                )
            )
        }

        // Quick Category Cards Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Pair("All Topics", Icons.Default.LibraryBooks),
                    Pair("Login & Account", Icons.Default.AccountCircle),
                    Pair("Payments & VIP", Icons.Default.WorkspacePremium),
                    Pair("Tests & Practice", Icons.Default.Quiz)
                ).forEach { (label, icon) ->
                    val isSelected = selectedCategoryFilter == label
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) Color(0xFF581C87) else Color.White,
                        border = BorderStroke(1.dp, if (isSelected) Color(0xFF581C87) else Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .clickable { selectedCategoryFilter = label }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) Color(0xFFFEF3C7) else Color(0xFF581C87),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else Color(0xFF1E293B)
                            )
                        }
                    }
                }
            }
        }

        // FAQ List
        items(filteredFaqs, key = { it.id }) { faq ->
            HelpCenterAccordionCard(faq = faq)
        }

        if (filteredFaqs.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.HelpOutline, null, tint = Color.Gray, modifier = Modifier.size(36.dp))
                    Text("No matching answers found", fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                    Text(
                        "Try searching different keywords or message us directly via the Contact tab.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun HelpCenterAccordionCard(faq: SupportFaq) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, if (expanded) Color(0xFFD4AF37) else Color(0xFFE8DCC4)),
        shadowElevation = if (expanded) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = faq.question,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B),
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = Color(0xFFB45309),
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    Divider(color = Color(0xFFF1F5F9))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = faq.answer,
                        fontSize = 12.5.sp,
                        color = Color(0xFF475569),
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}
