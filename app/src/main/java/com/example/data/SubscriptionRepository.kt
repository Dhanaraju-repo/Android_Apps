package com.example.data

import android.content.Context
import com.example.model.PlanStatus
import com.example.model.SubscriptionBackgroundModel
import com.example.model.SubscriptionPlan
import com.example.model.SubscriptionQuoteModel
import com.example.util.FirebaseSyncManager
import com.example.util.GatewayConfig
import com.example.util.PaymentGatewayManagementManager
import com.example.util.TenantAuthManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

data class SubscriptionAuditIssue(
    val type: String,
    val entityId: String,
    val appId: String,
    val message: String,
    val repairedAutomatically: Boolean = false
)

data class SubscriptionAuditReport(
    val totalPlansScanned: Int,
    val totalTransactionsScanned: Int,
    val repairedCount: Int,
    val preservedActiveSubscriptions: Int,
    val issues: List<SubscriptionAuditIssue>
)

object SubscriptionRepository {
    private const val PREFS_NAME = "subscription_authoritative_prefs"
    private const val KEY_PLANS_JSON = "authoritative_plans_json"
    private const val KEY_ONE_DAY_PASS_PRICES_JSON = "one_day_pass_prices_json"
    private const val PRICING_CATALOG_ASSET = "subscription_pricing_catalog.json"
    private val gson = Gson()

    private data class CompactPlanPricing(
        val priceInr: Int,
        val listPriceInr: Int,
        val billingPeriod: String,
        val status: String
    )

