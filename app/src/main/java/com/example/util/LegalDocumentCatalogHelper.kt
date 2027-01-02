package com.example.util

import com.example.model.DrawerMenuItemConfig
import com.example.model.LegalDocType
import com.example.model.LegalDocument

/**
 * Single authoritative helper for consolidating, deduplicating, isolating per app,
 * and rendering approved Legal Documents in both User App Side Navigation and
 * LegalSupportCenterScreen.
 */
object LegalDocumentCatalogHelper {

    /**
     * Canonical alias mapping so overlapping/duplicate document types never appear twice
     * while preserving distinct policies.
     */
    fun canonicalDocType(type: LegalDocType): LegalDocType = when (type) {
        LegalDocType.TERMS_CONDITIONS_SECONDARY -> LegalDocType.TERMS_CONDITIONS
        LegalDocType.COPYRIGHT_INTELLECTUAL_PROPERTY -> LegalDocType.COPYRIGHT_POLICY
        LegalDocType.THIRD_PARTY_SERVICES_DISCLOSURE -> LegalDocType.THIRD_PARTY_DISCLOSURE
        else -> type
    }

    /**
     * Ordered list of the 14 required core Legal & Communications documents shown
     * beneath Terms & Conditions in the User App Side Navigation.
     */
    val canonicalDisplayOrder: List<LegalDocType> = listOf(
        LegalDocType.REFUND_CANCELLATION,
        LegalDocType.PRIVACY_POLICY,
        LegalDocType.TERMS_CONDITIONS,
        LegalDocType.DISCLAIMER,
        LegalDocType.GRIEVANCE_POLICY,
        LegalDocType.DATA_DELETION,
        LegalDocType.ACCEPTABLE_USE,
        LegalDocType.THIRD_PARTY_DISCLOSURE,
        LegalDocType.SECURITY_COMPLIANCE,
        LegalDocType.ACADEMIC_INTEGRITY,
        LegalDocType.SHIPPING_DELIVERY,
        LegalDocType.COOKIE_POLICY,
        LegalDocType.ABOUT_US,
        LegalDocType.CONTACT_US
    )

    /**
     * Returns strictly distinct, enabled, published Legal Documents visible to [activeAppId].
     * - App-specific configured documents take precedence over global/default documents.
     * - Disabled or unpublished (DRAFT/ARCHIVED) admin overrides hide that document cleanly.
     * - Duplicate/alias types are consolidated without dropping distinct documents.
     */
    fun consolidateApprovedForApp(
        configuredDocs: List<LegalDocument>,
        defaultDocs: List<LegalDocument>,
        activeAppId: String
    ): List<LegalDocument> {
        val cleanActive = TenantAuthManager.normalizeInternalAppId(activeAppId)
            .ifBlank { activeAppId.trim() }

        fun matchesApp(doc: LegalDocument): Boolean {
            if (doc.mappedAppIds.isEmpty()) return true
            return doc.mappedAppIds.any { raw ->
                val cleanMapped = raw.trim()
                cleanMapped.equals("ALL", ignoreCase = true) ||
                    cleanMapped.equals(activeAppId, ignoreCase = true) ||
                    TenantAuthManager.normalizeInternalAppId(cleanMapped).equals(cleanActive, ignoreCase = true)
            }
        }

        // Track canonical types explicitly configured for THIS app (including disabled/draft overrides)
        val appScopedConfigured = configuredDocs
            .filter { matchesApp(it) }
            .sortedByDescending { it.lastUpdated }
            .groupBy { canonicalDocType(it.type) }

        val defaultsByType = defaultDocs
            .associateBy { canonicalDocType(it.type) }

        val allCanonicalTypes = (appScopedConfigured.keys + defaultsByType.keys).toMutableSet()
        allCanonicalTypes.remove(LegalDocType.HELP_CENTER)
        val resolved = mutableListOf<LegalDocument>()

        for (type in allCanonicalTypes) {
            val overrides = appScopedConfigured[type].orEmpty()
            val winner = if (overrides.isNotEmpty()) {
                // Most recently updated override wins; if disabled or unpublished, hide it cleanly.
                overrides.first().takeIf { it.isEnabled && it.isPublished }
            } else {
                defaultsByType[type]?.takeIf { it.isEnabled && it.isPublished }
            }
            if (winner != null) {
                resolved.add(winner.copy(type = type))
            }
        }

        return resolved.sortedWith(
            compareBy<LegalDocument> { doc ->
                val idx = canonicalDisplayOrder.indexOf(doc.type)
                if (idx >= 0) idx else 100 + doc.order
            }.thenBy { it.title.lowercase() }
        )
    }

