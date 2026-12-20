package com.example.model

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.util.AdminSessionManager
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import kotlinx.serialization.Serializable

/**
 * Per-application isolated PDF card appearance configuration stored at:
 * `/apps/{appId}/configs/pdf_card_appearance`
 *
 * Strict Invariants:
 * - Scoped exclusively to one `appId` + `tenantId` (`firebaseAuthTenantId`).
 * - Never shared globally ("ALL" is rejected) and never mutated by non-admin users.
 * - Defaults align pixel-for-pixel with Subject Card dimensions (`150.dp` image + `56.dp` footer,
 *   `18.dp` corner radius, `2.dp` border, `6.dp` shadow, `4.dp` elevation, `Cinzel` title).
 */
@Serializable
data class PdfCardAppearanceConfig(
    val appId: String,
    val tenantId: String,
    val artworkUrl: String = "",
    val artworkStoragePath: String = "",
    val artworkUpdatedAt: Long = 0L,
    val backgroundColorHex: String = "#0F172A",
    val imageContainerBgHex: String = "#0B1120",
    val gradientStartHex: String = "#99000000",
    val gradientEndHex: String = "#73000000",
    val useGradientOverlay: Boolean = true,
    val footerBgColorHex: String = "#0F172A",
    val borderColorHex: String = "#FFD700",
    val borderSecondaryColorHex: String = "#F59E0B",
    val borderThicknessDp: Float = 2.0f,
    val cornerRadiusDp: Int = 18,
    val edgeStyle: String = EDGE_GOLD_SHIMMER,
    val shadowElevationDp: Int = 6,
    val cardElevationDp: Int = 4,
    val fontFamily: String = "Cinzel",
    val titleFontWeight: String = FONT_WEIGHT_BLACK,
    val titleFontSizeSp: Float = 14.5f,
    val titleColorHex: String = "#FFFFFF",
    val subtitleColorHex: String = "#FDE68A",
    val badgeBgColorHex: String = "#2563EB",
    val badgeTextColorHex: String = "#FFFFFF",
    val iconName: String = "PictureAsPdf",
    val gradientDirection: String = GRADIENT_VERTICAL,
    val badgeTag: String = BADGE_AUTO,
    val imageScaleMode: String = SCALE_CROP,
    val imageAlignment: String = ALIGN_CENTER,
    val contentAlignment: String = TEXT_START,
    val updatedByAdminEmail: String = "",
    val updatedAt: Long = 0L
) {
    companion object {
        const val EDGE_GOLD_SHIMMER = "GOLD_SHIMMER"
        const val EDGE_SOLID = "SOLID"
        const val EDGE_GRADIENT = "GRADIENT"
        const val EDGE_DOUBLE_LINE = "DOUBLE_LINE"
        const val EDGE_DASHED = "DASHED"

        const val FONT_WEIGHT_NORMAL = "NORMAL"
        const val FONT_WEIGHT_MEDIUM = "MEDIUM"
        const val FONT_WEIGHT_SEMIBOLD = "SEMIBOLD"
        const val FONT_WEIGHT_BOLD = "BOLD"
        const val FONT_WEIGHT_BLACK = "BLACK"

        const val GRADIENT_VERTICAL = "VERTICAL"
        const val GRADIENT_DIAGONAL = "DIAGONAL"
        const val GRADIENT_RADIAL = "RADIAL"

        const val BADGE_AUTO = "AUTO"
        const val BADGE_NEW = "NEW"
        const val BADGE_UPDATED = "UPDATED"
        const val BADGE_PREMIUM = "PREMIUM"
        const val BADGE_NONE = "NONE"

        const val SCALE_CROP = "CROP"
        const val SCALE_FIT = "FIT"

        const val ALIGN_TOP = "TOP"
        const val ALIGN_CENTER = "CENTER"
        const val ALIGN_BOTTOM = "BOTTOM"

        const val TEXT_START = "START"
        const val TEXT_CENTER = "CENTER"

        val EDGE_STYLES = listOf(
            EDGE_GOLD_SHIMMER,
            EDGE_SOLID,
            EDGE_GRADIENT,
            EDGE_DOUBLE_LINE,
            EDGE_DASHED
        )

        val FONT_WEIGHTS = listOf(
            FONT_WEIGHT_NORMAL,
            FONT_WEIGHT_MEDIUM,
            FONT_WEIGHT_SEMIBOLD,
            FONT_WEIGHT_BOLD,
            FONT_WEIGHT_BLACK
        )

        val GRADIENT_DIRECTIONS = listOf(
            GRADIENT_VERTICAL,
            GRADIENT_DIAGONAL,
            GRADIENT_RADIAL
        )

        val BADGE_TAGS = listOf(
            BADGE_AUTO,
            BADGE_NEW,
            BADGE_UPDATED,
            BADGE_PREMIUM,
            BADGE_NONE
        )

        val IMAGE_SCALE_MODES = listOf(SCALE_CROP, SCALE_FIT)
        val IMAGE_ALIGNMENTS = listOf(ALIGN_TOP, ALIGN_CENTER, ALIGN_BOTTOM)
        val CONTENT_ALIGNMENTS = listOf(TEXT_START, TEXT_CENTER)

        val FONT_FAMILIES = listOf(
            "Cinzel",
            "Playfair Display",
            "Montserrat",
            "Roboto",
            "Open Sans",
            "Serif",
            "SansSerif",
            "Monospace"
        )

        val ICON_NAMES = listOf(
            "PictureAsPdf",
            "MenuBook",
            "Description",
            "AutoStories",
            "WorkspacePremium",
            "LibraryBooks"
        )

        fun defaultForApp(appId: String, tenantId: String): PdfCardAppearanceConfig {
            val normalizedId = TenantAuthManager.normalizeInternalAppId(appId)
                .takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                ?: TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID
            val resolvedTenantId = tenantId.trim().ifBlank {
                TenantAuthManager.resolveBindingForAppId(normalizedId).firebaseAuthTenantId
            }
            return PdfCardAppearanceConfig(
                appId = normalizedId,
                tenantId = resolvedTenantId
            )
        }
    }
}