    private data class CompactAppPricing(
        val tier: String,
        val plans: Map<String, CompactPlanPricing>
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var pricingCatalogByApp: Map<String, CompactAppPricing> = emptyMap()

    private fun defaultAuthoritativePlans(): List<SubscriptionPlan> = listOf(
        SubscriptionPlan(
            id = "1_month",
            name = "1 Month",
            subtitle = "Starter Pass",
            price = 299,
            originalPrice = 299,
            effectiveMonthly = "₹299 / month",
            discountText = "",
            iconEmoji = "⚡",
            features = listOf(
                "All Subjects Unlocked",
                "Topic-wise MCQs",
                "Offline Downloads & Reading",
                "Basic Performance Analytics"
            ),
            durationDays = 30,
            currency = "INR",
            currencySymbol = "₹",
            displayOrder = 1,
            buttonColorHex = "#7C3AED",
            cardBgColorHex = "#F3E8FF",
            borderColorHex = "#7C3AED",
            targetAppIds = listOf("ALL")
        ),
        SubscriptionPlan(
            id = "3_months",
            name = "3 Months",
            subtitle = "Booster Plan",
            price = 799,
            originalPrice = 897,
            effectiveMonthly = "₹266 / month",
            discountText = "11% OFF",
            iconEmoji = "🚀",
            features = listOf(
                "Everything in Starter",
                "Full Length Mock Tests",
                "Offline Downloads & Reading",
                "Speed & Accuracy Tracker"
            ),
            durationDays = 90,
            currency = "INR",
            currencySymbol = "₹",
            displayOrder = 2,
            buttonColorHex = "#EA580C",
            cardBgColorHex = "#FFF1E6",
            borderColorHex = "#EA580C",
            targetAppIds = listOf("ALL")
        ),
        SubscriptionPlan(
            id = "6_months",
            name = "6 Months",
            subtitle = "Achiever Plan",
            price = 1499,
            originalPrice = 1794,
            effectiveMonthly = "₹250 / month",
            discountText = "16% OFF",
            iconEmoji = "🎯",
            features = listOf(
                "All Subjects Unlocked",
                "5000+ Topic MCQs",
                "Offline Downloads & Reading",
                "Daily Practice Sets & Rank Board"
            ),
            durationDays = 180,
            currency = "INR",
            currencySymbol = "₹",
            displayOrder = 3,
            buttonColorHex = "#059669",
            cardBgColorHex = "#ECFDF5",
            borderColorHex = "#059669",
            targetAppIds = listOf("ALL")
        ),
        SubscriptionPlan(
            id = "12_months",
            name = "12 Months",
            subtitle = "Complete Mastery",
            price = 2499,
            originalPrice = 3588,
            effectiveMonthly = "₹208 / month",
            discountText = "30% OFF",
            iconEmoji = "👑",
            features = listOf(
                "Everything in Achiever",
                "Full Length Mock Tests",
                "Offline Downloads & Reading",
                "Monthly PDF Bundles",
                "Unlimited Re-attempts"
            ),
            durationDays = 365,
            currency = "INR",
            currencySymbol = "₹",
            isBestValue = true,
            displayOrder = 4,
            buttonColorHex = "#D97706",
            cardBgColorHex = "#FFFBEB",
            borderColorHex = "#D97706",
            targetAppIds = listOf("ALL")
        ),
        // Authoritative Google Play Console plans for APPSC Group 2 (preserved + proposed 12M)
        SubscriptionPlan(
            id = "1_month",
            name = "1 Month",
            subtitle = "Starter Pass",
            price = 299,
            originalPrice = 299,
            effectiveMonthly = "₹299 / month",
            discountText = "",
            iconEmoji = "⚡",
            features = listOf(
                "All Subjects Unlocked",
                "Topic-wise MCQs",
                "Offline Downloads & Reading",
                "Basic Performance Analytics"
            ),
            durationDays = 30,
            currency = "INR",
            currencySymbol = "₹",
            pricingTier = "Tier 2",
            billingPeriod = "P1M",
            planType = "PREPAID",
            autoRenewal = false,
            allowPrepaidExtension = false,
            mustRepurchaseAfterExpiry = true,
            countryAvailability = "IN",
            configurationStatus = "CONFIGURED",
            productIdReference = "appsc_g2_sub_1m",
            basePlanIdReference = "monthly-plan",
            displayOrder = 1,
            buttonColorHex = "#7C3AED",
            cardBgColorHex = "#F3E8FF",
            borderColorHex = "#7C3AED",
            targetAppIds = listOf("andhra-pradesh-appsc-group-2")
        ),
        SubscriptionPlan(
            id = "3_months",
            name = "3 Months",
            subtitle = "Booster Plan",
            price = 799,
            originalPrice = 897,
            effectiveMonthly = "₹266 / month",
            discountText = "11% OFF",
            iconEmoji = "🚀",
            features = listOf(
                "Everything in Starter",
                "Full Length Mock Tests",
                "Offline Downloads & Reading",
                "Speed & Accuracy Tracker"
            ),
            durationDays = 90,
            currency = "INR",
            currencySymbol = "₹",
            pricingTier = "Tier 2",
            billingPeriod = "P3M",
            planType = "PREPAID",
            autoRenewal = false,
            allowPrepaidExtension = false,
            mustRepurchaseAfterExpiry = true,
            countryAvailability = "IN",
            configurationStatus = "CONFIGURED",
            productIdReference = "appsc_g2_sub_3m",
            basePlanIdReference = "quarterly-plan",
            displayOrder = 2,
            buttonColorHex = "#EA580C",
            cardBgColorHex = "#FFF1E6",
            borderColorHex = "#EA580C",
            targetAppIds = listOf("andhra-pradesh-appsc-group-2")
        ),
        SubscriptionPlan(
            id = "6_months",
            name = "6 Months",
            subtitle = "Achiever Plan",
            price = 1499,
            originalPrice = 1794,
            effectiveMonthly = "₹250 / month",
            discountText = "16% OFF",
            iconEmoji = "🎯",
            features = listOf(
                "All Subjects Unlocked",
                "5000+ Topic MCQs",
                "Offline Downloads & Reading",
                "Daily Practice Sets & Rank Board"
            ),
            durationDays = 180,
            currency = "INR",
            currencySymbol = "₹",
            pricingTier = "Tier 2",
            billingPeriod = "P6M",
            planType = "PREPAID",
            autoRenewal = false,
            allowPrepaidExtension = false,
            mustRepurchaseAfterExpiry = true,
            countryAvailability = "IN",
            configurationStatus = "CONFIGURED",
            productIdReference = "appsc_g2_sub_6m",
            basePlanIdReference = "half-yearly-plan",
            displayOrder = 3,
            buttonColorHex = "#059669",
            cardBgColorHex = "#ECFDF5",
            borderColorHex = "#059669",
            targetAppIds = listOf("andhra-pradesh-appsc-group-2")
        ),
        SubscriptionPlan(
            id = "12_months",
            name = "12 Months",
            subtitle = "Complete Mastery",
            price = 2499,
            originalPrice = 3588,
            effectiveMonthly = "₹208 / month",
            discountText = "30% OFF",
            iconEmoji = "👑",
            features = listOf(
                "Everything in Achiever",
                "Full Length Mock Tests",
                "Offline Downloads & Reading",
                "Monthly PDF Bundles",
                "Unlimited Re-attempts"
            ),
            durationDays = 365,
            currency = "INR",
            currencySymbol = "₹",
            pricingTier = "Tier 2",
            billingPeriod = "P1Y",
            planType = "PREPAID",
            autoRenewal = false,
            allowPrepaidExtension = false,
            mustRepurchaseAfterExpiry = true,
            countryAvailability = "IN",
            configurationStatus = "CONFIGURED",
            productIdReference = "appsc_g2_sub_12m",
            basePlanIdReference = "appsc-g2-annual-plan",
            isConsoleVerified = false,
            isBestValue = true,
            displayOrder = 4,
            buttonColorHex = "#D97706",
            cardBgColorHex = "#FFFBEB",
            borderColorHex = "#D97706",
            targetAppIds = listOf("andhra-pradesh-appsc-group-2")
        )
    )

    private val _plans = MutableStateFlow(defaultAuthoritativePlans())
    val plans: StateFlow<List<SubscriptionPlan>> = _plans.asStateFlow()

    /**
     * Authoritative per-app remote Firestore snapshots keyed strictly by normalized immutable `appId`.
     * Never stores `"ALL"` templates and never mixes plans across apps.
     */
    private val _remotePlansByApp = MutableStateFlow<Map<String, List<SubscriptionPlan>>>(emptyMap())
    val remotePlansByApp: StateFlow<Map<String, List<SubscriptionPlan>>> = _remotePlansByApp.asStateFlow()

    private val _oneDayPassPriceByApp = MutableStateFlow<Map<String, Int>>(emptyMap())
    val oneDayPassPriceByApp: StateFlow<Map<String, Int>> = _oneDayPassPriceByApp.asStateFlow()

    private val _backgrounds = MutableStateFlow(
        listOf(
            SubscriptionBackgroundModel(
                id = "bg-default",
                imageUrl = "https://images.unsplash.com/photo-1517842645767-c639042777db?auto=format&fit=crop&w=1200&q=80",
                title = "Default Professional",
                subtitle = "Classic learning background",
                mappedAppIds = listOf("ALL"),
                isEnabled = true,
                order = 0
            )
        )
    )
    val backgrounds: StateFlow<List<SubscriptionBackgroundModel>> = _backgrounds.asStateFlow()

    private val _quotes = MutableStateFlow(
        listOf(
            SubscriptionQuoteModel(
                id = "default-quote",
                quote = "One Step for Yourself! One More Step for Your Family! One Giant Leap for Your State!",
                mappedAppIds = listOf("ALL"),
                isEnabled = true
            )
        )
    )
    val quotes: StateFlow<List<SubscriptionQuoteModel>> = _quotes.asStateFlow()

    init {
        runCatching { SampleData.syncAuthoritativePlansSnapshot(_plans.value) }
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        loadPricingCatalogFromAsset(appCtx)
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawPlans = prefs.getString(KEY_PLANS_JSON, null)
        if (!rawPlans.isNullOrBlank()) {
            runCatching {
                val type = object : TypeToken<List<SubscriptionPlan>>() {}.type
                val decoded: List<SubscriptionPlan> = gson.fromJson(rawPlans, type) ?: emptyList()
                if (decoded.isNotEmpty()) {
                    _plans.value = deduplicateAndNormalizePlans(decoded)
                }
            }
        }
        val rawOneDay = prefs.getString(KEY_ONE_DAY_PASS_PRICES_JSON, null)
        if (!rawOneDay.isNullOrBlank()) {
            runCatching {
                val type = object : TypeToken<Map<String, Int>>() {}.type
                val decoded: Map<String, Int> = gson.fromJson(rawOneDay, type) ?: emptyMap()
                if (decoded.isNotEmpty()) {
                    _oneDayPassPriceByApp.value = decoded
                }
            }
        }
        auditAndMigrateAuthoritativeData()
    }

    private fun loadPricingCatalogFromAsset(context: Context) {
        runCatching {
            val raw = context.assets.open(PRICING_CATALOG_ASSET).bufferedReader().use { it.readText() }
            val root = org.json.JSONObject(raw)
            val appsJson = root.optJSONObject("apps") ?: return
            val parsed = linkedMapOf<String, CompactAppPricing>()
            val appKeys = appsJson.keys()
            while (appKeys.hasNext()) {
                val appId = appKeys.next()
                val appObj = appsJson.optJSONObject(appId) ?: continue
                val tier = appObj.optString("tier").trim()
                val plansJson = appObj.optJSONObject("plans") ?: continue
                val planMap = linkedMapOf<String, CompactPlanPricing>()
                val planKeys = plansJson.keys()
                while (planKeys.hasNext()) {
                    val planId = planKeys.next()
                    val planObj = plansJson.optJSONObject(planId) ?: continue
                    val price = planObj.optInt("p", 0)
                    if (price > 0) {
                        planMap[planId] = CompactPlanPricing(
                            priceInr = price,
                            listPriceInr = planObj.optInt("lp", price).coerceAtLeast(price),
                            billingPeriod = planObj.optString("bp").trim(),
                            status = planObj.optString("st", "NOT_CONFIGURED").trim()
                        )
                    }
                }
                if (planMap.isNotEmpty()) {
                    parsed[appId] = CompactAppPricing(tier = tier, plans = planMap)
                }
            }
            if (parsed.isNotEmpty()) {
                pricingCatalogByApp = parsed
            }
        }
    }

    fun getPricingTierForApp(appId: String): String =
        pricingCatalogByApp[normalizeAppIdOrAll(appId)]?.tier.orEmpty()

    fun resetToAuthoritativeDefaultsForTesting() {
        _plans.value = defaultAuthoritativePlans()
        _remotePlansByApp.value = emptyMap()
        _oneDayPassPriceByApp.value = emptyMap()
        SampleData.syncAuthoritativePlansSnapshot(_plans.value)
    }

    fun updatePlanStatuses() {
        val now = System.currentTimeMillis()
        var changed = false
        _plans.update { currentPlans ->
            val updated = currentPlans.map { plan ->
                if (plan.isSoftDeleted) return@map plan
                var newStatus = plan.status
                if (newStatus == PlanStatus.SCHEDULED && plan.activateAt != null && now >= plan.activateAt) {
                    newStatus = PlanStatus.ACTIVE
                }
                if (newStatus == PlanStatus.ACTIVE && plan.expiresAt != null && now >= plan.expiresAt) {
                    newStatus = PlanStatus.EXPIRED
                }
                if (newStatus != plan.status) {
                    changed = true
                    plan.copy(status = newStatus, updatedAt = now)
                } else {
                    plan
                }
            }
            if (changed) updated else currentPlans
        }
        if (changed) {
            persistPlansToDisk()
            SampleData.syncAuthoritativePlansSnapshot(_plans.value)
        }
    }

    /**
     * Strict single-app plan query for Admin Panel isolation.
     * Returns ONLY plans explicitly owned by the given immutable [appId] (from Firestore remote
     * snapshots for `apps/{appId}/subscription_plans` and explicit app-scoped local overrides).
     * Never falls back to `"ALL"` global templates, catalog prices, or any other app's plans.
     */
    fun getStrictPlansForApp(
        appId: String,
        includeInactive: Boolean = true,
        includeOneDayPass: Boolean = false
    ): List<SubscriptionPlan> {
        val cleanAppId = normalizeAppIdOrAll(appId)
        if (cleanAppId == "ALL" || cleanAppId.isBlank()) return emptyList()

        val remoteList = _remotePlansByApp.value[cleanAppId].orEmpty()
        val hasAuthoritativeRemoteSnapshot = _remotePlansByApp.value.containsKey(cleanAppId) && remoteList.isNotEmpty()

        val localAppSpecific = _plans.value
            .filter { plan ->
                if (plan.isSoftDeleted) return@filter false
                if (!includeOneDayPass && plan.id == "1_day_pass") return@filter false
                isStrictlyOwnedByApp(plan.targetAppIds, cleanAppId)
            }
            .map { plan ->
                normalizePlan(plan.copy(targetAppIds = listOf(cleanAppId)))
            }
            .associateBy { it.id }

        val resolvedById = linkedMapOf<String, SubscriptionPlan>()

        // Preserve explicit app-scoped local plans (including APPSC Group 2's authoritative defaults).
        localAppSpecific.forEach { (id, localPlan) ->
            if (!hasAuthoritativeRemoteSnapshot || remoteList.any { it.id == id }) {
                resolvedById[id] = localPlan
            } else {
                // Keep local-only drafts/edits that haven't synced into Firestore yet.
                resolvedById[id] = localPlan
            }
        }

        // Overlay strict Firestore remote plans for this exact appId, preserving non-blank Play metadata.
        remoteList.forEach { rawRemote ->
            if (rawRemote.isSoftDeleted) {
                resolvedById.remove(rawRemote.id)
                return@forEach
            }
            if (!includeOneDayPass && rawRemote.id == "1_day_pass") return@forEach
            val scopedRemote = normalizePlan(rawRemote.copy(targetAppIds = listOf(cleanAppId)))
            val existing = resolvedById[scopedRemote.id]
            val merged = if (existing == null) {
                scopedRemote
            } else if (scopedRemote.updatedAt >= existing.updatedAt) {
                scopedRemote.copy(
                    pricingTier = scopedRemote.pricingTier.ifBlank { existing.pricingTier },
                    billingPeriod = scopedRemote.billingPeriod.ifBlank { existing.billingPeriod },
                    productIdReference = scopedRemote.productIdReference.ifBlank { existing.productIdReference },
                    basePlanIdReference = scopedRemote.basePlanIdReference.ifBlank { existing.basePlanIdReference },
                    configurationStatus = scopedRemote.configurationStatus
                        .takeIf { it.isNotBlank() && it != "NOT_CONFIGURED" }
                        ?: existing.configurationStatus,
                    isConsoleVerified = scopedRemote.isConsoleVerified || existing.isConsoleVerified
                )
            } else {
                existing
            }
            resolvedById[merged.id] = merged
        }

        return resolvedById.values
            .filter { includeInactive || it.status == PlanStatus.ACTIVE }
            .sortedWith(compareBy<SubscriptionPlan> { it.displayOrder }.thenBy { it.id })
    }

    /**
     * Authoritative plan resolution for a specific exam app (`appId`).
     * App-specific plans override matching `"ALL"` plans by `plan.id`, ensuring zero duplicates
     * and 100% consistency across Student UI, Checkout, Admin Plans, Manual Assignment, and Backend.
     */
    fun getAuthoritativePlansForApp(
        appId: String,
        includeInactive: Boolean = false,
        includeOneDayPass: Boolean = false,
        gatewayConfig: GatewayConfig? = null
    ): List<SubscriptionPlan> {
        val cleanAppId = normalizeAppIdOrAll(appId)
        val candidates = _plans.value.filter { plan ->
            if (plan.isSoftDeleted) return@filter false
            if (!includeOneDayPass && plan.id == "1_day_pass") return@filter false
            val scope = normalizeTargetScope(plan.targetAppIds)
            scope.isEmpty() || "ALL" in scope || cleanAppId in scope
        }

        // Resolve deterministic single winner per planId: app-specific beats "ALL"
        val resolvedById = linkedMapOf<String, SubscriptionPlan>()
        for (plan in candidates) {
            val normalizedPlan = normalizePlan(plan)
            val existing = resolvedById[normalizedPlan.id]
            val isPlanSpecificToApp = isSpecificToApp(normalizedPlan.targetAppIds, cleanAppId)
            val isExistingSpecificToApp = existing != null && isSpecificToApp(existing.targetAppIds, cleanAppId)

            val candidate = if (existing == null) {
                normalizedPlan
            } else if (isPlanSpecificToApp && !isExistingSpecificToApp) {
                normalizedPlan
            } else if (isPlanSpecificToApp == isExistingSpecificToApp && normalizedPlan.updatedAt >= existing.updatedAt) {
                normalizedPlan
            } else {
                existing
            }
            resolvedById[normalizedPlan.id] = candidate
        }

        val resolvedList = resolvedById.values
            .filter { includeInactive || it.status == PlanStatus.ACTIVE }
            .map { plan -> applyCatalogPricingIfNeeded(plan, cleanAppId) }
            .map { plan -> applyGatewayEffectivePriceIfNeeded(plan, cleanAppId, gatewayConfig) }
            .sortedBy { it.displayOrder }

        if (includeOneDayPass && resolvedList.none { it.id == "1_day_pass" }) {
            val oneDayPass = getOneDayPassPlan(cleanAppId, gatewayConfig)
            if (includeInactive || oneDayPass.status == PlanStatus.ACTIVE) {
                return listOf(oneDayPass) + resolvedList
            }
        }
        return resolvedList
    }

    fun getAuthoritativePlan(
        appId: String,
        planId: String,
        includeInactive: Boolean = false,
        gatewayConfig: GatewayConfig? = null
    ): SubscriptionPlan? {
        val cleanPlanId = planId.trim()
        if (cleanPlanId.isBlank()) return null
        if (cleanPlanId == "1_day_pass") {
            return getOneDayPassPlan(appId, gatewayConfig)
        }
        return getAuthoritativePlansForApp(
            appId = appId,
            includeInactive = includeInactive,
            includeOneDayPass = true,
            gatewayConfig = gatewayConfig
        ).find { it.id == cleanPlanId }
    }

    fun getOneDayPassPlan(
        appId: String,
        gatewayConfig: GatewayConfig? = null
    ): SubscriptionPlan {
        val cleanAppId = normalizeAppIdOrAll(appId)
        val explicit = _plans.value
            .filter { !it.isSoftDeleted && it.id == "1_day_pass" }
            .sortedByDescending { isSpecificToApp(it.targetAppIds, cleanAppId) }
            .firstOrNull { plan ->
                val scope = normalizeTargetScope(plan.targetAppIds)
                scope.isEmpty() || "ALL" in scope || cleanAppId in scope
            }
        val activeGateway = gatewayConfig ?: resolveEffectiveGatewayConfig(cleanAppId)
        val configuredPrice = activeGateway?.oneDayPassPriceInr?.takeIf { it > 0 }
            ?: explicit?.price?.takeIf { it > 0 }
            ?: _oneDayPassPriceByApp.value[cleanAppId]
            ?: _oneDayPassPriceByApp.value["ALL"]
            ?: 15
        val enabled = false // ₹15 1-Day VIP Pass removed from all apps; historical records preserved
        return SubscriptionPlan(
            id = "1_day_pass",
            name = explicit?.name?.ifBlank { "1-Day VIP Pass" } ?: "1-Day VIP Pass",
            subtitle = explicit?.subtitle?.ifBlank { "24 Hours Full Access Pass" } ?: "24 Hours Full Access Pass",
            price = configuredPrice,
            originalPrice = (explicit?.originalPrice ?: 49).coerceAtLeast(configuredPrice),
            effectiveMonthly = "₹$configuredPrice / 24 hrs",
            discountText = explicit?.discountText ?: "",
            iconEmoji = explicit?.iconEmoji ?: "⚡",
            features = explicit?.features?.takeIf { it.isNotEmpty() }
                ?: listOf("All Subjects Unlocked", "Full Mock Tests", "24 Hours VIP Access"),
            durationDays = 1,
            currency = "INR",
            currencySymbol = "₹",
            displayOrder = 0,
            status = if (enabled) PlanStatus.ACTIVE else PlanStatus.INACTIVE,
            isBestValue = false,
            buttonColorHex = "#0284C7",
            cardBgColorHex = "#E0F2FE",
            borderColorHex = "#0284C7",
            targetAppIds = listOf(cleanAppId)
        )
    }

    fun setOneDayPassPrice(appId: String = "ALL", priceInr: Int) {
        if (priceInr <= 0) return
        val key = normalizeAppIdOrAll(appId)
        _oneDayPassPriceByApp.update { it + (key to priceInr) }
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_ONE_DAY_PASS_PRICES_JSON, gson.toJson(_oneDayPassPriceByApp.value))
            ?.apply()
    }

