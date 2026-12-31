package com.example.ui.screens

import androidx.activity.compose.BackHandler
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.model.LegalDocType
import com.example.model.LegalDocument
import com.example.model.SupportFaq
import com.example.repository.AppRepository
import com.example.ui.theme.LocalAppConfig
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.components.UnifiedLuxuryScreenTopBar
import com.example.util.PrivacyPolicyUrls
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Data Classes for Sectioned Documents and Social Configuration
data class DocSection(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val order: Int = 0
)

data class AdminContactSettings(
    val supportEmail: String? = null,
    val supportPhone: String? = null,
    val whatsappNumber: String? = null,
    val whatsappLink: String? = null,
    val telegramId: String? = null,
    val telegramLink: String? = null,
    val supportWebsite: String? = null,
    val socialLinks: List<SocialLink> = emptyList()
)

data class SocialLink(
    val platform: String,
    val url: String,
    val value: String
)

/**
 * Normalizes section keys into specific LegalDocType.
 */
fun parseSection(section: String?): LegalDocType? {
    if (section.isNullOrBlank()) return null
    val s = section.trim().lowercase()
    return when {
        s == "faq" || s == "faqs" || s.contains("faq") -> LegalDocType.FAQ
        s == "privacy" || s.contains("privacy") -> LegalDocType.PRIVACY_POLICY
        s == "terms" || s.contains("terms") || s.contains("condition") -> LegalDocType.TERMS_CONDITIONS
        s == "refund" || s.contains("refund") || s.contains("cancel") -> LegalDocType.REFUND_CANCELLATION
        s == "about" || s.contains("about") -> LegalDocType.ABOUT_US
        s == "contact" || s.contains("contact") -> LegalDocType.CONTACT_US
        s == "help" || s.contains("help") -> LegalDocType.HELP_CENTER
        s.contains("subscription") -> LegalDocType.SUBSCRIPTION_TERMS
        s.contains("disclaimer") -> LegalDocType.DISCLAIMER
        s.contains("copyright") -> LegalDocType.COPYRIGHT_POLICY
        s.contains("report") -> LegalDocType.REPORTING_POLICY
        s.contains("shipping") || s.contains("delivery") -> LegalDocType.SHIPPING_DELIVERY
        s.contains("grievance") -> LegalDocType.GRIEVANCE_POLICY
        s.contains("deletion") || s.contains("retention") -> LegalDocType.DATA_DELETION
        s.contains("acceptable") -> LegalDocType.ACCEPTABLE_USE
        s.contains("third_party") || s.contains("third-party") -> LegalDocType.THIRD_PARTY_DISCLOSURE
        s.contains("security") -> LegalDocType.SECURITY_COMPLIANCE
        s.contains("academic") -> LegalDocType.ACADEMIC_INTEGRITY
        s.contains("cookie") -> LegalDocType.COOKIE_POLICY
        else -> LegalDocType.values().find { it.id.equals(s, ignoreCase = true) || it.name.equals(s, ignoreCase = true) }
    }
}

// Helpers for color parsing and iconography
fun parseColorHex(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (e: Exception) {
        fallback
    }
}

fun getIconForName(iconName: String?): ImageVector {
    return when (iconName?.lowercase()?.trim()) {
        "shield", "privacy", "security" -> Icons.Default.Shield
        "assignment", "terms", "rules" -> Icons.Default.Assignment
        "currencyexchange", "refund", "card", "payment" -> Icons.Default.CurrencyExchange
        "star", "subscription", "premium" -> Icons.Default.Star
        "delete", "remove", "trash", "danger" -> Icons.Default.Delete
        "info", "disclaimer", "about" -> Icons.Default.Info
        "copyright", "patent" -> Icons.Default.Copyright
        "flag", "report" -> Icons.Default.Flag
        "contactsupport", "contact", "support", "helpdesk" -> Icons.Default.ContactSupport
        "quiz", "faq", "question" -> Icons.Default.Quiz
        "help", "guide", "manual" -> Icons.Default.Help
        "business", "company", "office" -> Icons.Default.Business
        "email", "mail" -> Icons.Default.Email
        "phone", "call" -> Icons.Default.Phone
        "chat", "whatsapp" -> Icons.Default.Chat
        "send", "telegram" -> Icons.Default.Send
        "language", "website", "web" -> Icons.Default.Language
        "gavel", "legal" -> Icons.Default.Gavel
        "account", "profile", "user" -> Icons.Default.AccountCircle
        "history" -> Icons.Default.History
        "notifications", "bell" -> Icons.Default.Notifications
        "settings", "gear" -> Icons.Default.Settings
        else -> Icons.Default.Info
    }
}

fun getIconForType(type: LegalDocType): ImageVector {
    return when (type) {
        LegalDocType.PRIVACY_POLICY -> Icons.Default.Shield
        LegalDocType.TERMS_CONDITIONS -> Icons.Default.Assignment
        LegalDocType.REFUND_CANCELLATION -> Icons.Default.CurrencyExchange
        LegalDocType.SUBSCRIPTION_TERMS -> Icons.Default.Star
        LegalDocType.DISCLAIMER -> Icons.Default.Info
        LegalDocType.COPYRIGHT_POLICY -> Icons.Default.Copyright
        LegalDocType.REPORTING_POLICY -> Icons.Default.Flag
        LegalDocType.CONTACT_US -> Icons.Default.ContactSupport
        LegalDocType.FAQ -> Icons.Default.Quiz
        LegalDocType.HELP_CENTER -> Icons.Default.Help
        LegalDocType.ABOUT_US -> Icons.Default.Business
        LegalDocType.SHIPPING_DELIVERY -> Icons.Default.LocalShipping
        LegalDocType.COOKIE_POLICY -> Icons.Default.Info
        LegalDocType.SECURITY_COMPLIANCE -> Icons.Default.Security
        LegalDocType.ACADEMIC_INTEGRITY -> Icons.Default.School
        LegalDocType.GRIEVANCE_POLICY -> Icons.Default.Gavel
        LegalDocType.ACCEPTABLE_USE -> Icons.Default.CheckCircle
        LegalDocType.DATA_DELETION -> Icons.Default.Delete
        LegalDocType.THIRD_PARTY_DISCLOSURE -> Icons.Default.Info
        LegalDocType.AML_FINANCIAL_POLICY -> Icons.Default.Info
        LegalDocType.IP_INFRINGEMENT_NOTICE -> Icons.Default.Gavel
        LegalDocType.EDUCATOR_PARTNER_AGREEMENT -> Icons.Default.Work
        LegalDocType.STUDENT_CODE_OF_CONDUCT -> Icons.Default.Person
        LegalDocType.API_DEVELOPER_TERMS -> Icons.Default.Code
        else -> Icons.Default.Info
    }
}

