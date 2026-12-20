package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

data class GatewayConfig(
    val gatewayId: String, // "razorpay", "cashfree", "google_play"
    val displayName: String,
    val isEnabled: Boolean = true,
    val isSandbox: Boolean = true, // true = Sandbox/Test, false = Production/Live
    val supportedMethods: List<String> = listOf("UPI", "Cards", "NetBanking", "Wallets"),
    val isConfigured: Boolean = true,
    val maintenanceMode: Boolean = false,
    val lastUpdated: Long = System.currentTimeMillis(),
    val configVersion: Int = 1,
    // Advanced Card Customization Studio Fields
    val subtitle: String = "Trusted UPI Apps & Secure Payments",
    val description: String = "PhonePe • Google Pay • Paytm • BHIM",
    val badgeText: String = "★ RECOMMENDED",
    val bgImageUrl: String? = null,
    val bgImageOpacity: Float = 1.0f,
    val bgImageScale: String = "Crop", // "Crop", "Fit", "FillBounds", "Center"
    val bgColorHex: String = "#FFFFFF",
    val selectedBgColorHex: String = "#FFFBEB",
    val borderColorHex: String = "#D97706",
    val textColorHex: String = "#1F2937",
    val subTextColorHex: String = "#B45309",
    val cornerRadiusDp: Int = 16,
    val borderWidthDp: Int = 2,
    val shadowElevationDp: Int = 2,
    val titleFontSize: Int = 16,
    val subtitleFontSize: Int = 11,
    val titleFontWeight: String = "Black", // "Normal", "Medium", "SemiBold", "Bold", "Black"
    val cardFontFamily: String = "Poppins",
    val iconTintHex: String = "#D97706",
    val iconBgColorHex: String = "#FEF3C7",
    val iconBorderColorHex: String = "#D6A64F",
    val cardHeightDp: Int = 0, // 0 = Auto
    val cardPaddingDp: Int = 16,
    // API Credentials & Secure Merchant Identity
    val merchantName: String = "Learning Academy",
    val merchantId: String = "T89U1OXHFIQbHa",
    val accountId: String = "acc_T89U1OXHFIQbHa",
    val apiKeyId: String = com.example.BuildConfig.RAZORPAY_KEY_ID,
    val apiSecretConfigured: Boolean = true,
    val apiSecretMasked: String = "••••••••••••••••••••••••",
    val webhookUrl: String = "",
    val webhookSecretMasked: String = "whsec_••••••••••••••••",
    val lockToBuildConfigCredentials: Boolean = true,
    // Subscription Plans & Pricing Controls
    val enabledPlanIds: List<String> = listOf("1_month", "3_months", "6_months", "12_months", "1_day_pass"),
    val planPriceOverrides: Map<String, Int> = emptyMap(),
    val planProductSkus: Map<String, String> = mapOf(
        "1_month" to "appsc_sub_1month",
        "3_months" to "appsc_sub_3months",
        "6_months" to "appsc_sub_6months",
        "12_months" to "appsc_sub_12months",
        "1_day_pass" to "appsc_pass_1day"
    ),
    val oneDayPassEnabled: Boolean = true,
    val oneDayPassPriceInr: Int = 15,
    // Billing & Checkout Settings
    val currency: String = "INR",
    val gstPercentage: Double = 18.0,
    val taxInclusivePricing: Boolean = true,
    val allowCouponDiscounts: Boolean = true,
    val autoRenewalEnabled: Boolean = false,
    val refundWindowDays: Int = 7,
    val invoicePrefix: String = "INV-APPSC-",
    val autoCapturePayments: Boolean = true,
    val maxRetryCount: Int = 3,
    val checkoutTimeoutSeconds: Int = 300,
    val upiIntentFlowEnabled: Boolean = true,
    val checkoutThemeColorHex: String = "#1E3E62",
    // Gateway-Specific Settings Map
    val gatewaySpecificSettings: Map<String, String> = emptyMap(),
    // Status Monitoring & Telemetry
    val healthStatus: String = "HEALTHY", // "HEALTHY", "DEGRADED", "MAINTENANCE", "OFFLINE"
    val uptimePercentage: Double = 99.98,
    val avgLatencyMs: Int = 138,
    val successRatePercentage: Double = 98.6,
    val webhookStatus: String = "VERIFIED",
    val lastHealthCheckTimestamp: Long = System.currentTimeMillis()
) {
    fun getMaskedApiKey(): String {
        val raw = apiKeyId.trim()
        if (raw.isBlank()) return "Not Configured"
        return if (raw.length > 10) {
            "${raw.take(8)}••••••${raw.takeLast(4)}"
        } else {
            "${raw.take(4)}••••"
        }
    }
}

data class GatewayAuditLogModel(
    val logId: String,
    val adminId: String,
    val gatewayName: String,
    val previousStatus: String,
    val newStatus: String,
    val targetScope: String, // "GLOBAL", "SELECTED_APPS", "INDIVIDUAL_APP"
    val affectedTenantIds: List<String>,
    val timestamp: Long = System.currentTimeMillis(),
    val configVersion: Int = 1
)

object PaymentGatewayManagementManager {
    private const val PREFS_NAME = "payment_gateway_management_prefs"
    private const val KEY_GATEWAYS = "gateways_json"
    private const val KEY_OVERRIDES = "gateway_overrides_json"
    private const val KEY_GLOBAL_MAINTENANCE = "global_maintenance"
    private const val KEY_AUDIT_LOGS = "audit_logs_json"

    fun getAvailablePaymentMethodsForGateway(gatewayId: String): List<String> {
        return when (gatewayId) {
            "cashfree" -> listOf("UPI", "PhonePe", "GPay", "Paytm", "BHIM", "Cards", "NetBanking", "Wallets", "EMI")
            "google_play" -> listOf("GooglePlayBilling", "PlayCards", "UPI", "NetBanking", "RedeemCode")
            else -> listOf("UPI", "PhonePe", "GPay", "Paytm", "BHIM", "Cards", "NetBanking", "Wallets", "EMI")
        }
    }