    /**
     * Adds or updates an authoritative subscription plan while STRICTLY preserving canonical `plan.id`.
     * Never randomizes `id` on edit so checkout, billing SKUs, Firestore docs, and admin assignment stay synchronized.
     */
    fun addOrUpdatePlan(plan: SubscriptionPlan, syncToFirestore: Boolean = true): SubscriptionPlan {
        val normalized = normalizePlan(plan).copy(
            updatedAt = System.currentTimeMillis()
        )
        _plans.update { current ->
            val targetKey = normalized.storageKey()
            val idx = current.indexOfFirst {
                !it.isSoftDeleted && (it.storageKey() == targetKey || (it.id == normalized.id && normalizeTargetScope(it.targetAppIds) == normalizeTargetScope(normalized.targetAppIds)))
            }
            val next = if (idx != -1) {
                val existing = current[idx]
                val updated = normalized.copy(version = existing.version + 1)
                current.toMutableList().apply { set(idx, updated) }
            } else {
                val maxOrder = current.maxOfOrNull { it.displayOrder } ?: 0
                val withOrder = if (normalized.displayOrder <= 0) {
                    normalized.copy(displayOrder = maxOrder + 1)
                } else {
                    normalized
                }
                current + withOrder
            }
            deduplicateAndNormalizePlans(next)
        }
        val persisted = _plans.value.find { it.storageKey() == normalized.storageKey() } ?: normalized
        val singleOwnerAppId = persisted.targetAppIds
            .map(::normalizeAppIdOrAll)
            .distinct()
            .singleOrNull()
            ?.takeIf { it != "ALL" && it.isNotBlank() }
        if (singleOwnerAppId != null) {
            _remotePlansByApp.update { current ->
                val existingList = current[singleOwnerAppId] ?: return@update current
                val updatedList = if (existingList.any { it.id == persisted.id }) {
                    existingList.map { if (it.id == persisted.id) persisted else it }
                } else {
                    existingList + persisted
                }
                current + (singleOwnerAppId to updatedList.sortedWith(compareBy<SubscriptionPlan> { it.displayOrder }.thenBy { it.id }))
            }
        }
        persistPlansToDisk()
        SampleData.syncAuthoritativePlansSnapshot(_plans.value)
        if (syncToFirestore) {
            runCatching { FirebaseSyncManager.syncSubscriptionPlanToFirestore(persisted) }
        }
        return persisted
    }