// Light theme semantic system
fun getScreenAccentColor(type: LegalDocType?): Color {
    if (type == null) return Color(0xFF2563EB) // Blue for Hub
    return when (type) {
        LegalDocType.PRIVACY_POLICY -> Color(0xFF059669) // Green/Teal
        LegalDocType.TERMS_CONDITIONS -> Color(0xFFD97706) // Orange/Amber
        LegalDocType.REFUND_CANCELLATION -> Color(0xFF2563EB) // Blue
        LegalDocType.FAQ -> Color(0xFF7C3AED) // Purple
        LegalDocType.ABOUT_US -> Color(0xFF4F46E5) // Indigo
        LegalDocType.CONTACT_US -> Color(0xFFE11D48) // Crimson Red
        LegalDocType.HELP_CENTER -> Color(0xFF0D9488) // Teal
        else -> Color(0xFF2563EB)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalSupportCenterScreen(
    initialSection: String? = null,
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {}
) {
    LightStatusBarIcons()

    val config = LocalAppConfig.current
    val context = LocalContext.current
    var publishedPolicyWebView by remember { mutableStateOf<WebView?>(null) }
    val publishedPolicyUrl = remember(config.appId) { PrivacyPolicyUrls.forApp(config.appId) }
    val database = remember { AppDatabase.getDatabase(context) }
    val repository = remember(config.appId) { AppRepository(database, config.appId) }
    val uriHandler = LocalUriHandler.current

    val allDocs by repository.allLegalDocuments.collectAsStateWithLifecycle()
    val allFaqs by repository.allFaqs.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        com.example.util.FirebaseSyncManager.fetchAndSyncLegalSupport(repository) { success ->
            android.util.Log.d("PrivacyTermsScreen", "Firestore LegalSupport Sync success=$success")
        }
    }

    // Filter documents and FAQs for the active app
    val defaultDocs = remember(config.appId) {
        SampleData.getDefaultLegalDocs().mapIndexed { index, doc -> doc.copy(order = index) }
    }
    val appDocs = remember(allDocs, defaultDocs, config.appId) {
        com.example.util.LegalDocumentCatalogHelper.consolidateApprovedForApp(
            configuredDocs = allDocs,
            defaultDocs = defaultDocs,
            activeAppId = config.appId
        )
    }
    val appFaqs = remember(allFaqs, config.appId) {
        val filtered = allFaqs.filter { it.isEnabled && (it.mappedAppIds.isEmpty() || it.mappedAppIds.contains(config.appId)) }
        if (filtered.isNotEmpty()) filtered else SampleData.getDefaultFaqs()
    }

    val initialParsedSection = remember(initialSection) { parseSection(initialSection) }
    var currentSection by remember(initialSection) {
        mutableStateOf<LegalDocType?>(initialParsedSection)
    }
    val sectionHistory = remember(initialSection) { mutableStateListOf<LegalDocType?>() }
    var lastRecordedSection by remember(initialSection) { mutableStateOf<LegalDocType?>(initialParsedSection) }
    var isPoppingSection by remember { mutableStateOf(false) }

    LaunchedEffect(currentSection) {
        if (isPoppingSection) {
            isPoppingSection = false
            lastRecordedSection = currentSection
        } else if (currentSection != lastRecordedSection) {
            sectionHistory.removeAll { it == currentSection }
            if (sectionHistory.lastOrNull() != lastRecordedSection) {
                sectionHistory.add(lastRecordedSection)
            }
            lastRecordedSection = currentSection
        }
    }

    val activeDoc = remember(currentSection, appDocs) {
        if (currentSection == null) null
        else appDocs.find { it.type == currentSection }
    }

    LaunchedEffect(appDocs, initialSection) {
        val initialType = parseSection(initialSection)
        if (
            initialType != null &&
            initialType != LegalDocType.PRIVACY_POLICY &&
            appDocs.none { it.type == initialType }
        ) {
            currentSection = null
        }
    }

    val accentColor = getScreenAccentColor(currentSection)

    val handleBack: () -> Unit = {
        if (currentSection == LegalDocType.PRIVACY_POLICY && publishedPolicyWebView?.canGoBack() == true) {
            publishedPolicyWebView?.goBack()
        } else if (sectionHistory.isNotEmpty()) {
            isPoppingSection = true
            currentSection = sectionHistory.removeAt(sectionHistory.lastIndex)
        } else if (initialSection == null && currentSection != null) {
            isPoppingSection = true
            currentSection = null
        } else {
            onBack()
        }
    }

    BackHandler {
        handleBack()
    }

    val currentTitle = when (currentSection) {
        LegalDocType.FAQ -> "Frequently Asked Questions"
        LegalDocType.PRIVACY_POLICY -> "Privacy Policy"
        LegalDocType.TERMS_CONDITIONS -> "Terms & Conditions"
        LegalDocType.REFUND_CANCELLATION -> "Refund & Cancellation"
        LegalDocType.ABOUT_US -> "About Us"
        LegalDocType.CONTACT_US -> "Contact Us"
        LegalDocType.HELP_CENTER -> "Help Centre"
        LegalDocType.SUBSCRIPTION_TERMS -> "Subscription Terms"
        LegalDocType.DISCLAIMER -> "Disclaimer"
        LegalDocType.COPYRIGHT_POLICY -> "Copyright Policy"
        LegalDocType.REPORTING_POLICY -> "Question Reporting Policy"
        LegalDocType.SHIPPING_DELIVERY -> "Shipping & Digital Delivery Policy"
        LegalDocType.COOKIE_POLICY -> "Cookie & Tracking Policy"
        LegalDocType.SECURITY_COMPLIANCE -> "Security Compliance"
        LegalDocType.ACADEMIC_INTEGRITY -> "Academic Integrity Policy"
        LegalDocType.GRIEVANCE_POLICY -> "Grievance Redressal Policy"
        LegalDocType.ACCEPTABLE_USE -> "Acceptable Use Policy"
        LegalDocType.DATA_DELETION -> "Data Deletion & Retention"
        LegalDocType.THIRD_PARTY_DISCLOSURE -> "Third-Party Disclosure"
        LegalDocType.AML_FINANCIAL_POLICY -> "AML & Financial Compliance Policy"
        LegalDocType.IP_INFRINGEMENT_NOTICE -> "Intellectual Property Infringement Notice"
        LegalDocType.EDUCATOR_PARTNER_AGREEMENT -> "Educator & Content Partner Agreement"
        LegalDocType.STUDENT_CODE_OF_CONDUCT -> "Student Code of Conduct"
        LegalDocType.API_DEVELOPER_TERMS -> "API & Developer Terms of Service"
        null -> "${config.appName.ifBlank { "Official" }} Help & Support"
        else -> currentSection?.title ?: "Legal & Support"
    }

    if (currentSection == LegalDocType.CONTACT_US) {
        ContactUsScreen(
            onBack = handleBack,
            onNavigateToHome = onNavigateToHome,
            onNavigateToFaq = { currentSection = LegalDocType.FAQ },
            onNavigateToHelpCenter = { currentSection = LegalDocType.HELP_CENTER }
        )
        return
    }

    val goldAccent = Color(0xFFD97706)
    val headerIcon = activeDoc?.iconName?.let { getIconForName(it) } ?: currentSection?.let { getIconForType(it) } ?: Icons.Default.Support

    Scaffold(
        topBar = {
            UnifiedLuxuryScreenTopBar(
                title = currentTitle,
                subtitle = "${config.appName.ifBlank { "Exam Prep" }} • Official Support & Legal",
                emblemIcon = headerIcon,
                emblemBgColor = Color(0xFFFFF0CE),
                emblemBorderColor = Color(0xFFE7C47C),
                emblemTintColor = Color(0xFFD97706),
                titleColor = Color(0xFF2B1E28),
                subtitleColor = Color(0xFF6B5363),
                topBarBgColor = Color(0xFFFFF6EC),
                topBarBorderColor = Color(0xFFEBD7C2),
                headerTheme = com.example.ui.components.PremiumHeaderThemes.forLegalSection(currentSection),
                onBack = handleBack,
                onNavigateToHome = onNavigateToHome
            )
        },
        containerColor = Color(0xFFFAF8F3)
    ) { paddingVals ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFFDF9),
                            Color(0xFFFAF7F0),
                            Color(0xFFF6F1E6)
                        )
                    )
                )
                .padding(paddingVals)
        ) {
            AnimatedContent(
                targetState = currentSection,
                transitionSpec = {
                    slideInHorizontally { width -> width } + fadeIn() togetherWith
                            slideOutHorizontally { width -> -width } + fadeOut()
                },
                label = "LegalSupportTransition"
            ) { targetSection ->
                when (targetSection) {
                    LegalDocType.PRIVACY_POLICY -> {
                        PublishedPrivacyPolicyView(
                            url = publishedPolicyUrl,
                            onWebViewCreated = { publishedPolicyWebView = it }
                        )
                    }
                    LegalDocType.FAQ -> {
                        DedicatedFaqView(
                            faqs = appFaqs,
                            accentColor = goldAccent,
                            onNavigateToContact = { currentSection = LegalDocType.CONTACT_US }
                        )
                    }
                    LegalDocType.CONTACT_US -> {
                        ContactUsScreen(
                            onBack = handleBack,
                            onNavigateToFaq = { currentSection = LegalDocType.FAQ },
                            onNavigateToHelpCenter = { currentSection = LegalDocType.HELP_CENTER }
                        )
                    }
                    LegalDocType.HELP_CENTER -> {
                        DedicatedHelpCenterView(
                            config = config,
                            doc = activeDoc,
                            onNavigateToFaqs = { currentSection = LegalDocType.FAQ },
                            onNavigateToContact = { currentSection = LegalDocType.CONTACT_US },
                            accentColor = goldAccent
                        )
                    }
                    LegalDocType.ABOUT_US -> {
                        DedicatedAboutUsView(
                            config = config,
                            doc = activeDoc,
                            accentColor = goldAccent
                        )
                    }
                    null -> {
                        LegalSupportHubView(
                            appDocs = appDocs,
                            onSelectItem = { selectedType -> currentSection = selectedType }
                        )
                    }
                    else -> {
                        val targetDoc = activeDoc ?: LegalDocument(
                            type = targetSection ?: LegalDocType.PRIVACY_POLICY,
                            title = currentTitle,
                            content = "Content is currently being updated. Please check back shortly.",
                            mappedAppIds = emptyList()
                        )

                        DedicatedLegalDocumentView(
                            doc = targetDoc,
                            appName = config.appName,
                            accentColor = goldAccent,
                            onNavigateToContact = { currentSection = LegalDocType.CONTACT_US }
                        )
                    }
                }
            }
        }
    }

}