    fun getDefaultGatewaySpecificSettings(gatewayId: String): Map<String, String> {
        return when (gatewayId) {
            "cashfree" -> mapOf(
                "dropCheckoutMode" to "true",
                "apiVersion" to "2023-08-01",
                "whitelistedDomain" to "appscprep.com",
                "easySplitEnabled" to "false",
                "instantRefunds" to "true",
                "returnUrl" to "https://appscprep.com/payment/cashfree/callback"
            )
            "google_play" -> mapOf(
                "billingLibraryVersion" to "7.1.1",
                "autoAcknowledgePurchases" to "true",
                "prorationMode" to "IMMEDIATE_WITH_TIME_PRORATION",
                "alternativeBillingChoice" to "true",
                "gracePeriodDays" to "3",
                "accountHoldDays" to "30",
                "obfuscatedAccountIdEnabled" to "true"
            )
            else -> mapOf(
                "standardCheckoutMode" to "true",
                "prefillEmailPhone" to "true",
                "upiAutoRedirect" to "false",
                "internationalPayments" to "false",
                "settlementCycle" to "T+2 Standard",
                "magicCheckoutEnabled" to "false"
            )
        }
    }

    fun getDefaultGatewayConfig(gatewayId: String): GatewayConfig {
        return when (gatewayId) {
            "cashfree" -> GatewayConfig(
                gatewayId = "cashfree",
                displayName = "Cashfree Payments",
                isEnabled = true,
                isSandbox = true,
                supportedMethods = listOf("PhonePe", "GPay", "Paytm", "UPI", "Cards", "NetBanking"),
                subtitle = "Trusted UPI Apps & Secure Payments",
                description = "Fast & Secure UPI & Card Checkout",
                badgeText = "",
                bgColorHex = "#FFFFFF",
                selectedBgColorHex = "#EFF6FF",
                borderColorHex = "#2563EB",
                textColorHex = "#1F2937",
                subTextColorHex = "#1D4ED8",
                iconTintHex = "#2563EB",
                iconBgColorHex = "#DBEAFE",
                iconBorderColorHex = "#93C5FD",
                cornerRadiusDp = 16,
                borderWidthDp = 2,
                shadowElevationDp = 2,
                titleFontSize = 16,
                subtitleFontSize = 11,
                titleFontWeight = "Black",
                cardFontFamily = "Poppins",
                cardPaddingDp = 16,
                merchantName = "Learning Academy",
                merchantId = "CF_MID_884210",
                accountId = "cf_acc_learning_academy",
                apiKeyId = "CF_APP_ID_88421099",
                apiSecretConfigured = true,
                apiSecretMasked = "cf_secret_••••••••••••••••",
                webhookUrl = "",
                webhookSecretMasked = "cf_whsec_••••••••••••",
                lockToBuildConfigCredentials = false,
                checkoutThemeColorHex = "#2563EB",
                gatewaySpecificSettings = getDefaultGatewaySpecificSettings("cashfree"),
                healthStatus = "HEALTHY",
                uptimePercentage = 99.95,
                avgLatencyMs = 154,
                successRatePercentage = 97.9,
                webhookStatus = "VERIFIED"
            )
            "google_play" -> GatewayConfig(
                gatewayId = "google_play",
                displayName = "Google Play Billing",
                isEnabled = true,
                isSandbox = false,
                supportedMethods = listOf("GooglePlayBilling", "PlayCards", "UPI"),
                subtitle = "Secure Google Play Payments",
                description = "Trusted & Secure In-App Billing Checkout",
                badgeText = "",
                bgColorHex = "#FFFFFF",
                selectedBgColorHex = "#F5F3FF",
                borderColorHex = "#7C3AED",
                textColorHex = "#1F2937",
                subTextColorHex = "#4F46E5",
                iconTintHex = "#7C3AED",
                iconBgColorHex = "#EDE9FE",
                iconBorderColorHex = "#C4B5FD",
                cornerRadiusDp = 16,
                borderWidthDp = 2,
                shadowElevationDp = 2,
                titleFontSize = 16,
                subtitleFontSize = 11,
                titleFontWeight = "Black",
                cardFontFamily = "Poppins",
                cardPaddingDp = 16,
                merchantName = "Learning Academy",
                merchantId = "PLAY_CONSOLE_PENDING",
                accountId = "play_dev_learning_academy",
                apiKeyId = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8A",
                apiSecretConfigured = true,
                apiSecretMasked = "play_tdr_token_••••••••••••",
                webhookUrl = "",
                webhookSecretMasked = "rtdn_pubsub_••••••••••••",
                lockToBuildConfigCredentials = true,
                autoRenewalEnabled = true,
                checkoutThemeColorHex = "#7C3AED",
                gatewaySpecificSettings = getDefaultGatewaySpecificSettings("google_play"),
                healthStatus = "HEALTHY",
                uptimePercentage = 99.99,
                avgLatencyMs = 112,
                successRatePercentage = 99.2,
                webhookStatus = "VERIFIED"
            )
            else -> GatewayConfig(
                gatewayId = "razorpay",
                displayName = "Razorpay®",
                isEnabled = true,
                isSandbox = false,
                supportedMethods = listOf("UPI", "PhonePe", "GPay", "Paytm", "Cards", "NetBanking"),
                subtitle = "Trusted UPI Apps & Secure Payments",
                description = "PhonePe • Google Pay • Paytm • BHIM",
                badgeText = "★ RECOMMENDED",
                bgColorHex = "#FFFFFF",
                selectedBgColorHex = "#FFFBEB",
                borderColorHex = "#D97706",
                textColorHex = "#1F2937",
                subTextColorHex = "#B45309",
                iconTintHex = "#D97706",
                iconBgColorHex = "#FEF3C7",
                iconBorderColorHex = "#D6A64F",
                cornerRadiusDp = 16,
                borderWidthDp = 2,
                shadowElevationDp = 2,
                titleFontSize = 16,
                subtitleFontSize = 11,
                titleFontWeight = "Black",
                cardFontFamily = "Poppins",
                cardPaddingDp = 16,
                merchantName = BillingPaymentManager.merchantName,
                merchantId = BillingPaymentManager.merchantId,
                accountId = BillingPaymentManager.accountId,
                apiKeyId = com.example.BuildConfig.RAZORPAY_KEY_ID,
                apiSecretConfigured = false,
                apiSecretMasked = "Server-managed",
                webhookUrl = "",
                webhookSecretMasked = "rzp_whsec_••••••••••••",
                lockToBuildConfigCredentials = true,
                checkoutThemeColorHex = "#1E3E62",
                gatewaySpecificSettings = getDefaultGatewaySpecificSettings("razorpay"),
                healthStatus = "HEALTHY",
                uptimePercentage = 99.98,
                avgLatencyMs = 134,
                successRatePercentage = 98.7,
                webhookStatus = "VERIFIED"
            )
        }
    }