    fun replaceRemoteAppPlans(appId: String, remotePlans: List<SubscriptionPlan>) {
        val cleanAppId = normalizeAppIdOrAll(appId)
        if (cleanAppId == "ALL" || cleanAppId.isBlank()) return

        val sanitizedRemote = remotePlans
            .filter { !it.isSoftDeleted && it.id != "1_day_pass" }
            .map { remote ->
                normalizePlan(remote.copy(targetAppIds = listOf(cleanAppId)))
            }
            .sortedWith(compareBy<SubscriptionPlan> { it.displayOrder }.thenBy { it.id })

        val previousRemoteIds = _remotePlansByApp.value[cleanAppId]
            .orEmpty()
            .map { it.id }
            .toSet()
        val nextRemoteIds = sanitizedRemote.map { it.id }.toSet()
        val removedRemoteIds = previousRemoteIds - nextRemoteIds

        _remotePlansByApp.update { current ->
            current + (cleanAppId to sanitizedRemote)
        }

        if (sanitizedRemote.isNotEmpty() || removedRemoteIds.isNotEmpty()) {
            _plans.update { current ->
                val byKey = current
                    .filterNot { existing ->
                        existing.id in removedRemoteIds &&
                            isStrictlyOwnedByApp(existing.targetAppIds, cleanAppId) &&
                            normalizeTargetScope(existing.targetAppIds) == listOf(cleanAppId)
                    }
                    .associateBy { it.storageKey() }
                    .toMutableMap()
                for (scoped in sanitizedRemote) {
                    val existing = byKey[scoped.storageKey()]
                    if (existing == null || scoped.updatedAt >= existing.updatedAt) {
                        val preserved = if (existing != null) {
                            scoped.copy(
                                pricingTier = scoped.pricingTier.ifBlank { existing.pricingTier },
                                billingPeriod = scoped.billingPeriod.ifBlank { existing.billingPeriod },
                                productIdReference = scoped.productIdReference.ifBlank { existing.productIdReference },
                                basePlanIdReference = scoped.basePlanIdReference.ifBlank { existing.basePlanIdReference },
                                configurationStatus = scoped.configurationStatus
                                    .takeIf { it.isNotBlank() && it != "NOT_CONFIGURED" }
                                    ?: existing.configurationStatus,
                                isConsoleVerified = scoped.isConsoleVerified || existing.isConsoleVerified
                            )
                        } else {
                            scoped
                        }
                        byKey[preserved.storageKey()] = preserved
                    }
                }
                deduplicateAndNormalizePlans(byKey.values.toList())
            }
            persistPlansToDisk()
            SampleData.syncAuthoritativePlansSnapshot(_plans.value)
        }
    }