@Composable
private fun PublishedPrivacyPolicyView(
    url: String?,
    onWebViewCreated: (WebView?) -> Unit
) {
    val context = LocalContext.current
    var isLoading by remember(url) { mutableStateOf(url != null) }
    var loadFailed by remember(url) { mutableStateOf(url == null) }
    var webView by remember(url) { mutableStateOf<WebView?>(null) }
    val currentWebView = rememberUpdatedState(webView)

    DisposableEffect(url) {
        onDispose {
            currentWebView.value?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
            webView = null
            onWebViewCreated(null)
        }
    }

    if (url == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "A valid app-specific Privacy Policy URL is not configured. Please contact Learning Academy support.",
                color = Color(0xFF475569),
                textAlign = TextAlign.Center
            )
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest
                        ): Boolean {
                            val uri = request.url
                            if (
                                uri.scheme == "https" &&
                                uri.host.equals(Uri.parse(PrivacyPolicyUrls.BASE_URL).host, ignoreCase = true)
                            ) {
                                return false
                            }
                            if (uri.scheme !in setOf("https", "mailto", "tel")) return true
                            return try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                true
                            } catch (e: Exception) {
                                android.util.Log.w("PrivacyTermsScreen", "Unable to open policy link: ${uri.scheme}", e)
                                Toast.makeText(context, "Could not open this link.", Toast.LENGTH_SHORT).show()
                                true
                            }
                        }

                        override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: android.graphics.Bitmap?) {
                            isLoading = true
                            loadFailed = false
                        }

                        override fun onPageFinished(view: WebView?, pageUrl: String?) {
                            isLoading = false
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                isLoading = false
                                loadFailed = true
                            }
                        }
                    }
                    webView = this
                    onWebViewCreated(this)
                    loadUrl(url)
                }
            },
            update = { view ->
                if (view.url != url) view.loadUrl(url)
            }
        )

        if (isLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
        if (loadFailed) {
            Card(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "The published Privacy Policy could not be loaded. Check your connection and try again.",
                        color = Color(0xFF334155),
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { webView?.reload() }) { Text("Retry") }
                        TextButton(
                            onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (e: Exception) {
                                    android.util.Log.w("PrivacyTermsScreen", "Unable to open the public policy URL.", e)
                                    Toast.makeText(context, "Could not open the public policy URL.", Toast.LENGTH_LONG).show()
                                }
                            }
                        ) {
                            Text("Open in browser")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DedicatedLegalDocumentView(
    doc: LegalDocument,
    appName: String,
    accentColor: Color,
    onNavigateToContact: () -> Unit
) {
    val scrollState = rememberScrollState()
    val resolvedAppName = appName.ifBlank { "Official Exam Prep" }
    val processedContent = remember(doc.content, resolvedAppName) {
        doc.content.replace("{{APP_NAME}}", resolvedAppName)
            .replace("{{COMPANY_NAME}}", "$resolvedAppName Academic Systems")
    }

    val sections = remember(doc.sectionsJson) {
        if (!doc.sectionsJson.isNullOrBlank()) {
            try {
                val typeToken = object : TypeToken<List<DocSection>>() {}.type
                Gson().fromJson<List<DocSection>>(doc.sectionsJson, typeToken).sortedBy { it.order }
            } catch (e: Exception) {
                emptyList()
            }
        } else emptyList()
    }

    // Pre-defined default detailed sections for core policies if database sections are empty
    val fallbackSections = remember(doc.type) {
        when (doc.type) {
            LegalDocType.REFUND_CANCELLATION -> listOf(
                DocSection("ref_1", "1. Google Play Refund Requests", "Refund eligibility for Android app subscriptions follows applicable Google Play policies and procedures."),
                DocSection("ref_2", "2. Duplicate or Unexpected Charges", "If you believe you were charged more than once, review the purchase in Google Play and contact support with the Google Play order ID so the transaction can be checked."),
                DocSection("ref_3", "3. Refund Eligibility", "Access to digital content does not by itself determine refund eligibility. Refund requests are handled under applicable Google Play policies and consumer protection laws."),
                DocSection("ref_4", "4. Subscription Cancellation", "Manage or cancel an Android app subscription in Google Play under Payments & subscriptions > Subscriptions. Check Google Play for the applicable renewal and access terms."),
                DocSection("ref_5", "5. Google Play Refund Process", "Refund requests for Android app subscriptions follow applicable Google Play policies and procedures. Eligibility, request options and processing details depend on the purchase and the rules that apply."),
                DocSection("ref_6", "6. Payment Disputes", "We review payment disputes fairly and handle them in accordance with applicable Google Play procedures and law."),
                DocSection("ref_7", "7. Dedicated Billing Support Helpdesk", "Need clarification regarding a billing deduction? Reach out directly to our official candidate support desk at sobhadhanaraju1@gmail.com or WhatsApp +91 94935 12768.")
            )
            LegalDocType.TERMS_CONDITIONS -> listOf(
                DocSection("t_1", "1. Binding Agreement Acceptance", "By downloading, registering, or using $resolvedAppName, you agree to comply with and be bound by these legal, governing terms."),
                DocSection("t_2", "2. Single Candidate User License", "We grant you an individual, non-exclusive, non-transferable license to access premium exam questions strictly for personal preparation."),
                DocSection("t_3", "3. Candidate Account Security", "You are fully responsible for guarding your Google account and login credentials. Do not share your credentials with anyone."),
                DocSection("t_4", "4. Intellectual Property Rights", "The entire bank of MCQs, mock test structures, subject descriptions, explanations, and visual icons are protected intellectual property."),
                DocSection("t_5", "5. Subscription Payments", "Android app subscriptions are purchased through Google Play Billing. Prices, renewal terms and available payment methods are shown in Google Play before purchase."),
                DocSection("t_6", "6. Renewals & Cancellation", "Subscriptions renew according to the terms shown in Google Play. Manage or cancel a subscription in Google Play under Payments & subscriptions > Subscriptions."),
                DocSection("t_7", "7. Strictly Prohibited Platform Usage", "Redistributing, scraping, screen-recording, or publishing our proprietary question banks onto other websites will trigger legal notices."),
                DocSection("t_8", "8. Accuracy & Material 'As-Is' Warranty", "Our teachers verify questions with extreme care. However, exam materials are delivered 'as-is' without legal warranties of absolute success."),
                DocSection("t_9", "9. Uptime & Server Maintenance Windows", "We aim for 99.9% server availability. Regular system security checks are scheduled during off-peak hours with brief prior notifications."),
                DocSection("t_10", "10. Comprehensive Liability Limitations", "$resolvedAppName is not liable for mock score fluctuations, exam results, or smartphone hardware performance compatibility limitations."),
                DocSection("t_11", "11. Terms Breach Account Termination", "Violating intellectual property agreements or attempting system attacks will result in immediate profile bans with no refund of active plans."),
                DocSection("t_12", "12. Governing Jurisdiction & Regulations", "These terms are interpreted and governed under state and federal educational guidelines and laws of the country."),
                DocSection("t_13", "13. Scheduled Amendments & Variations", "We periodically update and vary terms to support new exam features. Continuous usage of the app implies agreement to updated terms.")
            )
            LegalDocType.SHIPPING_DELIVERY -> listOf(
                DocSection("ship_1", "1. 100% Digital Educational Service", "$resolvedAppName (operated by Learning Academy) provides digital study material, topic-wise MCQs, and online mock tests inside the mobile application. No physical books or tangible items are shipped."),
                DocSection("ship_2", "2. Subscription Payment & Activation", "Android app subscriptions are purchased through Google Play Billing. After a purchase is verified, the corresponding subscription entitlement is activated in your account."),
                DocSection("ship_3", "3. Shipping & Handling Charges (₹0 Nil)", "Because all preparation sets and mock exams are delivered digitally over the internet inside the Android app, shipping and handling charges are ₹0 across all subscription plans."),
                DocSection("ship_4", "4. Delayed Activation Support", "If your Google Play purchase is complete but subscription access is unavailable, contact support with your Google Play order ID.")
            )
            else -> emptyList()
        }
    }

    val activeSections = if (sections.isNotEmpty()) sections else fallbackSections

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Document Meta Summary Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = doc.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentColor.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "OFFICIAL POLICY",
                            fontSize = 9.sp,
                            color = accentColor,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val updatedDate = if (doc.lastUpdated > 0) {
                    SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()).format(Date(doc.lastUpdated))
                } else "15 March 2026"

                Text(
                    text = "Last Updated: $updatedDate",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Quick Summary Box
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = accentColor.copy(alpha = 0.05f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.15f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Quick Summary",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when (doc.type) {
                            LegalDocType.REFUND_CANCELLATION -> "Digital packages (Mock Tests & Current Affairs) are activated instantly and are non-refundable. Exception reviews are strictly processed for double transactions within 24 hours."
                            LegalDocType.TERMS_CONDITIONS -> "Your access to Learning Academy mocks and notes constitutes a binding agreement. Redistribution or bulk scraping of our exam databases is strictly prohibited."
                            LegalDocType.SHIPPING_DELIVERY -> "Digital educational subscriptions are purchased through Google Play Billing and activated in the app after the purchase is verified. No physical shipping applies."
                            else -> "Our policies are designed to maintain academic integrity, transparent billing, and user security. If you have inquiries, write to support."
                        },
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // Sectioned Content Cards
        if (activeSections.isNotEmpty()) {
            activeSections.forEach { section ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(2.dp, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = section.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E293B)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = section.content.replace("{{APP_NAME}}", "Learning Academy"),
                            fontSize = 13.sp,
                            color = Color(0xFF334155),
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        } else {
            // Raw Fallback content card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(1.dp, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = processedContent,
                        fontSize = 13.sp,
                        color = Color(0xFF334155),
                        lineHeight = 20.sp
                    )
                }
            }
        }

        // Bottom "Need Help" Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Still have questions?",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Our candidate care team is available 24/7 to resolve billing, technical, or content inquiries.",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onNavigateToContact,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(Icons.Default.ContactSupport, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Contact Support Hub", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun DedicatedFaqView(
    faqs: List<SupportFaq>,
    accentColor: Color,
    onNavigateToContact: () -> Unit = {}
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedIssueDialog by remember { mutableStateOf<String?>(null) }

    val categories = listOf("All", "Account", "Subscription", "Payments", "Mock Tests", "Current Affairs", "Technical", "Refunds")

    val defaultFaqs = remember {
        listOf(
            SupportFaq("df_1", "Can I log in on multiple devices?", "No. To protect your account integrity and prevent unauthorized access, licenses are strictly restricted to one active smartphone device. Signing into a new device will automatically sign you out of the previous one.", order = 1),
            SupportFaq("df_2", "How do I sign in or resolve login issues?", "Our platform uses 1-click Google Sign-In with your verified Gmail ID for seamless, instant access. If you face issues, ensure your Google Play services are updated or contact our support team at sobhadhanaraju1@gmail.com.", order = 2),
            SupportFaq("df_3", "Are there free trial mock tests available?", "Yes! We provide free full-length mock tests, subject-wise practice sets, and daily current affairs digests to help you experience the platform's value before upgrading.", order = 3),
            SupportFaq("df_4", "How do I upgrade to the PRO plan?", "Tap the Subscription card on your dashboard or profile screen, choose a plan and complete the purchase through Google Play Billing.", order = 4),
            SupportFaq("df_5", "How do I pay for an Android app subscription?", "Android app subscriptions are purchased through Google Play Billing. Google Play checkout shows the payment methods available to you.", order = 5),
            SupportFaq("df_6", "Google Play purchase completed but subscription is not unlocked.", "Confirm that you are signed in with the Google account that made the purchase. If access is still unavailable, contact support with your Google Play order ID.", order = 6),
            SupportFaq("df_7", "How do I report an error in an MCQ or Mock Test?", "Tap the 'Flag' icon on the question card during practice to submit errors directly to our content team.", order = 7),
            SupportFaq("df_8", "Can I pause an active mock test and resume later?", "Yes! Practice sessions are auto-saved locally, allowing you to resume exactly where you left off at any time.", order = 8)
        )
    }

    val activeFaqs = if (faqs.isNotEmpty()) faqs else defaultFaqs

    val filteredFaqs = remember(activeFaqs, searchQuery, selectedCategory) {
        activeFaqs.filter {
            val matchesSearch = it.question.contains(searchQuery, ignoreCase = true) ||
                    it.answer.contains(searchQuery, ignoreCase = true)
            val matchesCat = if (selectedCategory == "All") true else {
                when (selectedCategory) {
                    "Account" -> it.question.contains("account", ignoreCase = true) || it.question.contains("login", ignoreCase = true) || it.question.contains("otp", ignoreCase = true) || it.question.contains("device", ignoreCase = true)
                    "Subscription" -> it.question.contains("subscription", ignoreCase = true) || it.question.contains("pro", ignoreCase = true) || it.question.contains("trial", ignoreCase = true) || it.question.contains("upgrade", ignoreCase = true)
                    "Payments" -> it.question.contains("payment", ignoreCase = true) || it.question.contains("gateway", ignoreCase = true) || it.question.contains("debited", ignoreCase = true)
                    "Mock Tests" -> it.question.contains("mock", ignoreCase = true) || it.question.contains("mcq", ignoreCase = true) || it.question.contains("resume", ignoreCase = true)
                    "Current Affairs" -> it.question.contains("current", ignoreCase = true) || it.question.contains("affairs", ignoreCase = true)
                    "Refunds" -> it.question.contains("refund", ignoreCase = true) || it.question.contains("debited", ignoreCase = true)
                    else -> true
                }
            }
            matchesSearch && matchesCat
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
    ) {
        // Luxury Header Banner
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFFFFDF9),
                border = BorderStroke(1.2.dp, Color(0xFFD4AF37).copy(alpha = 0.55f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFFFFBEB),
                                    Color(0xFFFFFDF9),
                                    Color(0xFFFDF8EC)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFFEF3C7))
                                .border(1.dp, Color(0xFFD4AF37).copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Quiz, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Frequently Asked Questions",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1E293B)
                            )
                            Text(
                                text = "Instant answers for aspirants • Verified Help Center",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF9A7B2C)
                            )
                        }
                    }
                }
            }
        }

        // Search Input Card
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(2.dp, RoundedCornerShape(14.dp)),
                placeholder = { Text("Search frequently asked questions...", color = Color(0xFF94A3B8), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFFB45309)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xFF64748B))
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFFC59B27),
                    unfocusedBorderColor = Color(0xFFE8DCC4),
                    focusedContainerColor = Color(0xFFFFFDF9),
                    unfocusedContainerColor = Color(0xFFFFFDF9),
                    focusedTextColor = Color(0xFF1E293B),
                    unfocusedTextColor = Color(0xFF1E293B)
                ),
                singleLine = true
            )
        }

        // Horizontal Category Chips
        item {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { category ->
                    val isSelected = selectedCategory == category
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = category },
                        label = { Text(category, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFFEF3C7),
                            selectedLabelColor = Color(0xFF92400E),
                            containerColor = Color(0xFFFFFDF9),
                            labelColor = Color(0xFF475569)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = Color(0xFFE8DCC4),
                            selectedBorderColor = Color(0xFFD4AF37)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(34.dp)
                    )
                }
            }
        }

        // FAQs Results List
        if (filteredFaqs.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFFFDF9),
                    border = BorderStroke(1.dp, Color(0xFFE8DCC4)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Quiz, contentDescription = null, tint = Color(0xFFC59B27), modifier = Modifier.size(42.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("No matching FAQs found", color = Color(0xFF1E293B), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Connect directly with our candidate support team on WhatsApp or Email.", color = Color(0xFF64748B), fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        } else {
            items(filteredFaqs) { faq ->
                FaqAccordionItem(faq, accentColor = Color(0xFFB45309))
            }
        }

        // Direct Contact Channels Card inside FAQ
        item {
            LuxuryDirectChannelsStrip(
                onEmailClick = {
                    com.example.util.ContactSupportManager.openEmailSupport(
                        context = context,
                        issueCategory = "FAQ & General Help Inquiry"
                    )
                },
                onWhatsAppClick = {
                    com.example.util.ContactSupportManager.openWhatsAppSupport(
                        context = context,
                        issueCategory = "FAQ & General Help Inquiry"
                    )
                },
                onTelegramClick = {
                    com.example.util.ContactSupportManager.openTelegramSupport(context = context)
                },
                onOpenContactHub = onNavigateToContact
            )
        }
    }

    if (selectedIssueDialog != null) {
        SmartSupportIssueDialog(
            issueCategory = selectedIssueDialog!!,
            onDismiss = { selectedIssueDialog = null }
        )
    }
}

