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
        s == "help" || s.contains("help") -> LegalDocType.CONTACT_US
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
            onNavigateToFaq = { currentSection = LegalDocType.FAQ }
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
                            onNavigateToFaq = { currentSection = LegalDocType.FAQ }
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

    val activeApp = remember { SampleData.getActiveApp() }
    val supportEmail = activeApp.supportEmail.ifBlank { "sobhadhanaraju1@gmail.com" }
    val appMedium = activeApp.medium.ifBlank { "English" }
    val packageName = activeApp.packageName.ifBlank { "com.independent.examapps" }

    // Pre-defined default detailed sections for core policies if database sections are empty
    val fallbackSections = remember(doc.id, doc.type, resolvedAppName, supportEmail, appMedium, packageName) {
        if (!doc.id.startsWith("default_")) {
            emptyList()
        } else when (doc.type) {
            LegalDocType.REFUND_CANCELLATION -> listOf(
                DocSection("ref_1", "1. Digital Subscription Purchases", "Subscription plans, validity durations, and total pricing are displayed clearly before checkout. All Android in-app purchases in $resolvedAppName are processed exclusively through Google Play Billing, and access is activated once Google Play verifies the transaction."),
                DocSection("ref_2", "2. Subscription Cancellation", "You may cancel auto-renewal at any time in Google Play under Payments & subscriptions > Subscriptions. Cancelling stops future billing cycles while preserving your paid access until the end of the current billing period, unless otherwise required by Google Play policy or applicable law."),
                DocSection("ref_3", "3. Refund Eligibility & Conditions", "Refund requests are evaluated in accordance with Google Play refund policies and applicable consumer protection laws. Verified duplicate charges, failed transactions where funds were debited without entitlement activation, or confirmed billing errors are eligible for review. Refunds are not granted solely because digital study material was accessed or because a particular examination outcome was not achieved."),
                DocSection("ref_4", "4. Technical Activation Troubleshooting", "If a confirmed Google Play purchase does not unlock your subscription, restart $resolvedAppName and confirm you are signed in with the purchasing Google account. If access remains unavailable, email $supportEmail with the app name, registered email, Google Play Order ID (GPA.xxxx), transaction date, and receipt screenshot."),
                DocSection("ref_5", "5. Refund Processing & Payment Disputes", "Approved refunds are returned to the original payment method via Google Play, with settlement timelines governed by Google Play and your bank or card issuer. Initiating an unverified chargeback for validly delivered access may result in temporary account restriction pending review."),
                DocSection("ref_6", "6. Policy Violations & Support", "Accounts terminated for fraud, content piracy, automated scraping, or material breach of our Terms & Conditions are ineligible for refunds beyond what is mandated by law. For billing assistance, contact $supportEmail.")
            )
            LegalDocType.TERMS_CONDITIONS -> listOf(
                DocSection("t_1", "1. Acceptance & Eligibility", "By installing, registering an account in, or purchasing a subscription for $resolvedAppName, you agree to these Terms & Conditions. Use is permitted only for individuals legally capable of entering into a binding agreement, or minors acting with verifiable parent or guardian consent."),
                DocSection("t_2", "2. Scope of Educational Services", "$resolvedAppName provides digital preparation resources in $appMedium Medium, including structured syllabus modules, topic-wise MCQs, detailed explanations, current-affairs updates, performance analytics, and timed mock tests. Feature availability may vary by account status or active subscription."),
                DocSection("t_3", "3. User Responsibilities & Account Security", "You must provide accurate registration details, safeguard your sign-in credentials, and notify $supportEmail immediately of suspected unauthorized access. Accounts are licensed strictly for single-candidate personal use; account sharing or credential resale is prohibited."),
                DocSection("t_4", "4. Subscriptions, Billing & Renewals", "Paid plans are offered through Google Play Billing. Pricing, validity periods, applicable taxes, and renewal terms are shown on Google Play prior to purchase. Manage or cancel subscriptions in Google Play under Payments & subscriptions > Subscriptions."),
                DocSection("t_5", "5. Intellectual Property & Content Ownership", "All software, interfaces, original questions, explanations, study notes, media assets, and branding are owned by Learning Academy or its licensors. You receive a limited, personal, non-exclusive, non-transferable, revocable license for private study only. Copying, scraping, screen-recording, or redistributing content is strictly prohibited."),
                DocSection("t_6", "6. Educational Accuracy & Examination Disclaimers", "Educational content is provided on an \"as-is\" and \"as-available\" basis as a study aid. Learning Academy does not warrant uninterrupted accuracy and does not guarantee examination scores, rankings, selection, admission, or employment."),
                DocSection("t_7", "7. Platform Availability & Liability Limitations", "We may update, suspend, or discontinue features for maintenance, security, or compliance. To the maximum extent permitted by law, Learning Academy is not liable for indirect or consequential damages, device compatibility issues, or network disruptions outside our control."),
                DocSection("t_8", "8. Prohibited Conduct & Enforcement", "We may restrict, suspend, or terminate access for fraud, chargeback abuse, automated scraping, reverse engineering, content piracy, security probing, or material breaches of these Terms."),
                DocSection("t_9", "9. Governing Law & Amendments", "These Terms are governed by the laws of India, with disputes subject to competent courts in Andhra Pradesh, India, subject to mandatory consumer laws. Learning Academy may update these Terms periodically, and continued use signifies acceptance.")
            )
            LegalDocType.DISCLAIMER -> listOf(
                DocSection("disc_1", "1. Independent Educational Platform", "$resolvedAppName is a private, independent educational application developed and operated by Learning Academy. It is not a government portal, public authority, or official examination agency."),
                DocSection("disc_2", "2. No Government Affiliation or Endorsement", "Learning Academy is not affiliated with, endorsed by, sponsored by, authorized by, or officially connected to any Union or State Public Service Commission, staff selection board, railway recruitment board, government department, university, or statutory body."),
                DocSection("disc_3", "3. Educational Purpose & Content Scope", "All syllabus summaries, practice questions, explanations, performance analytics, current-affairs digests, and mock tests are provided solely for personal study and self-assessment. Materials may not be exhaustive, error-free, or identical to any official examination paper."),
                DocSection("disc_4", "4. Candidate Duty to Verify Official Notices", "Candidates are solely responsible for verifying official eligibility criteria, examination dates, fees, vacancies, application procedures, admit cards, answer keys, and results directly from the respective conducting body's official website. This app does not confer eligibility, admission, or employment."),
                DocSection("disc_5", "5. References & Trademarks", "References to examination names, boards, or public bodies are used strictly to identify the subject of preparation and do not imply official partnership or approval.")
            )
            LegalDocType.GRIEVANCE_POLICY -> listOf(
                DocSection("grv_1", "1. Scope of Grievances", "Candidates may submit formal grievances regarding account access, subscription billing or refunds, content accuracy, intellectual property concerns, privacy or data-deletion requests, security issues, or alleged policy violations in $resolvedAppName."),
                DocSection("grv_2", "2. How to Submit a Grievance", "Email $supportEmail or grievance@learning-academy.in with \"Grievance\" in the subject line. Include the app name ($resolvedAppName), registered email, issue category, date, Google Play Order ID or ticket reference (if applicable), and a clear factual description without passwords or full payment credentials."),
                DocSection("grv_3", "3. Designated Grievance Officer", "Designation: Learning Academy Compliance & Grievance Officer\nEmail: grievance@learning-academy.in / $supportEmail\nRegistered Office: Learning Academy, Visakhapatnam / Vijayawada, Andhra Pradesh - 530001, India."),
                DocSection("grv_4", "4. Acknowledgment & Resolution Timelines", "Complete grievances are acknowledged within 24 hours of receipt and reviewed promptly. We aim to resolve standard grievances within 15 days, subject to identity verification and any third-party store or payment-provider investigation timelines."),
                DocSection("grv_5", "5. Escalation & Conduct", "If you are dissatisfied with the initial resolution, reply to the same email thread requesting escalation with your case reference. All communications must remain respectful; abusive or fraudulent submissions are handled under applicable law and platform safety policies.")
            )
            LegalDocType.DATA_DELETION -> listOf(
                DocSection("del_1", "1. Submitting a Deletion Request", "You may request permanent deletion of your account and associated personal data by emailing $supportEmail from your registered email address (or using the in-app deletion option where available). Include the app name ($resolvedAppName) and your registered email or user ID."),
                DocSection("del_2", "2. Identity Verification & Processing", "To prevent unauthorized account removal, we may verify your identity before executing deletion. Verified requests are processed promptly in accordance with applicable data protection laws, including the Digital Personal Data Protection Act, 2023."),
                DocSection("del_3", "3. Scope of Data Deleted", "Upon completion, your user profile, authentication link for this tenant ($packageName), saved preferences, bookmarks, and app-specific study and mock-test history are deleted or irreversibly anonymized."),
                DocSection("del_4", "4. Limited Retention Exceptions", "Minimal records—such as Google Play transaction references, payment reconciliation logs, fraud-prevention records, or legal/tax compliance records—may be retained strictly for the period required by applicable law, after which they are securely purged."),
                DocSection("del_5", "5. Backups, Providers & Subscription Cancellation", "Residual copies in encrypted backups are overwritten during standard rotation cycles, and Google Play purchase records remain governed by Google's policies. Note: deleting your app account does not cancel an active Google Play subscription; cancel auto-renewal separately in Google Play.")
            )
            LegalDocType.ACCEPTABLE_USE -> listOf(
                DocSection("aup_1", "1. Permitted Educational Use", "You may use $resolvedAppName solely for lawful, personal, non-commercial examination preparation, practice, revision, and self-assessment under your authorized account."),
                DocSection("aup_2", "2. Prohibited Activities", "Users must not share, rent, or resell accounts or subscriptions; scrape, copy, decompile, reverse engineer, screen-record, or redistribute content; use bots, scripts, or modified APKs to bypass paywalls or manipulate leaderboards; probe infrastructure or upload malware; or submit false or abusive reports."),
                DocSection("aup_3", "3. Intellectual Property Respect", "All third-party trademarks and Learning Academy materials remain protected by applicable intellectual property laws. Unauthorized reproduction or distribution may result in civil or criminal liability."),
                DocSection("aup_4", "4. Enforcement & Remedies", "Learning Academy may investigate suspected violations and take proportionate action, including warnings, invalidating manipulated scores, suspending or permanently terminating accounts, and referring severe misconduct to relevant authorities."),
                DocSection("aup_5", "5. Reporting Misuse", "Suspected policy violations or unauthorized content distribution may be reported to $supportEmail with supporting context.")
            )
            LegalDocType.THIRD_PARTY_DISCLOSURE -> listOf(
                DocSection("tpd_1", "1. Essential Infrastructure & SDK Categories", "To deliver reliable authentication, cloud synchronization, billing, and stability monitoring, $resolvedAppName integrates trusted third-party services including Google Firebase (Authentication, Cloud Firestore, Analytics, Crashlytics), Google Play Services & Google Play Billing, and approved cloud storage services."),
                DocSection("tpd_2", "2. Minimum Necessary Data Sharing", "Integrated SDKs receive only the minimum technical or account information required for their specific function—such as authentication tokens, app-scoped user IDs, purchase verification tokens, or anonymized crash diagnostics."),
                DocSection("tpd_3", "3. External Links & Communication Channels", "When you tap links to official examination websites, WhatsApp, Telegram, or email clients, you leave $resolvedAppName. Those external platforms operate independently under their own terms and privacy policies."),
                DocSection("tpd_4", "4. SDK Governance & No Sale of Data", "We periodically review third-party integrations for security and Google Play policy compliance. Learning Academy does not sell, rent, or trade candidate personal data to data brokers or third-party marketers.")
            )
            LegalDocType.SECURITY_COMPLIANCE -> listOf(
                DocSection("sec_1", "1. Transport & Storage Encryption", "Network communications between $resolvedAppName and cloud services use encrypted HTTPS/TLS transport. Cloud-hosted user profiles and academic records are stored in Google Cloud Firebase infrastructure with encryption at rest and access-controlled security rules."),
                DocSection("sec_2", "2. Multi-Tenant Application Isolation", "Each examination app is logically isolated by tenant identity and package identifier ($packageName), ensuring authentication sessions, progress records, and entitlements remain scoped to the specific app."),
                DocSection("sec_3", "3. User Account Security Responsibilities", "Candidates are responsible for safeguarding their Google or Email login credentials, securing their device with a screen lock, using official app releases only, and avoiding modified or rooted environments."),
                DocSection("sec_4", "4. Data Handling & Access Limitation", "Personal and academic data is processed solely for authentication, service delivery, analytics, support, fraud prevention, and legal compliance, with internal access restricted to authorized functions."),
                DocSection("sec_5", "5. Vulnerability & Incident Reporting", "If you discover a potential security vulnerability or suspect unauthorized account access, notify $supportEmail immediately. Do not exploit, test against other users' data, or publicly disclose vulnerabilities before remediation.")
            )
            LegalDocType.ACADEMIC_INTEGRITY -> listOf(
                DocSection("acad_1", "1. Honest Personal Preparation", "All practice sets, explanations, and mock tests in $resolvedAppName are designed for individual learning and self-evaluation. Candidates must not use the platform to facilitate cheating in any live or proctored examination or misrepresent app materials as their own work."),
                DocSection("acad_2", "2. Protection of Proprietary Content", "Question banks, curated explanations, mock test structures, and study notes are proprietary educational assets. Users must not capture bulk screenshots, screen-record, scrape, mirror, publish, or sell app content on external platforms."),
                DocSection("acad_3", "3. Content Accuracy & Error Reporting", "Our academic team strives for accuracy across all $appMedium Medium materials. Report typographical errors, translation discrepancies, or questionable answer keys via the in-app Flag option or $supportEmail with the subject, topic, question number, and supporting reference."),
                DocSection("acad_4", "4. Examination & Score Disclaimer", "Mock test scores, ranks, and accuracy analytics reflect performance within $resolvedAppName practice environments only and do not guarantee official examination scores, cut-off qualification, or selection.")
            )
            LegalDocType.SHIPPING_DELIVERY -> listOf(
                DocSection("ship_1", "1. 100% Digital Educational Service", "$resolvedAppName (operated by Learning Academy) delivers digital study modules, topic-wise MCQs, explanations, current-affairs digests, and online mock tests inside the Android application. No physical books or tangible goods are shipped."),
                DocSection("ship_2", "2. Activation & Access Conditions", "Subscription entitlements are activated for your registered account once Google Play Billing confirms and verifies the purchase. Activation is normally immediate, though brief delays may occur due to network or store synchronization."),
                DocSection("ship_3", "3. Zero Shipping & Handling Charges", "No physical shipping, courier, or handling fees apply to any purchase. Applicable digital taxes or store charges, if any, are disclosed by Google Play during checkout."),
                DocSection("ship_4", "4. Troubleshooting Delayed Activation", "If your payment is confirmed in Google Play but premium access is unavailable, restart $resolvedAppName and ensure you are signed in with the purchasing Google account. If the issue persists, contact $supportEmail with your Google Play Order ID and transaction date."),
                DocSection("ship_5", "5. Device Compatibility & Availability", "Digital access requires a compatible Android device and an active internet connection for authentication, synchronization, and content updates.")
            )
            LegalDocType.COOKIE_POLICY -> listOf(
                DocSection("cook_1", "1. Essential Local Device Storage", "$resolvedAppName uses local storage mechanisms—including SharedPreferences, Room SQLite databases, and secure authentication tokens—to maintain your active session, remember preferences, save practice progress, and support offline caching."),
                DocSection("cook_2", "2. Diagnostics & Performance Analytics", "Approved platform SDKs (such as Google Firebase) may collect limited technical telemetry, crash reports, and anonymized usage events to diagnose failures and improve stability in accordance with our Privacy Policy."),
                DocSection("cook_3", "3. In-App WebView Cookies", "When you open web-hosted pages inside the app (such as the published Privacy Policy), the embedded WebView may use standard session cookies or browser storage strictly as required to render those pages securely."),
                DocSection("cook_4", "4. User Controls & External Links", "You may clear app cache or adjust device privacy settings at any time, though clearing essential storage will sign you out. External websites or channels (such as Telegram or WhatsApp) operate under their own cookie and privacy policies.")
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
                            LegalDocType.REFUND_CANCELLATION -> "Subscriptions are billed via Google Play Billing. Cancel auto-renewal anytime in Google Play; refund requests are reviewed under Google Play policy and applicable law."
                            LegalDocType.TERMS_CONDITIONS -> "Using $resolvedAppName constitutes a binding agreement for personal, non-commercial study. Account sharing, scraping, and redistribution are strictly prohibited."
                            LegalDocType.DISCLAIMER -> "$resolvedAppName is an independent Learning Academy platform with no government affiliation. Always verify official exam notices on conducting-body websites."
                            LegalDocType.GRIEVANCE_POLICY -> "Submit formal grievances to $supportEmail or grievance@learning-academy.in. Complete grievances are acknowledged within 24 hours and targeted for resolution within 15 days."
                            LegalDocType.DATA_DELETION -> "Request account and profile deletion via $supportEmail. Minimal transaction/compliance records may be retained as required by law; cancel Google Play auto-renewal separately."
                            LegalDocType.ACCEPTABLE_USE -> "Use the platform strictly for lawful personal study. Bots, modified APKs, scraping, credential sharing, and exam cheating result in enforcement action."
                            LegalDocType.THIRD_PARTY_DISCLOSURE -> "$resolvedAppName uses trusted infrastructure SDKs (Google Firebase and Google Play Billing) with minimum necessary data sharing and zero sale of personal data."
                            LegalDocType.SECURITY_COMPLIANCE -> "Data is protected with HTTPS/TLS in transit, cloud encryption at rest, and strict per-app tenant isolation. Report security concerns promptly to $supportEmail."
                            LegalDocType.ACADEMIC_INTEGRITY -> "Practice sets and mock tests support honest self-assessment. Report question or key errors via the in-app Flag button; practice scores do not guarantee official results."
                            LegalDocType.SHIPPING_DELIVERY -> "All study resources are delivered 100% digitally inside the app upon Google Play Billing verification with zero physical shipping fees."
                            LegalDocType.COOKIE_POLICY -> "Local storage (SharedPreferences, Room), Firebase diagnostics, and WebView session cookies are used strictly for app functionality, preferences, and stability."
                            else -> "Our policies are designed to maintain academic integrity, transparent billing, and user security. If you have inquiries, write to $supportEmail."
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
                            text = section.content.replace("{{APP_NAME}}", resolvedAppName),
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
    val activeApp = remember { SampleData.getActiveApp() }
    val appTitle = activeApp.name.ifBlank { config.appName.ifBlank { "Exam Prep" } }
    val appMedium = activeApp.medium.ifBlank { "English" }
    val supportEmail = activeApp.supportEmail.ifBlank { "sobhadhanaraju1@gmail.com" }
    val packageName = activeApp.packageName.ifBlank { "com.independent.examapps" }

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
                    text = "$appTitle ($appMedium Medium) • Independent Study Platform",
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
                Text("Our Mission & Purpose", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Our mission is to make structured, high-quality competitive examination preparation accessible and affordable for every aspirant, regardless of location. We organize syllabus concepts, practice questions, explanations, and timed assessments into a focused mobile study environment.",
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
                    text = "Learning Academy provides $appTitle aspirants with structured subject-unit-topic modules, curated multiple-choice practice sets with clear explanations, timed mock tests with instant scoring and accuracy analytics, current-affairs digests, and saved question revision tools.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155),
                    lineHeight = 19.sp
                )
            }
        }

        // Independent Platform & Responsible Use
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Independent Platform & Responsible Use", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "$appTitle is an independent educational study aid operated by Learning Academy and is not affiliated with any government or examination authority. Candidates should always verify official notifications, dates, and results directly from official conducting-body portals.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155),
                    lineHeight = 19.sp
                )
            }
        }

        // Feature highlights grid
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureSmallHighlightCard("Structured Syllabus", "Subject & topic sets", Icons.Default.Verified, accentColor, modifier = Modifier.weight(1f))
                FeatureSmallHighlightCard("Mock Practice", "Instant score analysis", Icons.Default.Timer, accentColor, modifier = Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureSmallHighlightCard("Track Progress", "Accuracy & streaks", Icons.Default.History, accentColor, modifier = Modifier.weight(1f))
                FeatureSmallHighlightCard("Candidate Support", supportEmail, Icons.Default.Star, accentColor, modifier = Modifier.weight(1f))
            }
        }

        // Footer version details
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "App ID: $packageName\nCopyright © Learning Academy. All Rights Reserved.",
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
                    text = "Access our priority candidate support channels, Contact Us assistance, FAQs, and official legal policies for $appTitle.",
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
            placeholder = { Text("Search legal policies, FAQs & support...", fontSize = 13.sp) },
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