    fun mergeRemoteAppPlans(appId: String, remotePlans: List<SubscriptionPlan>) {
        val cleanAppId = normalizeAppIdOrAll(appId)
        if (cleanAppId == "ALL" || cleanAppId.isBlank()) return
        replaceRemoteAppPlans(cleanAppId, remotePlans)
    }

    fun deletePlan(plan: SubscriptionPlan, appId: String? = null) {
        val selectedAppId = appId?.let(::normalizeAppIdOrAll)
        val source = if (selectedAppId != null && selectedAppId != "ALL") {
            getStrictPlansForApp(selectedAppId, includeInactive = true, includeOneDayPass = false)
                .firstOrNull { it.id == plan.id }
                ?: getAuthoritativePlan(selectedAppId, plan.id, includeInactive = true)
        } else {
            _plans.value.firstOrNull {
                it.storageKey() == plan.storageKey() && !it.isSoftDeleted
            }
        } ?: return
        val scopedPlan = if (selectedAppId != null && selectedAppId != "ALL") {
            source.copy(targetAppIds = listOf(selectedAppId))
        } else {
            source
        }
        val deactivated = scopedPlan.copy(
            status = PlanStatus.INACTIVE,
            isSoftDeleted = false,
            updatedAt = System.currentTimeMillis()
        )
        addOrUpdatePlan(deactivated)
        if (selectedAppId != null && selectedAppId != "ALL") {
            _remotePlansByApp.update { current ->
                val list = current[selectedAppId] ?: return@update current
                current + (selectedAppId to list.map { if (it.id == deactivated.id) deactivated else it })
            }
        }
    }