@Composable
private fun DedicatedContactView(
    config: com.example.model.AppConfiguration,
    doc: LegalDocument?,
    accentColor: Color
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    // Parse contact channels from admin if exists
    val adminSettings = remember(doc?.socialLinksJson) {
        if (!doc?.socialLinksJson.isNullOrBlank()) {
            try {
                Gson().fromJson(doc.socialLinksJson, AdminContactSettings::class.java)
            } catch (e: Exception) {
                null
            }
        } else null
    }

    val email = adminSettings?.supportEmail?.ifBlank { null } ?: config.supportEmail
    val phone = adminSettings?.supportPhone?.ifBlank { null } ?: config.supportPhone
    val whatsappVal = adminSettings?.whatsappNumber?.ifBlank { null } ?: config.whatsappNumber
    val whatsappLink = adminSettings?.whatsappLink?.ifBlank { null } ?: config.whatsappLink
    val telegramVal = adminSettings?.telegramId?.ifBlank { null } ?: config.telegramId
    val telegramLink = adminSettings?.telegramLink?.ifBlank { null } ?: config.telegramLink
    val website = adminSettings?.supportWebsite?.ifBlank { null } ?: config.apiBaseUrl
    val socialLinks = adminSettings?.socialLinks ?: emptyList()

    // Form inputs state
    var nameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var selectedSubject by remember { mutableStateOf("Billing & Subscriptions") }
    var messageInput by remember { mutableStateOf("") }
    var isScreenshotAttached by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val subjects = listOf("Billing & Subscriptions", "Mock Test Query", "Academic Content Doubts", "App Crash & Sync Errors", "Refund Reversal Requests")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
    ) {
        // Tagline
        item {
            Column {
                Text(
                    text = "We're Here to Help",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                Text(
                    text = "Reach out via our direct support networks below.",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
        }

        // Direct support cards 2x2 simulated grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ContactChannelCard(
                            title = "Email Support",
                            value = email.ifBlank { "sobhadhanaraju1@gmail.com" },
                            buttonText = "Send Email",
                            accentColor = accentColor,
                            icon = Icons.Default.Email,
                            onClick = {
                                val targetMail = email.ifBlank { "sobhadhanaraju1@gmail.com" }
                                try {
                                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("mailto:$targetMail")
                                        putExtra(Intent.EXTRA_SUBJECT, "[${config.appName}] Support Request")
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    uriHandler.openUri("mailto:$targetMail")
                                }
                            }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ContactChannelCard(
                            title = "WhatsApp Support",
                            value = whatsappVal.ifBlank { "+91 94935 12768" },
                            buttonText = "Chat Now",
                            accentColor = Color(0xFF10B981),
                            icon = Icons.Default.Chat,
                            onClick = {
                                val cleanNum = whatsappVal.ifBlank { "919493512768" }.replace(Regex("[^0-9]"), "")
                                val targetWa = whatsappLink.ifBlank { "https://wa.me/$cleanNum" }
                                try {
                                    uriHandler.openUri(targetWa)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "WhatsApp: +91 94935 12768", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ContactChannelCard(
                            title = "Call Helpline",
                            value = phone.ifBlank { "+91 94935 12768" },
                            buttonText = "Call Now",
                            accentColor = accentColor,
                            icon = Icons.Default.Phone,
                            onClick = {
                                val num = phone.ifBlank { "+919493512768" }
                                try {
                                    val intent = Intent(Intent.ACTION_DIAL).apply {
                                        data = Uri.parse("tel:$num")
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Call: +91 94935 12768", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ContactChannelCard(
                            title = "Telegram Support",
                            value = telegramVal.ifBlank { "@DHANARAJU0" },
                            buttonText = "Open Telegram",
                            accentColor = Color(0xFF0088CC),
                            icon = Icons.Default.Send,
                            onClick = {
                                val targetTg = telegramLink.ifBlank { "https://t.me/DHANARAJU0" }
                                try {
                                    uriHandler.openUri(targetTg)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Telegram: t.me/DHANARAJU0", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        }

        // Send a message interactive form card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(2.dp, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Send Us a Message",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Your Display Name", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = Color(0xFFCBD5E1)
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Your Registered Email", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = Color(0xFFCBD5E1)
                        )
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Select Inquiry Subject:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                    Spacer(modifier = Modifier.height(6.dp))

                    // Chip group for category subjects
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(subjects) { subject ->
                            val isSel = selectedSubject == subject
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedSubject = subject },
                                label = { Text(subject, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accentColor,
                                    selectedLabelColor = Color.White,
                                    containerColor = Color(0xFFF1F5F9),
                                    labelColor = Color(0xFF475569)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        label = { Text("Describe your support query in detail...", fontSize = 12.sp) },
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = Color(0xFFCBD5E1)
                        )
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Simulated File Attachment Picker Button
                    OutlinedButton(
                        onClick = { isScreenshotAttached = !isScreenshotAttached },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, if (isScreenshotAttached) Color(0xFF10B981) else Color(0xFFCBD5E1)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isScreenshotAttached) Color(0xFFECFDF5) else Color.Transparent
                        )
                    ) {
                        Icon(
                            imageVector = if (isScreenshotAttached) Icons.Default.CheckCircle else Icons.Default.AttachFile,
                            contentDescription = null,
                            tint = if (isScreenshotAttached) Color(0xFF10B981) else Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isScreenshotAttached) "Screenshot Attached (img_receipt.png)" else "Attach Receipt/Screenshot (Optional)",
                            color = if (isScreenshotAttached) Color(0xFF065F46) else Color(0xFF475569),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            if (nameInput.isBlank() || emailInput.isBlank() || messageInput.isBlank()) {
                                Toast.makeText(context, "Please fill in all details before submitting.", Toast.LENGTH_SHORT).show()
                            } else {
                                isSubmitting = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        enabled = !isSubmitting
                    ) {
                        if (isSubmitting) {
                            com.example.ui.components.PremiumRainbowLoader(
                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                customDiameter = 20.dp,
                                showHaloBackdrop = false,
                                contentDesc = "Submitting support request",
                                testTag = "support_request_loading_spinner"
                            )
                        } else {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Submit Support Request", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Support operational hours
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(1.dp, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Candidate Care Hours",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• Monday to Saturday: 9:00 AM - 6:00 PM IST\n• Sunday & Holidays: Urgent email ticketing reviews.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }

    if (isSubmitting) {
        AlertDialog(
            onDismissRequest = { isSubmitting = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Ticket Submitted!", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = "Thank you $nameInput! Your support ticket on '$selectedSubject' has been received successfully.\n\nOur candidate assistants will review your request and contact you at $emailInput within 2-4 working hours.",
                    fontSize = 13.sp,
                    color = Color(0xFF475569)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isSubmitting = false
                        nameInput = ""
                        emailInput = ""
                        messageInput = ""
                        isScreenshotAttached = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Text("Got it")
                }
            }
        )
    }
}

@Composable
private fun ContactChannelCard(
    title: String,
    value: String,
    buttonText: String,
    accentColor: Color,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
            Text(value, fontSize = 10.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            ) {
                Text(buttonText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DedicatedHelpCenterView(
    config: com.example.model.AppConfiguration,
    doc: LegalDocument?,
    onNavigateToFaqs: () -> Unit,
    onNavigateToContact: () -> Unit,
    accentColor: Color
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedIssueCategory by remember { mutableStateOf<String?>(null) }
    var expandedQuestionIndex by remember { mutableStateOf<Int?>(0) }

    LaunchedEffect(Unit) {
        com.example.util.ContactSupportManager.init(context)
    }
    val supportConfig by com.example.util.ContactSupportManager.configState
    val activeApp = remember { com.example.data.SampleData.getActiveApp() }
    val appTitle = activeApp.name.ifBlank { config.appName.ifBlank { "Exam Prep" } }

    data class HelpCenterTopic(
        val title: String,
        val subtitle: String,
        val icon: ImageVector,
        val iconTint: Color,
        val iconBg: Color
    )

    val popularTopics = remember {
        listOf(
            HelpCenterTopic("Subscription & Billing", "PRO unlock, receipts & validity", Icons.Default.WorkspacePremium, Color(0xFFB45309), Color(0xFFFEF3C7)),
            HelpCenterTopic("Payment Issue", "UPI debit, failed order or refund", Icons.Default.Payment, Color(0xFF047857), Color(0xFFECFDF5)),
            HelpCenterTopic("Login / Account Help", "Gmail sign-in, account access & sync", Icons.Default.LockPerson, Color(0xFF1D4ED8), Color(0xFFEFF6FF)),
            HelpCenterTopic("Mock Test / Practice Issue", "Timer, rank, score or pause help", Icons.Default.Timer, Color(0xFF7C3AED), Color(0xFFF5F3FF)),
            HelpCenterTopic("Report Question Mistake", "Wrong answer key or translation", Icons.Default.Flag, Color(0xFFBE123C), Color(0xFFFFF1F2)),
            HelpCenterTopic("Current Affairs & Notes", "Daily digests, PDFs & bilingual sets", Icons.Default.MenuBook, Color(0xFF0F766E), Color(0xFFF0FDFA)),
            HelpCenterTopic("Technical Bug / Crash", "Slow loading, display or audio issue", Icons.Default.BugReport, Color(0xFFB45309), Color(0xFFFEF3C7)),
            HelpCenterTopic("Feature Request / Feedback", "Suggest new exams or improvements", Icons.Default.AutoAwesome, Color(0xFF9A7B2C), Color(0xFFFEF9E7))
        )
    }

    val filteredTopics = remember(popularTopics, searchQuery) {
        if (searchQuery.isBlank()) popularTopics
        else popularTopics.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                    it.subtitle.contains(searchQuery, ignoreCase = true)
        }
    }

    val popularQs = remember {
        listOf(
            Pair(
                "My payment was debited via UPI, how do I unlock PRO immediately?",
                "If your payment was deducted and your plan hasn't activated automatically within 2 minutes, tap the WhatsApp Support card (+91 94935 12768) or Email (sobhadhanaraju1@gmail.com) with your 12-digit UPI Reference ID for priority activation."
            ),
            Pair(
                "How do I switch between English and Bilingual/Regional language in Mock Tests?",
                "You can switch your preferred exam medium anytime from the Language switcher in the Top Bar, Profile settings, or directly inside the Practice Arena header."
            ),
            Pair(
                "How do I report an incorrect answer key or translation error in a question?",
                "Tap 'Report Question Mistake' above or tap the Flag icon on any MCQ card during practice. Your report is sent with the Question ID directly to our academic verification team."
            ),
            Pair(
                "Can I access my subscription if I change my phone?",
                "Yes! Simply sign in with the same registered mobile number or Google account on your new device and tap 'Restore Purchases' in the Subscription screen."
            )
        )
    }

    val filteredQs = remember(popularQs, searchQuery) {
        if (searchQuery.isBlank()) popularQs
        else popularQs.filter {
            it.first.contains(searchQuery, ignoreCase = true) ||
                    it.second.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 36.dp)
    ) {
        // 1. Luxury Champagne-Gold Hero Header Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFFFFFDF9),
                border = BorderStroke(1.4.dp, Color(0xFFD4AF37).copy(alpha = 0.65f)),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFFFFBEB),
                                    Color(0xFFFFFDF9),
                                    Color(0xFFFBF5E6)
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF3C7),
                            border = BorderStroke(1.dp, Color(0xFFD4AF37).copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = null,
                                    tint = Color(0xFFB45309),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "$appTitle • Official Help Center",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF92400E)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFFECFDF5),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF10B981))
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Live Support",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF047857)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "How can we assist your preparation today?",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E293B),
                        lineHeight = 24.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Reach our dedicated candidate care team via Email, WhatsApp, or Telegram, or select an issue category below for guided assistance.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF64748B),
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Search Bar inside Hero Card
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                "Search help topics, billing, mock tests, account...",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.5.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = Color(0xFFB45309)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xFF64748B))
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFC59B27),
                            unfocusedBorderColor = Color(0xFFE2D5B8),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedTextColor = Color(0xFF1E293B),
                            unfocusedTextColor = Color(0xFF1E293B)
                        ),
                        singleLine = true
                    )
                }
            }
        }

        // 2. Responsive Direct Contact Action Cards (Email, WhatsApp, Telegram)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Direct Official Support Channels",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E293B)
                    )
                    Text(
                        text = supportConfig.fastSupportBadge,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF9A7B2C)
                    )
                }

                // 3 Responsive Luxury Channel Cards
                HelpCenterLuxuryChannelCard(
                    title = "WhatsApp Priority Support",
                    subtitle = "Instant chat for payment, account & technical help",
                    contactValue = supportConfig.whatsappNumber.ifBlank { "+91 94935 12768" },
                    badgeText = "FASTEST • < 15 MIN",
                    icon = Icons.Default.Chat,
                    iconTint = Color(0xFF047857),
                    iconBg = Color(0xFFECFDF5),
                    buttonText = "Chat on WhatsApp",
                    buttonColor = Color(0xFF059669),
                    onClick = {
                        com.example.util.ContactSupportManager.openWhatsAppSupport(
                            context = context,
                            issueCategory = "Help Center Inquiry"
                        )
                    }
                )

                HelpCenterLuxuryChannelCard(
                    title = "Official Email Support Desk",
                    subtitle = "Detailed queries, billing receipts & feedback",
                    contactValue = supportConfig.supportEmail.ifBlank { "sobhadhanaraju1@gmail.com" },
                    badgeText = "OFFICIAL DESK",
                    icon = Icons.Default.Email,
                    iconTint = Color(0xFFB45309),
                    iconBg = Color(0xFFFEF3C7),
                    buttonText = "Send Email",
                    buttonColor = Color(0xFFB45309),
                    onClick = {
                        com.example.util.ContactSupportManager.openEmailSupport(
                            context = context,
                            issueCategory = "Help Center Inquiry"
                        )
                    }
                )

                HelpCenterLuxuryChannelCard(
                    title = "Telegram Updates & Support",
                    subtitle = "Exam alerts, daily PDFs & aspirant support channel",
                    contactValue = "t.me/DHANARAJU0",
                    badgeText = "COMMUNITY & HELP",
                    icon = Icons.Default.Send,
                    iconTint = Color(0xFF0369A1),
                    iconBg = Color(0xFFF0F9FF),
                    buttonText = "Join Telegram",
                    buttonColor = Color(0xFF0284C7),
                    onClick = {
                        com.example.util.ContactSupportManager.openTelegramSupport(context = context)
                    }
                )
            }
        }

        // 3. Interactive Support Categories Grid (2 columns)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Issue Category for Guided Help",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E293B)
                    )
                    Text(
                        text = "Tap any topic",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF9A7B2C)
                    )
                }

                for (i in filteredTopics.indices step 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (j in 0..1) {
                            val index = i + j
                            if (index < filteredTopics.size) {
                                val topic = filteredTopics[index]
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFFFFFDF9),
                                    border = BorderStroke(1.dp, Color(0xFFE8DCC4)),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            selectedIssueCategory = topic.title
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(topic.iconBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = topic.icon,
                                                contentDescription = null,
                                                tint = topic.iconTint,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = topic.title,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF1E293B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = topic.subtitle,
                                                fontSize = 10.5.sp,
                                                color = Color(0xFF64748B),
                                                maxLines = 2,
                                                lineHeight = 13.5.sp,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 4. Expandable Popular Questions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Top Candidate Questions",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E293B)
                    )
                    TextButton(
                        onClick = onNavigateToFaqs,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "View All FAQs →",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309)
                        )
                    }
                }

                filteredQs.forEachIndexed { idx, pair ->
                    val isExpanded = expandedQuestionIndex == idx
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFFFDF9),
                        border = BorderStroke(
                            1.dp,
                            if (isExpanded) Color(0xFFD4AF37) else Color(0xFFE8DCC4)
                        ),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                expandedQuestionIndex = if (isExpanded) null else idx
                            }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = pair.first,
                                    fontSize = 13.sp,
                                    color = Color(0xFF1E293B),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = Color(0xFFB45309),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            AnimatedVisibility(visible = isExpanded) {
                                Column {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider(color = Color(0xFFE8DCC4))
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = pair.second,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF475569),
                                        lineHeight = 18.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Support Hours & Dedicated Contact Us CTA Footer
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFFFFDF9),
                border = BorderStroke(1.2.dp, Color(0xFFD4AF37).copy(alpha = 0.55f)),
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFFFFFBEB), Color(0xFFFFFDF9))
                            )
                        )
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Candidate Care Hours: ${supportConfig.supportTimingsLine1}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF92400E)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Open the full Contact Us & Support Concierge screen to copy contact details or submit a custom support ticket.",
                        fontSize = 11.5.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                        lineHeight = 16.5.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onNavigateToContact,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Full Contact Us Concierge", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (selectedIssueCategory != null) {
        SmartSupportIssueDialog(
            issueCategory = selectedIssueCategory!!,
            onDismiss = { selectedIssueCategory = null }
        )
    }
}

