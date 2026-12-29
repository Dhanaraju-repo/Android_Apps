package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContactSupport
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Authoritative single-source-of-truth category IDs for the consolidated Admin Panel.
 * Preserves all underlying tab indices (0..29) so AdminSessionManager permissions,
 * unsaved-changes tracking, and all 264 tenant app configurations remain intact.
 */
enum class AdminCategoryId {
    OVERVIEW,
    AUTH_LOGIN,
    HOME_BRANDING,
    VOICE_STUDIO,
    CURRENT_AFFAIRS,
    CONTENT_MGMT,
    FILE_MANAGER,
    SUBS_PAYMENTS,
    LEGAL_COMMS,
    FIREBASE_CLOUDFLARE
}

/**
 * Represents one authoritative navigation destination inside a consolidated Admin category.
 * Sub-sections (e.g., Login Screen Studio inside tab 10, or File Manager inside tab 2)
 * deep-link directly into the single canonical module instead of duplicating screens.
 */
data class AdminNavDestination(
    val id: String,
    val label: String,
    val categoryId: AdminCategoryId,
    val tabIndex: Int,
    val icon: ImageVector,
    val description: String,
    val subTabArg: Int? = null,
    val legalDocType: String? = null,
    val opensAnimationStudio: Boolean = false,
    val requiresSuperAdmin: Boolean = false,
    val keywords: List<String> = emptyList()
)

data class AdminCategoryGroup(
    val id: AdminCategoryId,
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val icon: ImageVector,
    val activeBg: Color,
    val activeBorder: Color,
    val activeText: Color,
    val destinations: List<AdminNavDestination>
)

/**
 * Granular searchable setting item pointing directly to its single authoritative screen & sub-tab.
 */
data class AdminSearchableSetting(
    val id: String,
    val title: String,
    val categoryTitle: String,
    val locationLabel: String,
    val description: String,
    val tabIndex: Int,
    val icon: ImageVector,
    val accent: Color,
    val bg: Color,
    val subTabArg: Int? = null,
    val opensAnimationStudio: Boolean = false,
    val requiresSuperAdmin: Boolean = false,
    val keywords: List<String> = emptyList()
)

object AdminSettingsRegistry {