    fun togglePlanStatus(
        id: String,
        isEnabled: Boolean,
        appId: String? = null,
        targetAppIds: List<String>? = null
    ) {
        val now = System.currentTimeMillis()
        val selectedAppId = appId?.let(::normalizeAppIdOrAll)
        val source = if (selectedAppId != null && selectedAppId != "ALL") {
            getStrictPlansForApp(selectedAppId, includeInactive = true, includeOneDayPass = false)
                .firstOrNull { it.id == id }
                ?: getAuthoritativePlan(selectedAppId, id, includeInactive = true)
        } else {
            val requestedScope = targetAppIds?.let(::normalizeTargetScope)
            _plans.value.firstOrNull {
                it.id == id &&
                    !it.isSoftDeleted &&
                    (requestedScope == null || normalizeTargetScope(it.targetAppIds) == requestedScope)
            }
        } ?: return
        val scopedPlan = if (selectedAppId != null && selectedAppId != "ALL") {
            source.copy(targetAppIds = listOf(selectedAppId))
        } else {
            source
        }
        val newStatus = if (isEnabled) {
            if (scopedPlan.activateAt != null && scopedPlan.activateAt > now) PlanStatus.SCHEDULED
            else if (scopedPlan.expiresAt != null && scopedPlan.expiresAt < now) PlanStatus.EXPIRED
            else PlanStatus.ACTIVE
        } else {
            PlanStatus.INACTIVE
        }
        val updated = scopedPlan.copy(status = newStatus, updatedAt = now)
        addOrUpdatePlan(updated)
        if (selectedAppId != null && selectedAppId != "ALL") {
            _remotePlansByApp.update { current ->
                val list = current[selectedAppId] ?: return@update current
                current + (selectedAppId to list.map { if (it.id == updated.id) updated else it })
            }
        }
    }

    fun syncGatewayPriceOverride(planId: String, appId: String, newPriceInr: Int?) {
        if (planId.isBlank()) return
        if (planId == "1_day_pass") {
            if (newPriceInr != null && newPriceInr > 0) {
                setOneDayPassPrice(appId, newPriceInr)
            }
            return
        }
        if (newPriceInr == null || newPriceInr <= 0) return
        val cleanAppId = normalizeAppIdOrAll(appId)
        val base = getAuthoritativePlan(cleanAppId, planId, includeInactive = true) ?: return
        if (base.price == newPriceInr) return
        val updated = base.copy(
            price = newPriceInr,
            originalPrice = base.originalPrice.coerceAtLeast(newPriceInr),
            discountText = computeDiscountText(newPriceInr, base.originalPrice.coerceAtLeast(newPriceInr)),
            effectiveMonthly = computeEffectiveMonthly(newPriceInr, base.durationDays, base.currencySymbol),
            targetAppIds = if (cleanAppId == "ALL") listOf("ALL") else listOf(cleanAppId)
        )
        addOrUpdatePlan(updated)
    }

    /**
     * Non-destructive audit & migration over local plan catalog and active/historical records.
     * Repairs duplicate plan IDs, missing durationDays, blank currency, and invalid scopes without
     * altering valid active subscriptions or historical payment amounts.
     */
    fun auditAndMigrateAuthoritativeData(): SubscriptionAuditReport {
        val issues = mutableListOf<SubscriptionAuditIssue>()
        var repaired = 0
        val currentPlans = _plans.value
        val seenKeys = mutableSetOf<String>()

        currentPlans.forEach { plan ->
            val key = plan.storageKey()
            if (!seenKeys.add(key)) {
                issues.add(
                    SubscriptionAuditIssue(
                        type = "DUPLICATE_PLAN_KEY",
                        entityId = plan.id,
                        appId = plan.targetAppIds.firstOrNull().orEmpty(),
                        message = "Duplicate plan configuration for $key deduplicated.",
                        repairedAutomatically = true
                    )
                )
                repaired++
            }
            val expectedDuration = calculateValidityDays(plan.id, plan.name, plan.id == "1_day_pass")
            if (plan.durationDays <= 0 || (isStandardCanonicalPlanId(plan.id) && plan.durationDays != expectedDuration)) {
                issues.add(
                    SubscriptionAuditIssue(
                        type = "DURATION_DRIFT",
                        entityId = plan.id,
                        appId = plan.targetAppIds.firstOrNull().orEmpty(),
                        message = "Plan ${plan.id} had durationDays=${plan.durationDays}; aligned to $expectedDuration days.",
                        repairedAutomatically = true
                    )
                )
                repaired++
            }
            if (plan.price <= 0 && !plan.isSoftDeleted) {
                issues.add(
                    SubscriptionAuditIssue(
                        type = "INVALID_PRICE",
                        entityId = plan.id,
                        appId = plan.targetAppIds.firstOrNull().orEmpty(),
                        message = "Plan ${plan.id} has non-positive price ${plan.price}.",
                        repairedAutomatically = false
                    )
                )
            }
        }

        val cleanedPlans = deduplicateAndNormalizePlans(currentPlans)
        if (cleanedPlans != currentPlans) {
            _plans.value = cleanedPlans
            persistPlansToDisk()
        }
        SampleData.syncAuthoritativePlansSnapshot(_plans.value)

        val now = System.currentTimeMillis()
        val preservedActiveCount = SampleData.adminUsersState.count {
            it.isPremium && (it.expiresAt ?: 0L) > now
        }
        SampleData.transactionsState.forEach { txn ->
            if (txn.appId.isBlank()) {
                issues.add(
                    SubscriptionAuditIssue(
                        type = "MISSING_APP_ID",
                        entityId = txn.id,
                        appId = "",
                        message = "Historical transaction ${txn.id} missing appId (preserved read-only).",
                        repairedAutomatically = false
                    )
                )
            }
            if (txn.planId == "admin_grant" || txn.planId == "admin_custom") {
                issues.add(
                    SubscriptionAuditIssue(
                        type = "LEGACY_ADMIN_PLAN_ID",
                        entityId = txn.id,
                        appId = txn.appId,
                        message = "Historical transaction ${txn.id} uses legacy planId=${txn.planId} (preserved).",
                        repairedAutomatically = false
                    )
                )
            }
        }

        return SubscriptionAuditReport(
            totalPlansScanned = currentPlans.size,
            totalTransactionsScanned = SampleData.transactionsState.size,
            repairedCount = repaired,
            preservedActiveSubscriptions = preservedActiveCount,
            issues = issues
        )
    }