@Composable
private fun HelpCenterLuxuryChannelCard(
    title: String,
    subtitle: String,
    contactValue: String,
    badgeText: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    buttonText: String,
    buttonColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFFFFDF9),
        border = BorderStroke(1.2.dp, Color(0xFFE8DCC4)),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBg)
                    .border(1.dp, iconTint.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E293B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = Color(0xFF64748B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = contactValue,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = iconTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text(buttonText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun LuxuryDirectChannelsStrip(
    onEmailClick: () -> Unit,
    onWhatsAppClick: () -> Unit,
    onTelegramClick: () -> Unit,
    onOpenContactHub: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFFFFDF9),
        border = BorderStroke(1.2.dp, Color(0xFFD4AF37).copy(alpha = 0.55f)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFFBEB), Color(0xFFFFFDF9))
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SupportAgent, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Still need help? Connect directly with us",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1E293B)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onWhatsAppClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFECFDF5),
                        contentColor = Color(0xFF047857)
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("WhatsApp", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onEmailClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFD4AF37).copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFFEF9E7),
                        contentColor = Color(0xFF92400E)
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Email", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onTelegramClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFF0F9FF),
                        contentColor = Color(0xFF0369A1)
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Telegram", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DedicatedAboutUsView(
    config: com.example.model.AppConfiguration,
    doc: LegalDocument?,
    accentColor: Color
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Brand Identity Banner
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Learning Academy Logo
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "LEARNING ACADEMY",
                    style = LocalTextStyle.current.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF6D28D9), // Royal Purple
                                Color(0xFFDB2777), // Rose Pink
                                Color(0xFFEA580C)  // Warm Orange
                            )
                        )
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Empowering Aspirants For a Brighter Tomorrow",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Vision & Mission Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Our Vision & Mission", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "To democratize competitive exam preparation and make premium mock tests and current affairs digests accessible to every single aspirant across the nation, regardless of geographical barriers.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155),
                    lineHeight = 19.sp
                )
            }
        }

        // What We Do
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("What We Offer", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Learning Academy delivers high-quality interactive test environments, realistic full-length and topic-wise mock sets, instant timing marking systems, streak analysis, and daily curated syllabus guidelines.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155),
                    lineHeight = 19.sp
                )
            }
        }

        // Why we built this
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Why We Built This", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Traditional competitive testing systems are often too rigid, expensive, and out of touch. We designed Learning Academy as a real-time, responsive, auto-saving exam companion built purely around the candidate's custom requirements.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155),
                    lineHeight = 19.sp
                )
            }
        }

        // Feature highlights grid
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureSmallHighlightCard("Quality Content", "Curated by top teachers", Icons.Default.Verified, accentColor, modifier = Modifier.weight(1f))
                FeatureSmallHighlightCard("Mock Practice", "Instant marks analysis", Icons.Default.Timer, accentColor, modifier = Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureSmallHighlightCard("Track Progress", "Streaks & reports", Icons.Default.History, accentColor, modifier = Modifier.weight(1f))
                FeatureSmallHighlightCard("Achieve Goals", "Succeed in exams", Icons.Default.Star, accentColor, modifier = Modifier.weight(1f))
            }
        }

        // Footer version details
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "App Version 1.0.0 (Release Build)\nCopyright © 2026 Learning Academy. All Rights Reserved.",
            color = Color(0xFF94A3B8),
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp
        )
        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun FeatureSmallHighlightCard(
    title: String,
    desc: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier.shadow(1.dp, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B), textAlign = TextAlign.Center)
            Text(desc, fontSize = 9.5.sp, color = Color(0xFF64748B), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun DedicatedHelpCenterViewFallback(
    config: com.example.model.AppConfiguration,
    doc: LegalDocument?,
    accentColor: Color
) {
    // Left empty since DedicatedHelpCenterView already handles everything inside
}


@Composable
private fun LegalSupportHubView(
    appDocs: List<LegalDocument>,
    onSelectItem: (LegalDocType) -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val activeApp = remember { com.example.data.SampleData.getActiveApp() }
    val appTitle = activeApp.name.ifBlank { "Official Exam Prep" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcoming Champagne-Gold Hero Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFFFFDF9),
            border = BorderStroke(1.3.dp, Color(0xFFD4AF37).copy(alpha = 0.6f)),
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFFFBEB),
                                Color(0xFFFFFDF9),
                                Color(0xFFFDF8EC)
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFFEF3C7))
                            .border(1.dp, Color(0xFFD4AF37).copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SupportAgent,
                            contentDescription = null,
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "$appTitle Support & Legal Hub",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1E293B)
                        )
                        Text(
                            text = "Official Candidate Assistance & Policy Center",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF9A7B2C)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Access our priority candidate support channels (WhatsApp +91 94935 12768, Email sobhadhanaraju1@gmail.com, Telegram), interactive Help Center, and official legal policies.",
                    fontSize = 12.sp,
                    color = Color(0xFF475569),
                    lineHeight = 18.sp
                )
            }
        }

        // Direct Channels Strip inside Hub
        LuxuryDirectChannelsStrip(
            onEmailClick = {
                com.example.util.ContactSupportManager.openEmailSupport(
                    context = context,
                    issueCategory = "Support & Legal Hub Inquiry"
                )
            },
            onWhatsAppClick = {
                com.example.util.ContactSupportManager.openWhatsAppSupport(
                    context = context,
                    issueCategory = "Support & Legal Hub Inquiry"
                )
            },
            onTelegramClick = {
                com.example.util.ContactSupportManager.openTelegramSupport(context = context)
            },
            onOpenContactHub = { onSelectItem(LegalDocType.CONTACT_US) }
        )

        // Section support & Search
        Text(
            "Candidate Help & Assistance Desk",
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF1E293B)
        )

        var searchQuery by remember { mutableStateOf("") }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search all 24 legal policies, FAQs & support...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            singleLine = true
        )

        val filteredTypes = remember(searchQuery, appDocs) {
            val all = appDocs
                .sortedBy { it.order }
                .map { it.type }
                .distinct()
            if (searchQuery.isBlank()) all
            else all.filter { it.title.contains(searchQuery, ignoreCase = true) || it.category.contains(searchQuery, ignoreCase = true) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (docType in filteredTypes) {
                val badge = docType.category
                val accent = getScreenAccentColor(docType)
                LegalMenuCard(
                    title = docType.title,
                    subtitle = "Official ${docType.title} and compliance guidelines",
                    icon = getIconForType(docType),
                    accentColor = accent,
                    badgeText = badge.uppercase(Locale.ROOT),
                    onClick = { onSelectItem(docType) }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun LegalMenuCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    badgeText: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFFFDF9),
        border = BorderStroke(1.dp, Color(0xFFE8DCC4)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .padding(14.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.1f))
                    .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E293B)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.1f),
                        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Black,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = Color(0xFF64748B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun FaqAccordionItem(faq: SupportFaq, accentColor: Color) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFFFDF9),
        border = BorderStroke(1.dp, if (expanded) Color(0xFFD4AF37) else Color(0xFFE8DCC4)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = Color(0xFFE8DCC4))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = faq.answer,
                        fontSize = 12.5.sp,
                        color = Color(0xFF334155),
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