    val categories: List<AdminCategoryGroup> = listOf(
        AdminCategoryGroup(
            id = AdminCategoryId.OVERVIEW,
            title = "Overview",
            shortTitle = "Overview",
            subtitle = "Live metrics, platform health, analytics & quick category jump",
            icon = Icons.Default.Dashboard,
            activeBg = Color(0xFFE4F4F0),
            activeBorder = Color(0xFF0F766E),
            activeText = Color(0xFF064E3B),
            destinations = listOf(
                AdminNavDestination(
                    id = "overview_dashboard",
                    label = "Dashboard",
                    categoryId = AdminCategoryId.OVERVIEW,
                    tabIndex = 0,
                    icon = Icons.Default.Dashboard,
                    description = "Platform metrics, sync health & consolidated category directory",
                    keywords = listOf("home", "overview", "metrics", "stats", "analytics", "charts", "summary", "health")
                )
            )
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.AUTH_LOGIN,
            title = "Authentication & Login",
            shortTitle = "Auth & Login",
            subtitle = "Sign-in methods, One Tap security, login screen design & carousel",
            icon = Icons.Default.Security,
            activeBg = Color(0xFFEDE8FA),
            activeBorder = Color(0xFF6D28D9),
            activeText = Color(0xFF4C1D95),
            destinations = listOf(
                AdminNavDestination(
                    id = "auth_security",
                    label = "Login & Security",
                    categoryId = AdminCategoryId.AUTH_LOGIN,
                    tabIndex = 17,
                    icon = Icons.Default.Security,
                    description = "Google One Tap, sign-in toggles, tenant auth rules & session security",
                    requiresSuperAdmin = true,
                    keywords = listOf("auth", "authentication", "google", "one tap", "login", "registration", "signup", "security", "oauth", "password", "otp")
                ),
                AdminNavDestination(
                    id = "auth_login_studio",
                    label = "Login Screen Studio",
                    categoryId = AdminCategoryId.AUTH_LOGIN,
                    tabIndex = 10,
                    subTabArg = 1,
                    icon = Icons.AutoMirrored.Filled.Login,
                    description = "Login header, slogan, brand colors, buttons, background & carousel",
                    keywords = listOf("login screen", "login header", "login design", "login card", "login buttons", "login carousel", "slogan", "logo", "background")
                )
            )
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.HOME_BRANDING,
            title = "Home Screen & Branding",
            shortTitle = "Home & Brand",
            subtitle = "Header star icon, posters, banners, themes, live card, filters, menu & app icons",
            icon = Icons.Default.Palette,
            activeBg = Color(0xFFFFEFE2),
            activeBorder = Color(0xFFC25E1A),
            activeText = Color(0xFF7C2D12),
            destinations = listOf(
                AdminNavDestination(
                    id = "home_header",
                    label = "Home Header & Star",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 10,
                    subTabArg = 0,
                    icon = Icons.Default.ViewAgenda,
                    description = "Top bar title, star icon upload, colors, size, background & live preview",
                    keywords = listOf("header", "star", "star icon", "top bar", "navigation bar", "header icon", "branding", "banner")
                ),
                AdminNavDestination(
                    id = "home_posters",
                    label = "Posters & Banners",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 6,
                    icon = Icons.Default.Image,
                    description = "Main posters, promotional banners, discounts, offers, scheduling & preview",
                    keywords = listOf("poster", "posters", "banner", "promotional", "offer", "discount", "subscription poster", "headline", "schedule", "cta")
                ),
                AdminNavDestination(
                    id = "home_live_dashboard",
                    label = "Live Dashboard",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 19,
                    icon = Icons.Default.Sensors,
                    description = "Live Content Dashboard card styling, visibility & active MCQ metrics",
                    keywords = listOf("live dashboard", "live metrics", "refresh", "mcq count", "stats card")
                ),
                AdminNavDestination(
                    id = "home_filters",
                    label = "Home Filters",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 5,
                    icon = Icons.Default.FilterList,
                    description = "All / Prelims / Mains / General filter cards visibility & ordering",
                    keywords = listOf("filter", "filters", "prelims", "mains", "general", "all", "visibility")
                ),
                AdminNavDestination(
                    id = "home_card_theme",
                    label = "Card Design & Theme",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 9,
                    icon = Icons.Default.Palette,
                    description = "Global colors, typography, card styles, borders & per-app themes",
                    keywords = listOf("theme", "colors", "palette", "font", "typography", "card design", "border", "appearance", "dark mode")
                ),
                AdminNavDestination(
                    id = "home_carousel",
                    label = "Carousel",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 8,
                    icon = Icons.Default.ViewCarousel,
                    description = "Cultural & promotional carousel slides, order & multi-app publishing",
                    keywords = listOf("carousel", "slides", "cultural", "slider", "auto scroll")
                ),
                AdminNavDestination(
                    id = "home_wallpapers",
                    label = "Wallpapers",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 7,
                    icon = Icons.Default.PhotoLibrary,
                    description = "Screen-specific & global background wallpapers across apps",
                    keywords = listOf("wallpaper", "wallpapers", "background", "image", "images")
                ),
                AdminNavDestination(
                    id = "home_left_menu",
                    label = "Left Menu",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 11,
                    icon = Icons.Default.Menu,
                    description = "Drawer menu items, visibility, ordering & links",
                    keywords = listOf("menu", "drawer", "left menu", "sidebar", "navigation")
                ),
                AdminNavDestination(
                    id = "home_app_icons",
                    label = "App Icons",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 26,
                    icon = Icons.Default.AppShortcut,
                    description = "Adaptive launcher icons for all 264 tenant apps across 9 projects",
                    requiresSuperAdmin = true,
                    keywords = listOf("app icon", "app icons", "launcher", "adaptive icon", "264", "branding")
                ),
                AdminNavDestination(
                    id = "home_animations",
                    label = "Animation Studio",
                    categoryId = AdminCategoryId.HOME_BRANDING,
                    tabIndex = 0,
                    opensAnimationStudio = true,
                    icon = Icons.Default.AutoAwesomeMotion,
                    description = "12 motion presets, transitions & interactive animation sandbox",
                    keywords = listOf("animation", "motion", "transitions", "presets", "sandbox")
                )
            )
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.VOICE_STUDIO,
            title = "Voice Learning Studio",
            shortTitle = "Voice Studio",
            subtitle = "Indian AI voices, languages, playback speed, pitch & word highlighting",
            icon = Icons.Default.GraphicEq,
            activeBg = Color(0xFFE0F2FE),
            activeBorder = Color(0xFF0369A1),
            activeText = Color(0xFF0C4A6E),
            destinations = listOf(
                AdminNavDestination(
                    id = "voice_config",
                    label = "Voices & Playback",
                    categoryId = AdminCategoryId.VOICE_STUDIO,
                    tabIndex = 24,
                    icon = Icons.Default.GraphicEq,
                    description = "Indian male/female AI voices, Telugu/Hindi/Tamil/Kannada/Malayalam/English, speed, pitch & highlight colors",
                    requiresSuperAdmin = true,
                    keywords = listOf("voice", "voices", "indian voice", "tts", "audio", "playback", "speed", "pitch", "highlight", "telugu", "hindi", "tamil", "kannada", "malayalam", "english", "speech", "equalizer")
                )
            )
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.CURRENT_AFFAIRS,
            title = "Current Affairs",
            shortTitle = "Current Affairs",
            subtitle = "Articles, external URLs, facts, magazines, PDFs, MCQs, linked pages & translations",
            icon = Icons.Default.Newspaper,
            activeBg = Color(0xFFECFDF5),
            activeBorder = Color(0xFF047857),
            activeText = Color(0xFF064E3B),
            destinations = listOf(
                AdminNavDestination(
                    id = "ca_main",
                    label = "Articles & Editions",
                    categoryId = AdminCategoryId.CURRENT_AFFAIRS,
                    tabIndex = 3,
                    icon = Icons.Default.Newspaper,
                    description = "Monthly editions, internal & external URL articles, facts, posters, magazine, PDFs, MCQs & linked pages",
                    keywords = listOf("current affairs", "article", "articles", "url", "external article", "facts", "magazine", "monthly pdf", "linked pages", "editorial", "ca")
                ),
                AdminNavDestination(
                    id = "ca_translations",
                    label = "Multilingual Studio",
                    categoryId = AdminCategoryId.CURRENT_AFFAIRS,
                    tabIndex = 22,
                    icon = Icons.Default.Translate,
                    description = "Translation approvals, language visibility, unified exams & localized alerts",
                    keywords = listOf("translation", "translations", "multilingual", "language", "languages", "telugu", "hindi", "tamil", "approval", "localization")
                )
            )
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.CONTENT_MGMT,
            title = "Content Management",
            shortTitle = "Content",
            subtitle = "Subjects, Units, Topics, Sets, MCQs, PDFs, uploads, reports & card styling",
            icon = Icons.Default.MenuBook,
            activeBg = Color(0xFFEBF5EA),
            activeBorder = Color(0xFF166534),
            activeText = Color(0xFF14532D),
            destinations = listOf(
                AdminNavDestination(
                    id = "content_syllabus",
                    label = "Syllabus & MCQs",
                    categoryId = AdminCategoryId.CONTENT_MGMT,
                    tabIndex = 1,
                    icon = Icons.Default.MenuBook,
                    description = "Subjects, Units, Topics, Sets, active MCQs & hierarchy images",
                    keywords = listOf("syllabus", "subject", "subjects", "unit", "units", "topic", "topics", "mcq", "mcqs", "question", "questions", "sets", "images")
                ),
                AdminNavDestination(
                    id = "content_upload",
                    label = "Upload Content",
                    categoryId = AdminCategoryId.CONTENT_MGMT,
                    tabIndex = 2,
                    subTabArg = 0,
                    icon = Icons.Default.CloudUpload,
                    description = "Unified JSON MCQ, large PDF & website URL importer with duplicate checks",
                    keywords = listOf("upload", "import", "json", "pdf", "url upload", "bulk upload", "mcq import")
                ),
                AdminNavDestination(
                    id = "content_reports",
                    label = "Question Reports",
                    categoryId = AdminCategoryId.CONTENT_MGMT,
                    tabIndex = 4,
                    icon = Icons.Default.Assessment,
                    description = "Student-reported MCQ issues, corrections & resolution log",
                    keywords = listOf("report", "reports", "question report", "error", "feedback", "correction")
                ),
                AdminNavDestination(
                    id = "content_design_studio",
                    label = "Design Studio",
                    categoryId = AdminCategoryId.CONTENT_MGMT,
                    tabIndex = 27,
                    icon = Icons.Default.AutoAwesome,
                    description = "Subject, Unit, Topic & PDF card layout styling across exam apps",
                    keywords = listOf("content design", "design studio", "subject card", "unit card", "topic card", "pdf card"),
                    requiresSuperAdmin = true
                ),
                AdminNavDestination(
                    id = "content_visibility",
                    label = "Content Visibility Settings",
                    categoryId = AdminCategoryId.CONTENT_MGMT,
                    tabIndex = 28,
                    icon = Icons.Default.Visibility,
                    description = "Independent MCQ, Theory & PDF visibility, publishing & 8-mode preview for Subjects, Units & Topics",
                    keywords = listOf("visibility", "content visibility", "show mcq", "show theory", "show pdf", "publish", "draft", "hide"),
                    requiresSuperAdmin = true
                )
            )
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.FILE_MANAGER,
            title = "File Manager",
            shortTitle = "Files",
            subtitle = "Active uploads browser, storage records & permanent deletion",
            icon = Icons.Default.FolderOpen,
            activeBg = Color(0xFFFFF7ED),
            activeBorder = Color(0xFFC2410C),
            activeText = Color(0xFF7C2D12),
            destinations = listOf(
                AdminNavDestination(
                    id = "files_browser",
                    label = "File Manager",
                    categoryId = AdminCategoryId.FILE_MANAGER,
                    tabIndex = 2,
                    subTabArg = 2,
                    icon = Icons.Default.FolderOpen,
                    description = "Active files only for JSON, PDF, URL & Current Affairs with permanent deletion",
                    keywords = listOf("file", "files", "file manager", "storage", "uploads", "folders", "browser", "pdf files", "json files", "delete", "permanent delete")
                )
            )
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.SUBS_PAYMENTS,
            title = "Subscriptions & Payments",
            shortTitle = "Payments",
            subtitle = "Users, subscription plans, pricing, offers, entitlements & payment gateways",
            icon = Icons.Default.AccountBalanceWallet,
            activeBg = Color(0xFFF2EEFC),
            activeBorder = Color(0xFF7C3AED),
            activeText = Color(0xFF4C1D95),
            destinations = listOf(
                AdminNavDestination(
                    id = "subs_users",
                    label = "Users",
                    categoryId = AdminCategoryId.SUBS_PAYMENTS,
                    tabIndex = 12,
                    icon = Icons.Default.People,
                    description = "Candidate directory, account status, Pro status & entitlement overrides",
                    keywords = listOf("users", "user", "students", "candidates", "accounts", "entitlement", "pro user", "ban", "block")
                ),
                AdminNavDestination(
                    id = "subs_plans",
                    label = "Subscriptions",
                    categoryId = AdminCategoryId.SUBS_PAYMENTS,
                    tabIndex = 13,
                    icon = Icons.Default.CardMembership,
                    description = "Plan tiers, pricing, duration, introductory offers & features",
                    keywords = listOf("subscription", "subscriptions", "plan", "plans", "pricing", "price", "pro", "vip", "membership", "offer")
                ),
                AdminNavDestination(
                    id = "subs_gateways",
                    label = "Payment Gateways",
                    categoryId = AdminCategoryId.SUBS_PAYMENTS,
                    tabIndex = 14,
                    icon = Icons.Default.AccountBalanceWallet,
                    description = "Google Play Billing configuration, product mappings & status",
                    keywords = listOf("payment", "payments", "gateway", "play billing", "google play", "billing", "subscription")
                ),
                AdminNavDestination(
                    id = "google_play_billing",
                    label = "Google Play Billing",
                    categoryId = AdminCategoryId.SUBS_PAYMENTS,
                    tabIndex = 29,
                    icon = Icons.Default.Shop,
                    description = "Audit and manage app-scoped Play Product IDs, Base Plan IDs and Offers",
                    requiresSuperAdmin = true,
                    keywords = listOf("google play", "play billing", "product id", "base plan", "offer id", "billing audit", "subscription product")
                )
            )
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.LEGAL_COMMS,
            title = "Legal & Comms",
            shortTitle = "Legal & Comms",
            subtitle = "Privacy Policy, Terms, visibility, FAQs, Contact channels & notifications",
            icon = Icons.Default.Gavel,
            activeBg = Color(0xFFFDECF0),
            activeBorder = Color(0xFFBE185D),
            activeText = Color(0xFF831843),
            destinations = listOf(
                AdminNavDestination(
                    id = "legal_docs",
                    label = "Main Legal Policies",
                    categoryId = AdminCategoryId.LEGAL_COMMS,
                    tabIndex = 20,
                    subTabArg = 1,
                    icon = Icons.Default.Gavel,
                    description = "All policies, publishing status, versions & visibility",
                    keywords = listOf("legal", "policy", "policies", "privacy", "terms", "refund", "grievance", "data deletion", "disclaimer", "publish")
                ),
                AdminNavDestination(
                    id = "legal_main_privacy",
                    label = "Privacy Policy",
                    categoryId = AdminCategoryId.LEGAL_COMMS,
                    tabIndex = 20,
                    subTabArg = 1,
                    legalDocType = "PRIVACY_POLICY",
                    icon = Icons.Default.PrivacyTip,
                    description = "Main Privacy Policy editor & publishing",
                    keywords = listOf("privacy policy", "privacy", "data")
                ),
                AdminNavDestination(
                    id = "legal_main_terms",
                    label = "Terms & Conditions",
                    categoryId = AdminCategoryId.LEGAL_COMMS,
                    tabIndex = 20,
                    subTabArg = 1,
                    legalDocType = "TERMS_CONDITIONS",
                    icon = Icons.Default.Description,
                    description = "Main Terms & Conditions editor & publishing",
                    keywords = listOf("terms", "conditions", "tos")
                ),
                AdminNavDestination(
                    id = "legal_main_refund",
                    label = "Refund & Cancellation Policy",
                    categoryId = AdminCategoryId.LEGAL_COMMS,
                    tabIndex = 20,
                    subTabArg = 1,
                    legalDocType = "REFUND_CANCELLATION",
                    icon = Icons.Default.CurrencyExchange,
                    description = "Main Refund & Cancellation Policy editor & publishing",
                    keywords = listOf("refund", "cancellation", "billing")
                ),
                AdminNavDestination(
                    id = "legal_contact",
                    label = "Contact & Channels",
                    categoryId = AdminCategoryId.LEGAL_COMMS,
                    tabIndex = 20,
                    subTabArg = 0,
                    icon = Icons.Default.ContactSupport,
                    description = "Support phone, email, WhatsApp, Telegram & helpdesk channels",
                    keywords = listOf("contact", "support", "whatsapp", "telegram", "email", "phone", "helpdesk")
                ),
                AdminNavDestination(
                    id = "legal_faqs",
                    label = "Support FAQs",
                    categoryId = AdminCategoryId.LEGAL_COMMS,
                    tabIndex = 20,
                    subTabArg = 2,
                    icon = Icons.Default.Help,
                    description = "Frequently asked questions, ordering & visibility",
                    keywords = listOf("faq", "faqs", "questions", "help center", "support")
                ),
                AdminNavDestination(
                    id = "comms_notifications",
                    label = "Notifications",
                    categoryId = AdminCategoryId.LEGAL_COMMS,
                    tabIndex = 18,
                    icon = Icons.Default.Notifications,
                    description = "Push broadcasts, exam alerts & announcement delivery",
                    keywords = listOf("notification", "notifications", "push", "alert", "alerts", "broadcast", "announcement")
                )
            ) + com.example.model.LegalDocType.entries.take(24).mapIndexed { idx, docType ->
                AdminNavDestination(
                    id = "legal_page_${(idx + 1).toString().padStart(2, '0')}_${docType.id}",
                    label = "${(idx + 1).toString().padStart(2, '0')}. ${docType.title}",
                    categoryId = AdminCategoryId.LEGAL_COMMS,
                    tabIndex = 20,
                    subTabArg = 1,
                    legalDocType = docType.name,
                    icon = Icons.Default.Gavel,
                    description = "${docType.category} — Edit, preview & publish ${docType.title}",
                    keywords = listOf("legal page", "page ${idx + 1}", docType.title.lowercase(), docType.id.replace('_', ' '), docType.category.lowercase())
                )
            }
        ),
        AdminCategoryGroup(
            id = AdminCategoryId.FIREBASE_CLOUDFLARE,
            title = "Firebase & Cloudflare",
            shortTitle = "Cloud & Apps",
            subtitle = "9 Firebase projects, 264 app mappings, CDN/R2, API vault & tenant generator",
            icon = Icons.Default.SettingsApplications,
            activeBg = Color(0xFFFAF3E6),
            activeBorder = Color(0xFF8A4F17),
            activeText = Color(0xFF5C340E),
            destinations = listOf(
                AdminNavDestination(
                    id = "cloud_firebase",
                    label = "Firebase Projects",
                    categoryId = AdminCategoryId.FIREBASE_CLOUDFLARE,
                    tabIndex = 25,
                    icon = Icons.Default.SettingsApplications,
                    description = "Multi-project Firebase mapping across 9 projects & 264 exam apps",
                    requiresSuperAdmin = true,
                    keywords = listOf("firebase", "project", "projects", "firestore", "auth tenant", "mapping", "multi project", "9 projects")
                ),
                AdminNavDestination(
                    id = "cloud_cdn",
                    label = "Cloudflare CDN & R2",
                    categoryId = AdminCategoryId.FIREBASE_CLOUDFLARE,
                    tabIndex = 21,
                    icon = Icons.Default.CloudQueue,
                    description = "Cloudflare Worker / R2 CDN base URL, global_config/storage & caching",
                    requiresSuperAdmin = true,
                    keywords = listOf("cloudflare", "cdn", "r2", "worker", "storage url", "base url", "global config", "cache")
                ),
                AdminNavDestination(
                    id = "cloud_config_keys",
                    label = "Config & API Keys",
                    categoryId = AdminCategoryId.FIREBASE_CLOUDFLARE,
                    tabIndex = 23,
                    icon = Icons.Default.VpnKey,
                    description = "Encrypted API keys, endpoints, secrets vault & audit logs",
                    requiresSuperAdmin = true,
                    keywords = listOf("api", "api key", "api keys", "keys", "secret", "secrets", "vault", "config", "encrypted", "audit", "endpoint")
                ),
                AdminNavDestination(
                    id = "cloud_apps",
                    label = "App Management",
                    categoryId = AdminCategoryId.FIREBASE_CLOUDFLARE,
                    tabIndex = 15,
                    icon = Icons.Default.Apps,
                    description = "Manage all 264 exam apps, status, language defaults & contact info",
                    requiresSuperAdmin = true,
                    keywords = listOf("apps", "app management", "tenant", "tenants", "264", "exam app", "package name", "multi app")
                ),
                AdminNavDestination(
                    id = "cloud_tenant_gen",
                    label = "Tenant Generator",
                    categoryId = AdminCategoryId.FIREBASE_CLOUDFLARE,
                    tabIndex = 16,
                    icon = Icons.Default.Build,
                    description = "Generate & export build configs for new tenant apps",
                    requiresSuperAdmin = true,
                    keywords = listOf("tenant generator", "generator", "new app", "scaffold", "export config", "build identity")
                )
            )
        )
    )