    // Background Management
    fun addOrUpdateBackground(bg: SubscriptionBackgroundModel) {
        _backgrounds.update { current ->
            val existing = current.find { it.id == bg.id }
            if (existing != null) {
                current.map { if (it.id == bg.id) bg else it }
            } else {
                val maxOrder = current.maxOfOrNull { it.order } ?: -1
                current + bg.copy(order = maxOrder + 1)
            }
        }
    }

    fun deleteBackground(id: String) {
        _backgrounds.update { current ->
            current.filter { it.id != id }
        }
    }

    fun toggleBackground(id: String, isEnabled: Boolean) {
        _backgrounds.update { current ->
            current.map { if (it.id == id) it.copy(isEnabled = isEnabled) else it }
        }
    }

    fun reorderBackground(id: String, moveUp: Boolean) {
        _backgrounds.update { current ->
            val list = current.sortedBy { it.order }.toMutableList()
            val index = list.indexOfFirst { it.id == id }
            if (moveUp && index > 0) {
                val item = list[index]
                val prev = list[index - 1]
                list[index] = prev.copy(order = item.order)
                list[index - 1] = item.copy(order = prev.order)
            } else if (!moveUp && index != -1 && index < list.size - 1) {
                val item = list[index]
                val next = list[index + 1]
                list[index] = next.copy(order = item.order)
                list[index + 1] = item.copy(order = next.order)
            }
            list.sortedBy { it.order }
        }
    }

    // Quote Management
    fun addOrUpdateQuote(quote: SubscriptionQuoteModel) {
        _quotes.update { current ->
            val existing = current.find { it.id == quote.id }
            if (existing != null) {
                current.map { if (it.id == quote.id) quote else it }
            } else {
                current + quote
            }
        }
    }

    fun deleteQuote(id: String) {
        _quotes.update { current ->
            current.filter { it.id != id }
        }
    }

    fun toggleQuote(id: String, isEnabled: Boolean) {
        _quotes.update { current ->
            current.map { if (it.id == id) it.copy(isEnabled = isEnabled) else it }
        }
    }

    fun computeDiscountText(price: Int, originalPrice: Int): String {
        if (originalPrice <= price || price <= 0) return ""
        val pct = (((originalPrice - price) * 100.0) / originalPrice).roundToInt().coerceIn(1, 99)
        return "$pct% OFF"
    }

    fun computeEffectiveMonthly(price: Int, durationDays: Int, currencySymbol: String = "₹"): String {
        if (price <= 0) return ""
        if (durationDays <= 1) return "$currencySymbol$price / 24 hrs"
        val months = (durationDays / 30.0).coerceAtLeast(1.0)
        val perMonth = (price / months).roundToInt().coerceAtLeast(1)
        return "$currencySymbol$perMonth / month"
    }

    /**
     * Dynamically calculates subscription validity in days using the standard 30-days-per-month rule:
     * - 1 Day / 24 Hours = 1 Day
     * - 1 Month = 30 Days
     * - 2 Months = 60 Days
     * - 3 Months = 90 Days
     * - 6 Months = 180 Days
     * - 12 Months / 1 Year = 360 Days
     */
    fun calculateValidityDays(planId: String, planName: String = "", isOneDayPass: Boolean = false): Int {
        if (isOneDayPass) return 1
        val combined = "$planId $planName".trim().lowercase()
        if (combined.contains("1_day") || combined.contains("1 day") || combined.contains("24 hour")) {
            return 1
        }
        val monthMatch = Regex("""(\d+)\s*_?\s*month""").find(combined)
        if (monthMatch != null) {
            val months = monthMatch.groupValues[1].toIntOrNull() ?: 1
            return (months * 30).coerceAtLeast(30)
        }
        val yearMatch = Regex("""(\d+)\s*_?\s*year""").find(combined)
        if (yearMatch != null) {
            val years = yearMatch.groupValues[1].toIntOrNull() ?: 1
            return (years * 365).coerceAtLeast(365)
        }
        if (combined.contains("annual") || combined.contains("yearly")) {
            return 365
        }
        val dayMatch = Regex("""(\d+)\s*_?\s*day""").find(combined)
        if (dayMatch != null) {
            val days = dayMatch.groupValues[1].toIntOrNull() ?: 1
            return days.coerceAtLeast(1)
        }
        val matchedPlan = _plans.value.find { it.id == planId }
        if (matchedPlan != null) {
            if (matchedPlan.durationDays > 0 && matchedPlan.name == planName) {
                return matchedPlan.durationDays
            }
            if (matchedPlan.name != planName) {
                return calculateValidityDays(planId, matchedPlan.name, false)
            }
        }
        return 30
    }

    fun calculateDurationHours(planId: String, planName: String = "", isOneDayPass: Boolean = false): Long {
        if (isOneDayPass) return 24L
        val days = calculateValidityDays(planId, planName, false)
        return days * 24L
    }

    fun calculateValidityLabel(planId: String, planName: String = "", isOneDayPass: Boolean = false): String {
        if (isOneDayPass) return "24 Hours (1 Day)"
        val days = calculateValidityDays(planId, planName, false)
        return if (days == 1) "24 Hours (1 Day)" else "$days Days"
    }

    fun resolveCanonicalPlanId(rawId: String, fallbackName: String): String {
        val cleaned = rawId.trim()
        if (cleaned.isNotBlank() && !isRandomUuid(cleaned)) {
            return cleaned
        }
        val slug = fallbackName.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        return slug.ifBlank { "plan_${System.currentTimeMillis()}" }
    }

    private fun isRandomUuid(value: String): Boolean {
        return Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", RegexOption.IGNORE_CASE)
            .matches(value)
    }

    private fun isStandardCanonicalPlanId(planId: String): Boolean =
        planId in setOf("1_month", "3_months", "6_months", "12_months")

    private fun normalizeAppIdOrAll(appId: String): String {
        val trimmed = appId.trim()
        if (trimmed.isBlank() || trimmed.equals("ALL", ignoreCase = true)) return "ALL"
        val normalized = TenantAuthManager.normalizeInternalAppId(trimmed)
        return normalized.ifBlank { trimmed }
    }