    /**
     * Converts an approved [LegalDocument] into a premium pastel Side Navigation card
     * matching the exact existing `DrawerMenuItemConfig` design system.
     */
    fun toDrawerMenuItem(doc: LegalDocument, orderIndex: Int): DrawerMenuItemConfig {
        data class StyleSpec(
            val iconName: String,
            val badge: String,
            val subtitle: String,
            val accent: Long,
            val bg: Long,
            val border: Long,
            val iconBg: Long
        )
        val style = when (doc.type) {
            LegalDocType.PRIVACY_POLICY -> StyleSpec("security", "SECURE", "Data security & privacy guidelines", 0xFF059669, 0xFFECFDF5, 0xFFA7F3D0, 0xFFD1FAE5)
            LegalDocType.TERMS_CONDITIONS -> StyleSpec("description", "RULES", "App usage & service agreement", 0xFF4F46E5, 0xFFEEF2FF, 0xFFC7D2FE, 0xFFE0E7FF)
            LegalDocType.REFUND_CANCELLATION -> StyleSpec("receipt_long", "REFUND", "Terms for purchases & refunds", 0xFFD97706, 0xFFFFFBEB, 0xFFFDE68A, 0xFFFEF3C7)
            LegalDocType.DISCLAIMER -> StyleSpec("info", "NOTICE", "Non-affiliation & exam disclaimer", 0xFF0284C7, 0xFFF0F9FF, 0xFFBAE6FD, 0xFFE0F2FE)
            LegalDocType.GRIEVANCE_POLICY -> StyleSpec("gavel", "DESK", "Grievance redressal & escalation", 0xFF7C3AED, 0xFFF5F3FF, 0xFFDDD6FE, 0xFFEDE9FE)
            LegalDocType.DATA_DELETION -> StyleSpec("delete", "DATA", "Account deletion & retention", 0xFFBE185D, 0xFFFDF2F8, 0xFFFBCFE8, 0xFFFCE7F3)
            LegalDocType.ACCEPTABLE_USE -> StyleSpec("verified_user", "USE", "Permitted platform usage rules", 0xFF0F766E, 0xFFF0FDFA, 0xFF99F6E4, 0xFFCCFBF1)
            LegalDocType.THIRD_PARTY_DISCLOSURE -> StyleSpec("hub", "SDK", "Third-party services & SDKs", 0xFF4338CA, 0xFFEEF2FF, 0xFFC7D2FE, 0xFFE0E7FF)
            LegalDocType.SECURITY_COMPLIANCE -> StyleSpec("shield", "SAFETY", "Data protection & security practices", 0xFF047857, 0xFFECFDF5, 0xFFA7F3D0, 0xFFD1FAE5)
            LegalDocType.ACADEMIC_INTEGRITY -> StyleSpec("school", "STUDY", "Fair practice & content integrity", 0xFFC2410C, 0xFFFFF7ED, 0xFFFED7AA, 0xFFFFEDD5)
            LegalDocType.SHIPPING_DELIVERY -> StyleSpec("local_shipping", "DIGITAL", "Digital access & delivery terms", 0xFF0369A1, 0xFFF0F9FF, 0xFFBAE6FD, 0xFFE0F2FE)
            LegalDocType.COOKIE_POLICY -> StyleSpec("info", "CACHE", "Local storage & tracking policy", 0xFF6D28D9, 0xFFF5F3FF, 0xFFDDD6FE, 0xFFEDE9FE)
            LegalDocType.ABOUT_US -> StyleSpec("business", "ABOUT", "Platform mission & overview", 0xFF1D4ED8, 0xFFEFF6FF, 0xFFBFDBFE, 0xFFDBEAFE)
            LegalDocType.HELP_CENTER -> StyleSpec("help", "HELP", "Guides, FAQs & troubleshooting", 0xFF0D9488, 0xFFF0FDFA, 0xFF99F6E4, 0xFFCCFBF1)
            LegalDocType.CONTACT_US -> StyleSpec("contact_support", "24/7", "Support email & contact desk", 0xFFE11D48, 0xFFFFF1F2, 0xFFFECDD3, 0xFFFFE4E6)
            else -> StyleSpec("description", "LEGAL", doc.type.category, 0xFF4338CA, 0xFFF5F3FF, 0xFFDDD6FE, 0xFFEDE9FE)
        }
        return DrawerMenuItemConfig(
            id = "legal_${doc.type.id}",
            sectionKey = "LEGAL_SUPPORT",
            title = doc.title.ifBlank { doc.type.title },
            subtitle = style.subtitle,
            iconName = style.iconName,
            badgeText = style.badge,
            badgeBgColorHex = style.accent,
            badgeTextColorHex = 0xFFFFFFFF,
            cardBgColorHex = style.bg,
            cardBorderColorHex = style.border,
            iconBoxBgColorHex = style.iconBg,
            iconTintHex = style.accent,
            hasLeftBarAccent = true,
            leftBarColorHex = style.accent,
            order = orderIndex
        )
    }
}