    /**
     * Maps any legacy/current underlying tab index (0..29) back to its single authoritative category.
     */
    fun categoryForTab(tabIndex: Int, subTabArg: Int? = null): AdminCategoryGroup {
        if (tabIndex == 10 && subTabArg == 1) {
            return categories.first { it.id == AdminCategoryId.AUTH_LOGIN }
        }
        if (tabIndex == 2 && (subTabArg == 1 || subTabArg == 2)) {
            return categories.first { it.id == AdminCategoryId.FILE_MANAGER }
        }
        return categories.firstOrNull { cat ->
            cat.destinations.any { dest -> !dest.opensAnimationStudio && dest.tabIndex == tabIndex }
        } ?: categories.first()
    }

    /**
     * Full flat searchable index of every consolidated destination + key fine-grained settings.
     * Each entry points to ONE authoritative location — no duplicates.
     */
    val allSearchableSettings: List<AdminSearchableSetting> by lazy {
        val base = categories.flatMap { cat ->
            cat.destinations.map { dest ->
                AdminSearchableSetting(
                    id = dest.id,
                    title = dest.label,
                    categoryTitle = cat.title,
                    locationLabel = "${cat.shortTitle} → ${dest.label}",
                    description = dest.description,
                    tabIndex = dest.tabIndex,
                    icon = dest.icon,
                    accent = cat.activeBorder,
                    bg = cat.activeBg,
                    subTabArg = dest.subTabArg,
                    opensAnimationStudio = dest.opensAnimationStudio,
                    requiresSuperAdmin = dest.requiresSuperAdmin,
                    keywords = dest.keywords + listOf(cat.title, cat.shortTitle)
                )
            }
        }
        val deepLinks = listOf(
            AdminSearchableSetting(
                id = "deep_header_star",
                title = "Header Star Icon & Custom Upload",
                categoryTitle = "Home Screen & Branding",
                locationLabel = "Home & Brand → Home Header & Star",
                description = "Upload custom header star/icon, pick colors, resize & live preview",
                tabIndex = 10,
                subTabArg = 0,
                icon = Icons.Default.AutoAwesome,
                accent = Color(0xFFC25E1A),
                bg = Color(0xFFFFEFE2),
                keywords = listOf("star", "star icon", "home header icon", "logo", "size", "color", "upload icon")
            ),
            AdminSearchableSetting(
                id = "deep_promo_banner",
                title = "Promotional Banner & Discount Poster",
                categoryTitle = "Home Screen & Branding",
                locationLabel = "Home & Brand → Posters & Banners",
                description = "Preset/custom banner, discount %, offer text, CTA button, schedule & ON/OFF",
                tabIndex = 6,
                icon = Icons.Default.Image,
                accent = Color(0xFFC25E1A),
                bg = Color(0xFFFFEFE2),
                keywords = listOf("discount", "offer", "promo", "promotional banner", "subscription poster", "cta", "red marked")
            ),
            AdminSearchableSetting(
                id = "deep_voice_speed_pitch",
                title = "Speech Speed, Pitch & Indian Voices",
                categoryTitle = "Voice Learning Studio",
                locationLabel = "Voice Studio → Voices & Playback",
                description = "Configure default Indian male/female voices, Telugu/Hindi/Tamil/Kannada/Malayalam/English, speed & pitch",
                tabIndex = 24,
                icon = Icons.Default.GraphicEq,
                accent = Color(0xFF0369A1),
                bg = Color(0xFFE0F2FE),
                requiresSuperAdmin = true,
                keywords = listOf("speech speed", "pitch", "accent", "male", "female", "word highlight", "highlight color", "voice preview")
            ),
            AdminSearchableSetting(
                id = "deep_linked_pages",
                title = "Linked Pages & URL Article Reader",
                categoryTitle = "Current Affairs",
                locationLabel = "Current Affairs → Articles & Editions",
                description = "Manage linked pages, external URL translations & approval status",
                tabIndex = 3,
                icon = Icons.Default.Newspaper,
                accent = Color(0xFF047857),
                bg = Color(0xFFECFDF5),
                keywords = listOf("linked page", "linked pages", "url article", "reader", "external url", "extract")
            ),
            AdminSearchableSetting(
                id = "deep_mcq_active_counts",
                title = "Live Active MCQ Counts & Sync",
                categoryTitle = "Home Screen & Branding",
                locationLabel = "Home & Brand → Live Dashboard",
                description = "Authoritative active MCQ, Subject, Unit, Topic & Set counts (active files only)",
                tabIndex = 19,
                icon = Icons.Default.Sensors,
                accent = Color(0xFFC25E1A),
                bg = Color(0xFFFFEFE2),
                keywords = listOf("mcq count", "active mcq", "refresh", "sync count", "deleted mcq")
            ),
            AdminSearchableSetting(
                id = "deep_r2_storage",
                title = "Cloudflare R2 & CDN Base URL",
                categoryTitle = "Firebase & Cloudflare",
                locationLabel = "Cloud & Apps → Cloudflare CDN & R2",
                description = "Manage worker URL, R2 bucket endpoint & real-time global_config/storage sync",
                tabIndex = 21,
                icon = Icons.Default.CloudQueue,
                accent = Color(0xFF8A4F17),
                bg = Color(0xFFFAF3E6),
                requiresSuperAdmin = true,
                keywords = listOf("r2", "cloudflare r2", "worker", "cdn base url", "media url", "assets")
            )
        )
        base + deepLinks
    }