    private fun normalizeTargetScope(targetAppIds: List<String>): List<String> {
        val cleaned = targetAppIds.map { normalizeAppIdOrAll(it) }.filter { it.isNotBlank() }.distinct()
        return if (cleaned.isEmpty()) listOf("ALL") else cleaned
    }

    private fun isSpecificToApp(targetAppIds: List<String>, cleanAppId: String): Boolean {
        if (cleanAppId == "ALL") return false
        val scope = normalizeTargetScope(targetAppIds)
        return cleanAppId in scope && "ALL" !in scope
    }

    private fun isStrictlyOwnedByApp(targetAppIds: List<String>, cleanAppId: String): Boolean {
        if (cleanAppId == "ALL" || cleanAppId.isBlank()) return false
        val cleaned = targetAppIds.map { normalizeAppIdOrAll(it) }.filter { it.isNotBlank() }.distinct()
        return cleaned.isNotEmpty() && "ALL" !in cleaned && cleanAppId in cleaned
    }

    private fun normalizePlan(plan: SubscriptionPlan): SubscriptionPlan {
        val canonicalId = resolveCanonicalPlanId(plan.id, plan.name)
        val normalizedName = plan.name.trim().ifBlank { canonicalId }
        val resolvedDuration = when {
            isStandardCanonicalPlanId(canonicalId) -> calculateValidityDays(canonicalId, normalizedName, canonicalId == "1_day_pass")
            plan.durationDays > 0 -> plan.durationDays
            else -> calculateValidityDays(canonicalId, normalizedName, false)
        }
        val safePrice = plan.price.coerceAtLeast(0)
        val safeOriginalPrice = plan.originalPrice.coerceAtLeast(safePrice)
        val safeCurrency = plan.currency.trim().ifBlank { "INR" }.uppercase()
        val safeSymbol = if (safeCurrency == "INR") "₹" else plan.currencySymbol.ifBlank { safeCurrency }
        val computedDiscount = plan.discountText.trim().ifBlank { computeDiscountText(safePrice, safeOriginalPrice) }
        val computedMonthly = plan.effectiveMonthly.trim().ifBlank {
            computeEffectiveMonthly(safePrice, resolvedDuration, safeSymbol)
        }
        return plan.copy(
            id = canonicalId,
            name = normalizedName,
            subtitle = plan.subtitle.trim(),
            price = safePrice,
            originalPrice = safeOriginalPrice,
            effectiveMonthly = computedMonthly,
            discountText = computedDiscount,
            durationDays = resolvedDuration,
            currency = safeCurrency,
            currencySymbol = safeSymbol,
            targetAppIds = normalizeTargetScope(plan.targetAppIds),
            features = plan.features.map { it.trim() }.filter { it.isNotBlank() }
        )
    }

    private fun deduplicateAndNormalizePlans(plans: List<SubscriptionPlan>): List<SubscriptionPlan> {
        val map = linkedMapOf<String, SubscriptionPlan>()
        for (raw in plans) {
            val normalized = normalizePlan(raw)
            val key = normalized.storageKey()
            val existing = map[key]
            if (existing == null || (!normalized.isSoftDeleted && existing.isSoftDeleted) || normalized.updatedAt >= existing.updatedAt) {
                map[key] = normalized
            }
        }
        return map.values.sortedBy { it.displayOrder }
    }

    private fun resolveEffectiveGatewayConfig(cleanAppId: String): GatewayConfig? {
        return runCatching {
            val overrides = PaymentGatewayManagementManager.appOverrides.value[cleanAppId].orEmpty()
            overrides["google_play"]
                ?: PaymentGatewayManagementManager.gateways.value.find { it.gatewayId == "google_play" }
        }.getOrNull()
    }

    private fun applyCatalogPricingIfNeeded(
        plan: SubscriptionPlan,
        cleanAppId: String
    ): SubscriptionPlan {
        if (cleanAppId == "ALL") return plan
        val appPricing = pricingCatalogByApp[cleanAppId] ?: return plan
        val entry = appPricing.plans[plan.id] ?: return plan
        // Preserve explicit admin app-specific overrides (price/status already scoped to this app).
        if (isSpecificToApp(plan.targetAppIds, cleanAppId)) {
            return plan.copy(
                pricingTier = plan.pricingTier.ifBlank { appPricing.tier },
                billingPeriod = plan.billingPeriod.ifBlank { entry.billingPeriod },
                planType = "PREPAID",
                autoRenewal = false,
                allowPrepaidExtension = false,
                mustRepurchaseAfterExpiry = true,
                countryAvailability = "IN",
                currency = "INR"
            )
        }
        val orig = entry.listPriceInr.coerceAtLeast(entry.priceInr)
        return plan.copy(
            price = entry.priceInr,
            originalPrice = orig,
            discountText = computeDiscountText(entry.priceInr, orig),
            effectiveMonthly = computeEffectiveMonthly(entry.priceInr, plan.durationDays, "₹"),
            pricingTier = appPricing.tier,
            billingPeriod = entry.billingPeriod,
            planType = "PREPAID",
            autoRenewal = false,
            allowPrepaidExtension = false,
            mustRepurchaseAfterExpiry = true,
            countryAvailability = "IN",
            currency = "INR",
            configurationStatus = entry.status,
            isConsoleVerified = entry.status == "VERIFIED AGAINST PLAY CONSOLE"
        )
    }

    private fun applyGatewayEffectivePriceIfNeeded(
        plan: SubscriptionPlan,
        cleanAppId: String,
        explicitGateway: GatewayConfig?
    ): SubscriptionPlan {
        val gw = explicitGateway ?: resolveEffectiveGatewayConfig(cleanAppId) ?: return plan
        val overridePrice = gw.planPriceOverrides[plan.id]?.takeIf { it > 0 } ?: return plan
        if (overridePrice == plan.price) return plan
        val orig = plan.originalPrice.coerceAtLeast(overridePrice)
        return plan.copy(
            price = overridePrice,
            originalPrice = orig,
            discountText = computeDiscountText(overridePrice, orig),
            effectiveMonthly = computeEffectiveMonthly(overridePrice, plan.durationDays, plan.currencySymbol)
        )
    }

    private fun persistPlansToDisk() {
        val ctx = appContext ?: return
        runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PLANS_JSON, gson.toJson(_plans.value))
                .apply()
        }
    }
}
