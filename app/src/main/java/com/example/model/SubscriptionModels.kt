package com.example.model

import java.util.UUID

enum class PlanStatus {
    ACTIVE,
    SCHEDULED,
    INACTIVE,
    EXPIRED
}

data class SubscriptionPlan(
    val id: String = UUID.randomUUID().toString(),
    val name: String, // durationLabel e.g. "12 Months"
    val subtitle: String, // e.g. "Complete Plan"
    val price: Int,
    val originalPrice: Int,
    val effectiveMonthly: String,
    val discountText: String,
    val iconEmoji: String,
    val features: List<String>,

    // Authoritative billing & validity fields shared across Student App, Admin Panel & Backend
    val durationDays: Int = 30,
    val currency: String = "INR",
    val currencySymbol: String = "₹",

    // Centralized 264-app prepaid catalog metadata (Google Play Billing)
    val pricingTier: String = "",
    val billingPeriod: String = "",
    val planType: String = "PREPAID",
    val autoRenewal: Boolean = false,
    val allowPrepaidExtension: Boolean = false,
    val mustRepurchaseAfterExpiry: Boolean = true,
    val countryAvailability: String = "IN",
    val configurationStatus: String = "NOT_CONFIGURED",
    val productIdReference: String = "",
    val basePlanIdReference: String = "",
    val isConsoleVerified: Boolean = false,

    // Admin management fields
    val displayOrder: Int = 0,
    val status: PlanStatus = PlanStatus.ACTIVE,
    val isBestValue: Boolean = false,

    // Hex colors for UI
    val buttonColorHex: String = "#2563EB",
    val cardBgColorHex: String = "#EFF6FF",
    val borderColorHex: String = "#BFDBFE",

    // Target App Distribution Scope ("ALL" or specific app IDs e.g. ["andhra-pradesh-appsc-group-2"])
    val targetAppIds: List<String> = listOf("ALL"),

    // Scheduling and Lifecycle
    val activateAt: Long? = null,
    val expiresAt: Long? = null,
    val isSoftDeleted: Boolean = false,
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun storageKey(): String {
        val cleanScope = targetAppIds
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return when {
            cleanScope.isEmpty() || cleanScope.any { it.equals("ALL", ignoreCase = true) } -> "${id}::ALL"
            cleanScope.size == 1 -> "${id}::${cleanScope.first()}"
            else -> "${id}::${cleanScope.sorted().joinToString(",")}"
        }
    }
}

data class SubscriptionBackgroundModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val imageUrl: String,
    val title: String = "",
    val subtitle: String = "",
    val mappedAppIds: List<String> = listOf("ALL"),
    val isEnabled: Boolean = true,
    val order: Int = 0
)

data class SubscriptionQuoteModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val quote: String,
    val mappedAppIds: List<String> = listOf("ALL"),
    val isEnabled: Boolean = true
)