    fun search(query: String): List<AdminSearchableSetting> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return emptyList()
        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        return allSearchableSettings
            .mapNotNull { item ->
                val titleLower = item.title.lowercase()
                val descLower = item.description.lowercase()
                val catLower = item.categoryTitle.lowercase()
                val kwLower = item.keywords.joinToString(" ").lowercase()
                val hay = "$titleLower $catLower $descLower $kwLower"
                if (!tokens.all { hay.contains(it) }) return@mapNotNull null
                val score = when {
                    titleLower == q -> 100
                    titleLower.startsWith(q) -> 80
                    titleLower.contains(q) -> 60
                    kwLower.contains(q) -> 40
                    catLower.contains(q) -> 25
                    else -> 10
                }
                item to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}

/**
 * Compact global search bar for jumping instantly to any Admin Panel setting or category.
 */
@Composable
fun AdminGlobalSettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<AdminSearchableSetting>,
    isSingleAdminAuthorized: Boolean,
    onSelectResult: (AdminSearchableSetting) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFFFAF6EE))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFFFFDF9),
            border = BorderStroke(
                width = 1.dp,
                color = if (query.isNotBlank()) Color(0xFF0F766E) else Color(0xFFDFCEB4)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 42.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search settings",
                    tint = Color(0xFF0F766E),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search any setting (voice, star, R2, legal, trash, login...)",
                            fontSize = 11.5.sp,
                            color = Color(0xFF78716C),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color(0xFF1F2937),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(Color(0xFF0F766E)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_settings_search_input")
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("admin_settings_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = query.isNotBlank(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFFFDF9),
                border = BorderStroke(1.dp, Color(0xFFD5C8F2)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_settings_search_results")
            ) {
                if (results.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "No matching setting for \"$query\". Try voice, poster, firebase, trash, or legal.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        results.take(8).forEach { result ->
                            val locked = result.requiresSuperAdmin && !isSingleAdminAuthorized
                            Surface(
                                onClick = { onSelectResult(result) },
                                shape = RoundedCornerShape(9.dp),
                                color = result.bg.copy(alpha = 0.65f),
                                border = BorderStroke(0.8.dp, result.accent.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_search_hit_${result.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(result.accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = result.icon,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = result.title,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF1F2937),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (locked) {
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = "Super Admin only",
                                                    tint = Color(0xFFB45309),
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = result.locationLabel,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = result.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Open setting",
                                        tint = result.accent,
                                        modifier = Modifier.size(14.dp)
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
 * Compact, mobile-friendly expandable category directory shown on the Admin Overview.
 * Keeps every consolidated hub & sub-section organized with one authoritative destination each.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminExpandableCategoryDirectory(
    isSingleAdminAuthorized: Boolean,
    onOpenDestination: (AdminNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val groups = remember {
        AdminSettingsRegistry.categories.filter { it.id != AdminCategoryId.OVERVIEW }
    }
    // Start with the first two core categories expanded for fast visual scanning
    var expandedIds by remember {
        mutableStateOf(setOf(AdminCategoryId.HOME_BRANDING, AdminCategoryId.CONTENT_MGMT))
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        groups.forEach { group ->
            val isExpanded = group.id in expandedIds
            Surface(
                color = group.activeBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(if (isExpanded) 1.3.dp else 1.dp, group.activeBorder.copy(alpha = if (isExpanded) 0.7f else 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_cat_card_${group.id.name.lowercase()}")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                expandedIds = if (isExpanded) {
                                    expandedIds - group.id
                                } else {
                                    expandedIds + group.id
                                }
                            }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(group.activeBorder),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = group.icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = group.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = group.activeText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = group.activeBorder.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "${group.destinations.size}",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = group.activeBorder,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = group.subtitle,
                                fontSize = 10.5.sp,
                                color = Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse ${group.title}" else "Expand ${group.title}",
                            tint = group.activeBorder,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 11.dp, end = 11.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                group.destinations.forEach { dest ->
                                    val locked = dest.requiresSuperAdmin && !isSingleAdminAuthorized
                                    Surface(
                                        onClick = { onOpenDestination(dest) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFFFFDF9),
                                        border = BorderStroke(1.dp, group.activeBorder.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_dir_${dest.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = dest.icon,
                                                contentDescription = null,
                                                tint = group.activeBorder,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = dest.label,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = group.activeText,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            if (locked) {
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = "Super Admin only",
                                                    tint = Color(0xFFB45309),
                                                    modifier = Modifier.size(12.dp)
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
        }
    }
}