/**
 * Authorization & app/tenant boundary guard for PDF card appearance changes and artwork uploads.
 * Blocks standard users, logged-out sessions, Reviewer mode, and cross-app / "ALL" bulk mutations.
 */
object PdfCardDesignAuthGuard {

    fun isAuthorizedAdminState(
        isAdminLoggedIn: Boolean,
        isVerifiedSingleAdmin: Boolean
    ): Boolean {
        return isAdminLoggedIn && isVerifiedSingleAdmin
    }

    fun isAuthorizedAdmin(context: Context?): Boolean {
        return com.example.util.AdminAuthorizationManager.isAuthorizedAdminSession(context)
    }

    fun validateAppAndTenantMatch(
        expectedAppId: String,
        expectedTenantId: String,
        config: PdfCardAppearanceConfig
    ): Result<PdfCardAppearanceConfig> {
        val cleanExpectedAppId = expectedAppId.trim()
        val cleanExpectedTenantId = expectedTenantId.trim()
        val configAppId = config.appId.trim()
        val configTenantId = config.tenantId.trim()

        if (cleanExpectedAppId.isBlank() || cleanExpectedAppId.equals("ALL", ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("PDF card appearance must target a single specific appId (never 'ALL' or blank).")
            )
        }
        if (cleanExpectedTenantId.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Missing tenantId for app '$cleanExpectedAppId'.")
            )
        }
        if (!configAppId.equals(cleanExpectedAppId, ignoreCase = true)) {
            return Result.failure(
                SecurityException("App ID mismatch: expected '$cleanExpectedAppId' but config specifies '$configAppId'.")
            )
        }
        if (!configTenantId.equals(cleanExpectedTenantId, ignoreCase = true)) {
            return Result.failure(
                SecurityException("Tenant ID mismatch: expected '$cleanExpectedTenantId' but config specifies '$configTenantId'.")
            )
        }
        return Result.success(
            config.copy(
                appId = cleanExpectedAppId,
                tenantId = cleanExpectedTenantId
            )
        )
    }
}

fun isValidPdfCardHexColor(hex: String): Boolean {
    val clean = hex.trim().removePrefix("#")
    return (clean.length == 6 || clean.length == 8) && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
}

fun normalizePdfCardHexColor(hex: String): String? {
    val clean = hex.trim().removePrefix("#").uppercase()
    if (!isValidPdfCardHexColor(clean)) return null
    return "#$clean"
}

fun parsePdfCardColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    return try {
        when (clean.length) {
            6 -> Color(("FF$clean").toLong(16))
            8 -> Color(clean.toLong(16))
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