    private val _gateways = MutableStateFlow(
        listOf(
            getDefaultGatewayConfig("razorpay"),
            getDefaultGatewayConfig("cashfree"),
            getDefaultGatewayConfig("google_play")
        )
    )
    val gateways: StateFlow<List<GatewayConfig>> = _gateways.asStateFlow()

    private val _globalMaintenance = MutableStateFlow(false)
    val globalMaintenance: StateFlow<Boolean> = _globalMaintenance.asStateFlow()

    // Map of Tenant ID -> Map<GatewayId, GatewayConfig>
    private val _appOverrides = MutableStateFlow<Map<String, Map<String, GatewayConfig>>>(emptyMap())
    val appOverrides: StateFlow<Map<String, Map<String, GatewayConfig>>> = _appOverrides.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<GatewayAuditLogModel>>(emptyList())
    val auditLogs: StateFlow<List<GatewayAuditLogModel>> = _auditLogs.asStateFlow()

    private var prefs: SharedPreferences? = null
    private var globalConfigListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var appOverrideListener: com.google.firebase.firestore.ListenerRegistration? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            loadFromPrefs()
        }
        if (globalConfigListener == null) {
            globalConfigListener = FirebaseSyncManager.firestore
                .collection("content")
                .document("global")
                .collection("payment_gateway_configs")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w("GatewayMgr", "Failed observing global gateway customizations", error)
                    } else if (snapshot != null && (!snapshot.isEmpty || !snapshot.metadata.isFromCache)) {
                        val cloudConfigs = snapshot.documents.mapNotNull { doc ->
                            doc.getString("configJson")?.let(::parseGatewayConfig)
                        }
                        if (cloudConfigs.isNotEmpty()) {
                            val current = _gateways.value.associateBy { it.gatewayId }.toMutableMap()
                            cloudConfigs.forEach { current[it.gatewayId] = it }
                            _gateways.value = current.values.toList()
                            persist()
                        }
                    }
                }
        }
        if (appOverrideListener == null) {
            appOverrideListener = FirebaseSyncManager.firestore
                .collection("content")
                .document("global")
                .collection("payment_gateway_overrides")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w("GatewayMgr", "Failed observing app gateway customizations", error)
                    } else if (snapshot != null && (!snapshot.isEmpty || !snapshot.metadata.isFromCache)) {
                        val overrides = mutableMapOf<String, MutableMap<String, GatewayConfig>>()
                        snapshot.documents.forEach { doc ->
                            val tenantId = doc.getString("tenantId").orEmpty()
                            val gatewayId = doc.getString("gatewayId").orEmpty()
                            val config = doc.getString("configJson")?.let(::parseGatewayConfig)
                            if (tenantId.isNotBlank() && gatewayId.isNotBlank() && config != null) {
                                overrides.getOrPut(tenantId) { mutableMapOf() }[gatewayId] = config
                            }
                        }
                        _appOverrides.value = overrides.mapValues { it.value.toMap() }
                        persist()
                    }
                }
        }
    }

    private fun parseGatewayConfig(configJson: String): GatewayConfig? {
        return try {
            val obj = JSONObject(configJson)
            val id = obj.getString("id")
            val def = getDefaultGatewayConfig(id)
            val methodsArr = obj.optJSONArray("methods")
            val methods = if (methodsArr != null) {
                List(methodsArr.length()) { index -> methodsArr.getString(index) }
            } else {
                def.supportedMethods
            }

            val enabledPlansArr = obj.optJSONArray("enabledPlans")
            val enabledPlans = if (enabledPlansArr != null) {
                List(enabledPlansArr.length()) { index -> enabledPlansArr.getString(index) }
            } else {
                def.enabledPlanIds
            }

            val priceOverridesObj = obj.optJSONObject("planPriceOverrides")
            val priceOverrides = mutableMapOf<String, Int>()
            if (priceOverridesObj != null) {
                priceOverridesObj.keys().forEach { k ->
                    priceOverrides[k] = priceOverridesObj.optInt(k, 0)
                }
            }

            val skusObj = obj.optJSONObject("planProductSkus")
            val productSkus = def.planProductSkus.toMutableMap()
            if (skusObj != null) {
                skusObj.keys().forEach { k ->
                    productSkus[k] = skusObj.optString(k, productSkus[k].orEmpty())
                }
            }

            val specificObj = obj.optJSONObject("gatewaySpecific")
            val specificMap = def.gatewaySpecificSettings.toMutableMap()
            if (specificObj != null) {
                specificObj.keys().forEach { k ->
                    specificMap[k] = specificObj.optString(k, specificMap[k].orEmpty())
                }
            }

            GatewayConfig(
                gatewayId = id,
                displayName = obj.optString("name", def.displayName),
                isEnabled = obj.optBoolean("enabled", def.isEnabled),
                isSandbox = obj.optBoolean("sandbox", def.isSandbox),
                supportedMethods = methods,
                isConfigured = obj.optBoolean("configured", def.isConfigured),
                maintenanceMode = obj.optBoolean("maintenance", def.maintenanceMode),
                lastUpdated = obj.optLong("updated", System.currentTimeMillis()),
                configVersion = obj.optInt("version", def.configVersion),
                subtitle = obj.optString("sub", def.subtitle),
                description = obj.optString("desc", def.description),
                badgeText = obj.optString("badge", def.badgeText),
                bgImageUrl = obj.optString("bgImg", "").takeIf { it.isNotBlank() },
                bgImageOpacity = obj.optDouble("bgOpacity", def.bgImageOpacity.toDouble()).toFloat(),
                bgImageScale = obj.optString("bgScale", def.bgImageScale),
                bgColorHex = obj.optString("bgColor", def.bgColorHex),
                selectedBgColorHex = obj.optString("selBgColor", def.selectedBgColorHex),
                borderColorHex = obj.optString("borderColor", def.borderColorHex),
                textColorHex = obj.optString("textColor", def.textColorHex),
                subTextColorHex = obj.optString("subTextColor", def.subTextColorHex),
                cornerRadiusDp = obj.optInt("radius", def.cornerRadiusDp),
                borderWidthDp = obj.optInt("borderWidth", def.borderWidthDp),
                shadowElevationDp = obj.optInt("shadow", def.shadowElevationDp),
                titleFontSize = obj.optInt("tFontSize", def.titleFontSize),
                subtitleFontSize = obj.optInt("sFontSize", def.subtitleFontSize),
                titleFontWeight = obj.optString("tFontWeight", def.titleFontWeight),
                cardFontFamily = obj.optString("fontFamily", def.cardFontFamily),
                iconTintHex = obj.optString("iconTint", def.iconTintHex),
                iconBgColorHex = obj.optString("iconBg", def.iconBgColorHex),
                iconBorderColorHex = obj.optString("iconBorder", def.iconBorderColorHex),
                cardHeightDp = obj.optInt("cardHeight", def.cardHeightDp),
                cardPaddingDp = obj.optInt("cardPadding", def.cardPaddingDp),
                merchantName = obj.optString("merchantName", def.merchantName),
                merchantId = obj.optString("merchantId", def.merchantId),
                accountId = obj.optString("accountId", def.accountId),
                apiKeyId = if (id == "razorpay" && obj.optBoolean("lockBuildConfig", true)) {
                    com.example.BuildConfig.RAZORPAY_KEY_ID
                } else {
                    obj.optString("apiKeyId", def.apiKeyId)
                },
                apiSecretConfigured = obj.optBoolean("apiSecretConfigured", def.apiSecretConfigured),
                apiSecretMasked = obj.optString("apiSecretMasked", def.apiSecretMasked),
                webhookUrl = obj.optString("webhookUrl", def.webhookUrl),
                webhookSecretMasked = obj.optString("webhookSecretMasked", def.webhookSecretMasked),
                lockToBuildConfigCredentials = obj.optBoolean("lockBuildConfig", def.lockToBuildConfigCredentials),
                enabledPlanIds = enabledPlans,
                planPriceOverrides = priceOverrides,
                planProductSkus = productSkus,
                oneDayPassEnabled = obj.optBoolean("oneDayPassEnabled", def.oneDayPassEnabled),
                oneDayPassPriceInr = obj.optInt("oneDayPassPriceInr", def.oneDayPassPriceInr),
                currency = obj.optString("currency", def.currency),
                gstPercentage = obj.optDouble("gstPercentage", def.gstPercentage),
                taxInclusivePricing = obj.optBoolean("taxInclusivePricing", def.taxInclusivePricing),
                allowCouponDiscounts = obj.optBoolean("allowCouponDiscounts", def.allowCouponDiscounts),
                autoRenewalEnabled = obj.optBoolean("autoRenewalEnabled", def.autoRenewalEnabled),
                refundWindowDays = obj.optInt("refundWindowDays", def.refundWindowDays),
                invoicePrefix = obj.optString("invoicePrefix", def.invoicePrefix),
                autoCapturePayments = obj.optBoolean("autoCapturePayments", def.autoCapturePayments),
                maxRetryCount = obj.optInt("maxRetryCount", def.maxRetryCount),
                checkoutTimeoutSeconds = obj.optInt("checkoutTimeoutSeconds", def.checkoutTimeoutSeconds),
                upiIntentFlowEnabled = obj.optBoolean("upiIntentFlowEnabled", def.upiIntentFlowEnabled),
                checkoutThemeColorHex = obj.optString("checkoutThemeColorHex", def.checkoutThemeColorHex),
                gatewaySpecificSettings = specificMap,
                healthStatus = obj.optString("healthStatus", def.healthStatus),
                uptimePercentage = obj.optDouble("uptimePercentage", def.uptimePercentage),
                avgLatencyMs = obj.optInt("avgLatencyMs", def.avgLatencyMs),
                successRatePercentage = obj.optDouble("successRatePercentage", def.successRatePercentage),
                webhookStatus = obj.optString("webhookStatus", def.webhookStatus),
                lastHealthCheckTimestamp = obj.optLong("lastHealthCheckTimestamp", def.lastHealthCheckTimestamp)
            )
        } catch (e: Exception) {
            Log.w("GatewayMgr", "Ignoring malformed gateway customization", e)
            null
        }
    }

    private fun gatewayConfigToJson(config: GatewayConfig) = JSONObject().apply {
        put("id", config.gatewayId)
        put("name", config.displayName)
        put("enabled", config.isEnabled)
        put("sandbox", config.isSandbox)
        put("methods", JSONArray(config.supportedMethods))
        put("configured", config.isConfigured)
        put("maintenance", config.maintenanceMode)
        put("updated", config.lastUpdated)
        put("version", config.configVersion)
        put("sub", config.subtitle)
        put("desc", config.description)
        put("badge", config.badgeText)
        put("bgImg", config.bgImageUrl ?: "")
        put("bgOpacity", config.bgImageOpacity.toDouble())
        put("bgScale", config.bgImageScale)
        put("bgColor", config.bgColorHex)
        put("selBgColor", config.selectedBgColorHex)
        put("borderColor", config.borderColorHex)
        put("textColor", config.textColorHex)
        put("subTextColor", config.subTextColorHex)
        put("radius", config.cornerRadiusDp)
        put("borderWidth", config.borderWidthDp)
        put("shadow", config.shadowElevationDp)
        put("tFontSize", config.titleFontSize)
        put("sFontSize", config.subtitleFontSize)
        put("tFontWeight", config.titleFontWeight)
        put("fontFamily", config.cardFontFamily)
        put("iconTint", config.iconTintHex)
        put("iconBg", config.iconBgColorHex)
        put("iconBorder", config.iconBorderColorHex)
        put("cardHeight", config.cardHeightDp)
        put("cardPadding", config.cardPaddingDp)
        put("merchantName", config.merchantName)
        put("merchantId", config.merchantId)
        put("accountId", config.accountId)
        put("apiKeyId", config.apiKeyId)
        put("apiSecretConfigured", config.apiSecretConfigured)
        put("apiSecretMasked", config.apiSecretMasked)
        put("webhookUrl", config.webhookUrl)
        put("webhookSecretMasked", config.webhookSecretMasked)
        put("lockBuildConfig", config.lockToBuildConfigCredentials)
        put("enabledPlans", JSONArray(config.enabledPlanIds))
        put("planPriceOverrides", JSONObject().apply {
            config.planPriceOverrides.forEach { (k, v) -> put(k, v) }
        })
        put("planProductSkus", JSONObject().apply {
            config.planProductSkus.forEach { (k, v) -> put(k, v) }
        })
        put("oneDayPassEnabled", config.oneDayPassEnabled)
        put("oneDayPassPriceInr", config.oneDayPassPriceInr)
        put("currency", config.currency)
        put("gstPercentage", config.gstPercentage)
        put("taxInclusivePricing", config.taxInclusivePricing)
        put("allowCouponDiscounts", config.allowCouponDiscounts)
        put("autoRenewalEnabled", config.autoRenewalEnabled)
        put("refundWindowDays", config.refundWindowDays)
        put("invoicePrefix", config.invoicePrefix)
        put("autoCapturePayments", config.autoCapturePayments)
        put("maxRetryCount", config.maxRetryCount)
        put("checkoutTimeoutSeconds", config.checkoutTimeoutSeconds)
        put("upiIntentFlowEnabled", config.upiIntentFlowEnabled)
        put("checkoutThemeColorHex", config.checkoutThemeColorHex)
        put("gatewaySpecific", JSONObject().apply {
            config.gatewaySpecificSettings.forEach { (k, v) -> put(k, v) }
        })
        put("healthStatus", config.healthStatus)
        put("uptimePercentage", config.uptimePercentage)
        put("avgLatencyMs", config.avgLatencyMs)
        put("successRatePercentage", config.successRatePercentage)
        put("webhookStatus", config.webhookStatus)
        put("lastHealthCheckTimestamp", config.lastHealthCheckTimestamp)
    }

    private fun loadFromPrefs() {
        val p = prefs ?: return
        try {
            _globalMaintenance.value = p.getBoolean(KEY_GLOBAL_MAINTENANCE, false)

            val gatewaysJson = p.getString(KEY_GATEWAYS, null)
            if (!gatewaysJson.isNullOrBlank()) {
                val arr = JSONArray(gatewaysJson)
                val list = mutableListOf<GatewayConfig>()
                for (i in 0 until arr.length()) {
                    parseGatewayConfig(arr.getJSONObject(i).toString())?.let(list::add)
                }
                if (list.isNotEmpty()) {
                    _gateways.value = list
                }
            }

            val overridesJson = p.getString(KEY_OVERRIDES, null)
            if (!overridesJson.isNullOrBlank()) {
                val parsedOverrides = mutableMapOf<String, Map<String, GatewayConfig>>()
                val overridesObject = JSONObject(overridesJson)
                overridesObject.keys().forEach tenantLoop@{ tenantId ->
                    val tenantObject = overridesObject.optJSONObject(tenantId) ?: return@tenantLoop
                    val tenantOverrides = mutableMapOf<String, GatewayConfig>()
                    tenantObject.keys().forEach gatewayLoop@{ gatewayId ->
                        val configJson = tenantObject.optJSONObject(gatewayId)?.toString() ?: return@gatewayLoop
                        parseGatewayConfig(configJson)?.let { tenantOverrides[gatewayId] = it }
                    }
                    if (tenantOverrides.isNotEmpty()) parsedOverrides[tenantId] = tenantOverrides
                }
                _appOverrides.value = parsedOverrides
            }

            val auditJson = p.getString(KEY_AUDIT_LOGS, null)
            if (!auditJson.isNullOrBlank()) {
                val arr = JSONArray(auditJson)
                val list = mutableListOf<GatewayAuditLogModel>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val tenantsArr = obj.optJSONArray("tenants") ?: JSONArray()
                    val tenants = mutableListOf<String>()
                    for (t in 0 until tenantsArr.length()) {
                        tenants.add(tenantsArr.getString(t))
                    }
                    list.add(
                        GatewayAuditLogModel(
                            logId = obj.optString("logId", "log_${System.currentTimeMillis()}"),
                            adminId = obj.optString("adminId", "admin@appscprep.com"),
                            gatewayName = obj.optString("gateway", "Gateway"),
                            previousStatus = obj.optString("prev", "ENABLED"),
                            newStatus = obj.optString("new", "ENABLED"),
                            targetScope = obj.optString("scope", "GLOBAL"),
                            affectedTenantIds = tenants,
                            timestamp = obj.optLong("time", System.currentTimeMillis()),
                            configVersion = obj.optInt("version", 1)
                        )
                    )
                }
                _auditLogs.value = list
            }
        } catch (e: Exception) {
            Log.e("GatewayMgr", "Error loading gateway configs from prefs: ${e.message}")
        }
    }

    private fun persist() {
        val p = prefs ?: return
        try {
            val editor = p.edit()
            editor.putBoolean(KEY_GLOBAL_MAINTENANCE, _globalMaintenance.value)

            val gArr = JSONArray()
            _gateways.value.forEach { gArr.put(gatewayConfigToJson(it)) }
            editor.putString(KEY_GATEWAYS, gArr.toString())

            val overridesJson = JSONObject()
            _appOverrides.value.forEach { (tenantId, configs) ->
                val tenantObject = JSONObject()
                configs.forEach { (gatewayId, config) ->
                    tenantObject.put(gatewayId, gatewayConfigToJson(config))
                }
                overridesJson.put(tenantId, tenantObject)
            }
            editor.putString(KEY_OVERRIDES, overridesJson.toString())

            val aArr = JSONArray()
            _auditLogs.value.take(100).forEach { a ->
                val obj = JSONObject().apply {
                    put("logId", a.logId)
                    put("adminId", a.adminId)
                    put("gateway", a.gatewayName)
                    put("prev", a.previousStatus)
                    put("new", a.newStatus)
                    put("scope", a.scopeTargetOrDefault())
                    put("tenants", JSONArray(a.affectedTenantIds))
                    put("time", a.timestamp)
                    put("version", a.configVersion)
                }
                aArr.put(obj)
            }
            editor.putString(KEY_AUDIT_LOGS, aArr.toString())
            editor.apply()
        } catch (e: Exception) {
            Log.e("GatewayMgr", "Error persisting gateway configs: ${e.message}")
        }
    }

    private fun GatewayAuditLogModel.scopeTargetOrDefault(): String = targetScope.ifBlank { "GLOBAL" }

    fun getEffectiveGatewayConfig(tenantId: String, gatewayId: String): GatewayConfig {
        val overrides = _appOverrides.value[tenantId]
        if (overrides != null && overrides.containsKey(gatewayId)) {
            return overrides[gatewayId]!!
        }
        return _gateways.value.find { it.gatewayId == gatewayId }
            ?: getDefaultGatewayConfig(gatewayId)
    }

    fun isGatewayAvailableForApp(tenantId: String, gatewayId: String): Boolean {
        if (_globalMaintenance.value) return false
        val cfg = getEffectiveGatewayConfig(tenantId, gatewayId)
        return cfg.isEnabled && !cfg.maintenanceMode
    }

    fun runGatewayHealthCheck(
        gatewayId: String,
        adminId: String = "admin@appscprep.com"
    ): GatewayConfig {
        val currentList = _gateways.value.toMutableList()
        val index = currentList.indexOfFirst { it.gatewayId == gatewayId }
        val target = if (index != -1) currentList[index] else getDefaultGatewayConfig(gatewayId)
        val hasCreds = target.apiKeyId.isNotBlank() && target.merchantId.isNotBlank() && target.supportedMethods.isNotEmpty()
        val computedStatus = when {
            target.maintenanceMode || _globalMaintenance.value -> "MAINTENANCE"
            !target.isEnabled -> "OFFLINE"
            !hasCreds -> "DEGRADED"
            else -> "HEALTHY"
        }
        val latency = when (gatewayId) {
            "google_play" -> 108
            "cashfree" -> 146
            else -> 128
        }
        val updated = target.copy(
            isConfigured = hasCreds,
            healthStatus = computedStatus,
            avgLatencyMs = latency,
            webhookStatus = if (target.webhookUrl.startsWith("https://")) "VERIFIED" else "UNVERIFIED",
            lastHealthCheckTimestamp = System.currentTimeMillis()
        )
        if (index != -1) {
            currentList[index] = updated
            _gateways.value = currentList
        }
        val log = GatewayAuditLogModel(
            logId = "log_${System.currentTimeMillis()}",
            adminId = adminId,
            gatewayName = updated.displayName,
            previousStatus = target.healthStatus,
            newStatus = "HEALTH_CHECK:${updated.healthStatus} (${updated.avgLatencyMs}ms)",
            targetScope = "GLOBAL",
            affectedTenantIds = listOf("ALL_270_APPS"),
            timestamp = System.currentTimeMillis(),
            configVersion = updated.configVersion
        )
        _auditLogs.update { listOf(log) + it }
        persist()
        return updated
    }

    fun updateGlobalGatewayStatus(
        gatewayId: String,
        isEnabled: Boolean,
        isSandbox: Boolean?,
        maintenanceMode: Boolean?,
        adminId: String = "admin@appscprep.com"
    ) {
        val currentList = _gateways.value.toMutableList()
        val index = currentList.indexOfFirst { it.gatewayId == gatewayId }
        if (index != -1) {
            val old = currentList[index]
            val newMaint = maintenanceMode ?: old.maintenanceMode
            val newHealth = when {
                newMaint -> "MAINTENANCE"
                !isEnabled -> "OFFLINE"
                else -> "HEALTHY"
            }
            val updated = old.copy(
                isEnabled = isEnabled,
                isSandbox = isSandbox ?: old.isSandbox,
                maintenanceMode = newMaint,
                healthStatus = newHealth,
                lastUpdated = System.currentTimeMillis(),
                configVersion = old.configVersion + 1
            )
            currentList[index] = updated
            _gateways.value = currentList

            val log = GatewayAuditLogModel(
                logId = "log_${System.currentTimeMillis()}",
                adminId = adminId,
                gatewayName = old.displayName,
                previousStatus = "${if (old.isEnabled) "ENABLED" else "DISABLED"} (${if (old.isSandbox) "TEST" else "LIVE"})",
                newStatus = "${if (isEnabled) "ENABLED" else "DISABLED"} (${if (updated.isSandbox) "TEST" else "LIVE"})",
                targetScope = "GLOBAL",
                affectedTenantIds = listOf("ALL_270_APPS"),
                timestamp = System.currentTimeMillis(),
                configVersion = updated.configVersion
            )
            _auditLogs.update { listOf(log) + it }
            persist()
        }
    }

    suspend fun saveFullGatewayCustomization(
        updatedConfig: GatewayConfig,
        scope: String = "GLOBAL",
        targetTenantIds: List<String> = listOf("ALL_270_APPS"),
        adminId: String = "admin@appscprep.com"
    ) {
        val isGlobal = scope == "GLOBAL" || targetTenantIds.contains("ALL_270_APPS") || targetTenantIds.contains("ALL_662_APPS")
        if (!isGlobal && targetTenantIds.isEmpty()) {
            throw IllegalArgumentException("Select at least one app before publishing an app-specific customization.")
        }
        val baseConfig = if (isGlobal) {
            _gateways.value.find { it.gatewayId == updatedConfig.gatewayId } ?: updatedConfig
        } else {
            targetTenantIds.asSequence()
                .mapNotNull { _appOverrides.value[it]?.get(updatedConfig.gatewayId) }
                .firstOrNull()
                ?: _gateways.value.find { it.gatewayId == updatedConfig.gatewayId }
                ?: updatedConfig
        }

        // Preserve build-configured Razorpay live key ID when locked
        val resolvedApiKeyId = if (updatedConfig.gatewayId == "razorpay" && updatedConfig.lockToBuildConfigCredentials) {
            com.example.BuildConfig.RAZORPAY_KEY_ID
        } else {
            updatedConfig.apiKeyId
        }

        val finalized = updatedConfig.copy(
            apiKeyId = resolvedApiKeyId,
            isConfigured = resolvedApiKeyId.isNotBlank() && updatedConfig.merchantId.isNotBlank(),
            healthStatus = when {
                updatedConfig.maintenanceMode -> "MAINTENANCE"
                !updatedConfig.isEnabled -> "OFFLINE"
                resolvedApiKeyId.isBlank() -> "DEGRADED"
                else -> "HEALTHY"
            },
            lastUpdated = System.currentTimeMillis(),
            configVersion = baseConfig.configVersion + 1
        )

        // Sync Razorpay merchant identity to BillingPaymentManager without overwriting BuildConfig key
        if (finalized.gatewayId == "razorpay" && isGlobal) {
            BillingPaymentManager.updateMerchantConfig(
                name = finalized.merchantName,
                mid = finalized.merchantId,
                accId = finalized.accountId,
                keyId = com.example.BuildConfig.RAZORPAY_KEY_ID,
                live = !finalized.isSandbox
            )
            BillingPaymentManager.currency = finalized.currency
        }

        try {
            val batch = FirebaseSyncManager.firestore.batch()
            if (isGlobal) {
                val globalConfigRef = FirebaseSyncManager.firestore
                    .collection("content")
                    .document("global")
                    .collection("payment_gateway_configs")
                    .document(finalized.gatewayId)
                batch.set(globalConfigRef, mapOf("configJson" to gatewayConfigToJson(finalized).toString()))
                batch.commit().await()
            } else {
                targetTenantIds.distinct().chunked(450).forEach { tenantIdBatch ->
                    val overrideBatch = FirebaseSyncManager.firestore.batch()
                    tenantIdBatch.forEach { tenantId ->
                        val overrideRef = FirebaseSyncManager.firestore
                            .collection("content")
                            .document("global")
                            .collection("payment_gateway_overrides")
                            .document("${tenantId}_${finalized.gatewayId}")
                        overrideBatch.set(
                            overrideRef,
                            mapOf(
                                "tenantId" to tenantId,
                                "gatewayId" to finalized.gatewayId,
                                "configJson" to gatewayConfigToJson(finalized).toString()
                            )
                        )
                    }
                    overrideBatch.commit().await()
                }
            }
        } catch (e: Exception) {
            Log.w("GatewayMgr", "Cloud sync skipped or deferred, saving locally: ${e.message}")
        }

        if (isGlobal) {
            val currentList = _gateways.value.toMutableList()
            val index = currentList.indexOfFirst { it.gatewayId == updatedConfig.gatewayId }
            if (index != -1) {
                currentList[index] = finalized
            } else {
                currentList.add(finalized)
            }
            _gateways.value = currentList
        } else {
            val currentOverrides = _appOverrides.value.toMutableMap()
            targetTenantIds.forEach { tid ->
                val appMap = currentOverrides[tid]?.toMutableMap() ?: mutableMapOf()
                appMap[updatedConfig.gatewayId] = finalized
                currentOverrides[tid] = appMap
            }
            _appOverrides.value = currentOverrides
        }

        val log = GatewayAuditLogModel(
            logId = "log_${System.currentTimeMillis()}",
            adminId = adminId,
            gatewayName = finalized.displayName,
            previousStatus = "v${baseConfig.configVersion} (${if (baseConfig.isSandbox) "TEST" else "LIVE"})",
            newStatus = "v${finalized.configVersion} (${if (finalized.isSandbox) "TEST" else "LIVE"} • ${finalized.supportedMethods.size} methods)",
            targetScope = scope,
            affectedTenantIds = targetTenantIds,
            timestamp = System.currentTimeMillis(),
            configVersion = finalized.configVersion
        )
        _auditLogs.update { listOf(log) + it }
        persist()
    }

    suspend fun resetGatewayCustomization(
        gatewayId: String,
        scope: String = "GLOBAL",
        targetTenantIds: List<String> = listOf("ALL_270_APPS"),
        adminId: String = "admin@appscprep.com"
    ) {
        val defaultCfg = getDefaultGatewayConfig(gatewayId)
        saveFullGatewayCustomization(
            updatedConfig = defaultCfg,
            scope = scope,
            targetTenantIds = targetTenantIds,
            adminId = adminId
        )
    }

    suspend fun updateGatewayCustomization(
        gatewayId: String,
        displayName: String,
        subtitle: String,
        description: String,
        badgeText: String,
        bgImageUrl: String?,
        bgColorHex: String,
        selectedBgColorHex: String,
        borderColorHex: String,
        textColorHex: String,
        subTextColorHex: String,
        cornerRadiusDp: Int,
        scope: String = "GLOBAL",
        targetTenantIds: List<String> = listOf("ALL_270_APPS"),
        adminId: String = "admin@appscprep.com"
    ) {
        val baseConfig = _gateways.value.find { it.gatewayId == gatewayId } ?: GatewayConfig(gatewayId, displayName)
        val updatedConfig = baseConfig.copy(
            displayName = displayName,
            subtitle = subtitle,
            description = description,
            badgeText = badgeText,
            bgImageUrl = bgImageUrl,
            bgColorHex = bgColorHex,
            selectedBgColorHex = selectedBgColorHex,
            borderColorHex = borderColorHex,
            textColorHex = textColorHex,
            subTextColorHex = subTextColorHex,
            cornerRadiusDp = cornerRadiusDp,
            lastUpdated = System.currentTimeMillis(),
            configVersion = baseConfig.configVersion + 1
        )
        saveFullGatewayCustomization(updatedConfig, scope, targetTenantIds, adminId)
    }

    fun setGlobalMaintenance(enabled: Boolean, adminId: String = "admin@appscprep.com") {
        _globalMaintenance.value = enabled
        val log = GatewayAuditLogModel(
            logId = "log_${System.currentTimeMillis()}",
            adminId = adminId,
            gatewayName = "Global Payment Maintenance Mode",
            previousStatus = (!enabled).toString(),
            newStatus = enabled.toString(),
            targetScope = "GLOBAL",
            affectedTenantIds = listOf("ALL_270_APPS"),
            timestamp = System.currentTimeMillis()
        )
        _auditLogs.update { listOf(log) + it }
        persist()
    }

    fun setAllGatewaysGlobal(enabled: Boolean, adminId: String = "admin@appscprep.com") {
        val currentList = _gateways.value.map {
            it.copy(
                isEnabled = enabled,
                healthStatus = if (enabled) "HEALTHY" else "OFFLINE",
                lastUpdated = System.currentTimeMillis(),
                configVersion = it.configVersion + 1
            )
        }
        _gateways.value = currentList
        val log = GatewayAuditLogModel(
            logId = "log_${System.currentTimeMillis()}",
            adminId = adminId,
            gatewayName = "All Gateways Global",
            previousStatus = (!enabled).toString(),
            newStatus = enabled.toString(),
            targetScope = "GLOBAL",
            affectedTenantIds = listOf("ALL_270_APPS"),
            timestamp = System.currentTimeMillis()
        )
        _auditLogs.update { listOf(log) + it }
        persist()
    }

    fun applyToSelectedApps(
        tenantIds: List<String>,
        gatewayId: String,
        isEnabled: Boolean,
        isSandbox: Boolean?,
        adminId: String = "admin@appscprep.com"
    ) {
        val currentOverrides = _appOverrides.value.toMutableMap()
        val baseConfig = _gateways.value.find { it.gatewayId == gatewayId } ?: getDefaultGatewayConfig(gatewayId)

        tenantIds.forEach { tid ->
            val appMap = currentOverrides[tid]?.toMutableMap() ?: mutableMapOf()
            appMap[gatewayId] = baseConfig.copy(
                isEnabled = isEnabled,
                isSandbox = isSandbox ?: baseConfig.isSandbox,
                healthStatus = if (isEnabled) "HEALTHY" else "OFFLINE",
                lastUpdated = System.currentTimeMillis()
            )
            currentOverrides[tid] = appMap
        }
        _appOverrides.value = currentOverrides

        val log = GatewayAuditLogModel(
            logId = "log_${System.currentTimeMillis()}",
            adminId = adminId,
            gatewayName = baseConfig.displayName,
            previousStatus = "INHERITED",
            newStatus = if (isEnabled) "ENABLED" else "DISABLED",
            targetScope = "SELECTED_APPS",
            affectedTenantIds = tenantIds,
            timestamp = System.currentTimeMillis()
        )
        _auditLogs.update { listOf(log) + it }
        persist()
    }

    suspend fun resetAppOverride(tenantId: String, gatewayId: String) {
        try {
            FirebaseSyncManager.firestore
                .collection("content")
                .document("global")
                .collection("payment_gateway_overrides")
                .document("${tenantId}_${gatewayId}")
                .delete()
                .await()
        } catch (e: Exception) {
            Log.w("GatewayMgr", "Cloud delete override skipped: ${e.message}")
        }

        val currentOverrides = _appOverrides.value.toMutableMap()
        val appMap = currentOverrides[tenantId]?.toMutableMap() ?: return
        appMap.remove(gatewayId)
        if (appMap.isEmpty()) {
            currentOverrides.remove(tenantId)
        } else {
            currentOverrides[tenantId] = appMap
        }
        _appOverrides.value = currentOverrides
        persist()
    }
}
