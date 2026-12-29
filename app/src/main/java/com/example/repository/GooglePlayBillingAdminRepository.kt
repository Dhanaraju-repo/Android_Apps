package com.example.repository

import android.content.Context
import com.example.data.ExamAppsData
import com.example.model.AppTenantModel
import com.example.util.AdminFirebaseAuthManager
import com.example.util.AdminSessionManager
import com.example.util.FirebaseSyncManager
import com.example.util.GooglePlayPlanConfiguration
import com.google.firebase.functions.FirebaseFunctions
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

data class GooglePlayBillingAppAdminModel(
    val appId: String,
    val appName: String,
    val packageName: String,
    val plans: List<GooglePlayPlanConfiguration>,
    val isPublished: Boolean,
    val publishedVersion: Int,
    val draftVersion: Int
)

data class GooglePlayBillingAuditSummary(
    val appCount: Int,
    val planCount: Int,
    val verifiedProductCount: Int,
    val missingProductCount: Int,
    val unverifiedProductCount: Int,
    val verifiedBasePlanCount: Int,
    val missingBasePlanCount: Int,
    val unverifiedBasePlanCount: Int,
    val configuredStatusCount: Int = 0,
    val notConfiguredStatusCount: Int = 0,
    val verifiedStatusCount: Int = 0
)

object GooglePlayBillingAdminRepository {
    private const val MANIFEST_ASSET = "google-play-billing.json"
    private const val CONFIG_PREFIX = "google_play_billing__"
    private const val CONTROL_APP_ID = "andhra-pradesh-appsc-group-2"
    private val planIds = listOf("1_month", "3_months", "6_months", "12_months")
    private val identifierPattern = Regex("^[A-Za-z0-9._-]{1,150}$")

    @Volatile
    private var cachedModels: List<GooglePlayBillingAppAdminModel>? = null

    fun getCachedApps(): List<GooglePlayBillingAppAdminModel>? = cachedModels

    fun clearCache() {
        cachedModels = null
    }

    suspend fun loadApps(
        context: Context,
        forceRefresh: Boolean = false
    ): Result<List<GooglePlayBillingAppAdminModel>> {
        if (!forceRefresh) {
            cachedModels?.let { if (it.size == 264) return Result.success(it) }
        }
        return try {
            val manifest = readManifest(context)
            val registryIds = ExamAppsData.allExams.map { it.id }
            if (registryIds.size != 264 || registryIds.toSet().size != 264) {
                throw IllegalStateException("The authoritative app registry must contain 264 unique applications.")
            }
            val manifestIds = buildSet {
                val keys = manifest.keys()
                while (keys.hasNext()) add(keys.next())
            }
            if (manifestIds != registryIds.toSet()) {
                throw IllegalStateException("The billing manifest does not exactly match the authoritative 264-app registry.")
            }
            val remoteConfigs = FirebaseSyncManager.firestore
                .collection("global_admin_configs")
                .whereEqualTo("configType", "google_play_billing")
                .get()
                .await()
                .documents
                .associateBy { it.id }
            val models = ExamAppsData.allExams.map { app ->
                val manifestApp = manifest.optJSONObject(app.id)
                    ?: throw IllegalStateException("Billing manifest is missing app '${app.id}'.")
                val packageName = manifestApp.optString("packageName").trim()
                if (packageName.isBlank() || packageName != app.packageName) {
                    throw IllegalStateException("Billing package mapping does not match app '${app.id}'.")
                }
                val manifestPlans = parseManifestPlans(
                    appId = app.id,
                    packageName = packageName,
                    pricingTier = manifestApp.optString("pricingTier").trim(),
                    plans = manifestApp.optJSONObject("plans")
                        ?: throw IllegalStateException("Billing plans are missing for '${app.id}'.")
                )
                val remote = remoteConfigs["$CONFIG_PREFIX${app.id}"]?.data
                toAdminModel(app, packageName, manifestPlans, remote)
            }
            cachedModels = models
            Result.success(models)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /**
     * Fetches strictly the requested [appId]'s Firestore billing document and updates only
     * that app in the in-memory cache so saving/selecting one app never flickers or reloads all 264.
     */
    suspend fun refreshSingleApp(
        context: Context,
        appId: String
    ): Result<GooglePlayBillingAppAdminModel> {
        return try {
            val cleanAppId = appId.trim()
            val app = ExamAppsData.allExams.firstOrNull { it.id == cleanAppId }
                ?: throw IllegalStateException("App '$cleanAppId' is not in the authoritative 264-app registry.")
            val manifest = readManifest(context)
            val manifestApp = manifest.optJSONObject(app.id)
                ?: throw IllegalStateException("Billing manifest is missing app '${app.id}'.")
            val packageName = manifestApp.optString("packageName").trim()
            if (packageName.isBlank() || packageName != app.packageName) {
                throw IllegalStateException("Billing package mapping does not match app '${app.id}'.")
            }
            val manifestPlans = parseManifestPlans(
                appId = app.id,
                packageName = packageName,
                pricingTier = manifestApp.optString("pricingTier").trim(),
                plans = manifestApp.optJSONObject("plans")
                    ?: throw IllegalStateException("Billing plans are missing for '${app.id}'.")
            )
            val doc = FirebaseSyncManager.firestore
                .collection("global_admin_configs")
                .document("$CONFIG_PREFIX${app.id}")
                .get()
                .await()
            val updatedModel = toAdminModel(app, packageName, manifestPlans, doc.data)
            val current = cachedModels
            if (current != null && current.size == 264) {
                cachedModels = current.map { existing ->
                    if (existing.appId == updatedModel.appId) updatedModel else existing
                }
            }
            Result.success(updatedModel)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    fun summarize(apps: List<GooglePlayBillingAppAdminModel>): GooglePlayBillingAuditSummary {
        val plans = apps.flatMap { it.plans }
        fun configured(value: String) = value.isNotBlank() && !value.isPlaceholder()
        return GooglePlayBillingAuditSummary(
            appCount = apps.size,
            planCount = plans.size,
            verifiedProductCount = plans.count { it.productIdVerified },
            missingProductCount = plans.count { !configured(it.productId) },
            unverifiedProductCount = plans.count { configured(it.productId) && !it.productIdVerified },
            verifiedBasePlanCount = plans.count { it.basePlanIdVerified },
            missingBasePlanCount = plans.count { !configured(it.basePlanId) },
            unverifiedBasePlanCount = plans.count { configured(it.basePlanId) && !it.basePlanIdVerified },
            configuredStatusCount = plans.count { it.configurationStatus == "CONFIGURED" },
            notConfiguredStatusCount = plans.count { it.configurationStatus == "NOT_CONFIGURED" },
            verifiedStatusCount = plans.count { it.configurationStatus == "VERIFIED AGAINST PLAY CONSOLE" }
        )
    }

    fun validateDraft(app: GooglePlayBillingAppAdminModel): List<String> {
        val errors = mutableListOf<String>()
        val supportedDurations = mapOf(
            "1_month" to 30,
            "3_months" to 90,
            "6_months" to 180,
            "12_months" to 365
        )
        if (app.appId.isBlank() || app.packageName.isBlank()) {
            errors += "App identity and package name are required."
        }
        if (app.plans.map { it.planId }.toSet() != planIds.toSet()) {
            errors += "All four supported prepaid subscription plans (1_month, 3_months, 6_months, 12_months) must be present."
        }
        val products = mutableMapOf<String, String>()
        app.plans.forEach { plan ->
            if (plan.priceInr <= 0) errors += "${plan.planId}: Price must be greater than zero."
            if (plan.durationDays != supportedDurations[plan.planId]) {
                errors += "${plan.planId}: Duration must match its supported subscription term."
            }
            listOf(
                "Product ID" to plan.productId,
                "Base Plan ID" to plan.basePlanId,
                "Offer ID" to plan.offerId
            ).forEach { (label, value) ->
                val normalized = value.trim()
                if (normalized.isNotEmpty() && !identifierPattern.matches(normalized)) {
                    errors += "${plan.planId}: $label contains unsupported characters or is too long."
                }
            }
            if (plan.manifestProductId.isNotBlank() &&
                !plan.manifestProductId.isPlaceholder() &&
                plan.productId.isBlank()
            ) {
                errors += "${plan.planId}: Existing Product ID cannot be cleared."
            }
            if (plan.manifestBasePlanId.isNotBlank() &&
                !plan.manifestBasePlanId.isPlaceholder() &&
                plan.basePlanId.isBlank()
            ) {
                errors += "${plan.planId}: Existing Base Plan ID cannot be cleared."
            }
            if (plan.description.length > 500) errors += "${plan.planId}: Description must be 500 characters or fewer."
            if (plan.promotionalLabel.length > 80) errors += "${plan.planId}: Promotional label must be 80 characters or fewer."
            if (plan.displayOrder !in 0..999) errors += "${plan.planId}: Display order must be between 0 and 999."
            val productId = plan.productId.trim()
            if (productId.isNotEmpty()) {
                val otherPlan = products.putIfAbsent(productId, plan.planId)
                if (otherPlan != null) {
                    errors += "Product ID '$productId' is assigned to both '$otherPlan' and '${plan.planId}'."
                }
            }
        }
        return errors.distinct()
    }

    fun validateForPublish(app: GooglePlayBillingAppAdminModel): List<String> {
        val errors = validateDraft(app).toMutableList()
        app.plans.forEach { plan ->
            if (plan.enabled && plan.productId.isBlank()) errors += "${plan.planId}: Product ID is required."
            if (plan.enabled && plan.basePlanId.isBlank()) errors += "${plan.planId}: Base Plan ID is required."
        }
        return errors.distinct()
    }

    fun exportVerifiedBuildConfig(app: GooglePlayBillingAppAdminModel): Result<String> = runCatching {
        require(app.isPublished) { "Publish the configuration after Play Console verification before exporting." }
        val errors = validateForPublish(app)
        if (errors.isNotEmpty()) throw IllegalArgumentException(errors.joinToString("\n"))
        require(app.plans.all {
            it.productIdVerified &&
                it.basePlanIdVerified &&
                (it.offerId.isBlank() || it.offerIdVerified)
        }) {
            "Every configured Product ID, Base Plan ID, and Offer ID must be verified before exporting."
        }
        Gson().toJson(
            mapOf(
                "appId" to app.appId,
                "packageName" to app.packageName,
                "plans" to app.plans.associate { plan ->
                    plan.planId to mapOf(
                        "productId" to plan.productId.trim(),
                        "basePlanId" to plan.basePlanId.trim(),
                        "offerId" to plan.offerId.trim(),
                        "priceInr" to plan.priceInr,
                        "durationDays" to plan.durationDays,
                        "description" to plan.description.trim(),
                        "promotionalLabel" to plan.promotionalLabel.trim(),
                        "displayOrder" to plan.displayOrder,
                        "enabled" to plan.enabled
                    )
                }
            )
        )
    }

    suspend fun saveDraft(
        context: Context,
        app: GooglePlayBillingAppAdminModel
    ): Result<Boolean> = runCatching {
        requireSuperAdmin(context)
        val errors = validateDraft(app)
        if (errors.isNotEmpty()) throw IllegalArgumentException(errors.joinToString("\n"))
        val result = callBillingFunction("saveGooglePlayBillingDraft", app)
        result["isPublished"] == true
    }.rethrowCancellation()

    suspend fun publish(
        context: Context,
        app: GooglePlayBillingAppAdminModel
    ): Result<Unit> = runCatching {
        requireSuperAdmin(context)
        val errors = validateForPublish(app)
        if (errors.isNotEmpty()) throw IllegalArgumentException(errors.joinToString("\n"))
        callBillingFunction("publishGooglePlayBillingConfig", app)
        Unit
    }.rethrowCancellation()

    suspend fun unpublish(
        context: Context,
        app: GooglePlayBillingAppAdminModel
    ): Result<Unit> = runCatching {
        requireSuperAdmin(context)
        val functions = FirebaseFunctions.getInstance(FirebaseSyncManager.auth.app, "us-central1")
        val response = functions.getHttpsCallable("unpublishGooglePlayBillingConfig")
            .call(mapOf("appId" to app.appId))
            .await()
            .getData() as? Map<*, *>
            ?: throw IllegalStateException("Billing service returned an invalid response.")
        if (
            response["success"] != true ||
            response["appId"] != app.appId ||
            response["isPublished"] != false
        ) {
            throw IllegalStateException("Billing service did not confirm unpublishing.")
        }
        Unit
    }.rethrowCancellation()

    private suspend fun callBillingFunction(
        functionName: String,
        app: GooglePlayBillingAppAdminModel
    ): Map<*, *> {
        val plans = app.plans.associate { plan ->
            plan.planId to mapOf(
                "productId" to plan.productId.trim(),
                "basePlanId" to plan.basePlanId.trim(),
                "offerId" to plan.offerId.trim(),
                "priceInr" to plan.priceInr,
                "durationDays" to plan.durationDays,
                "displayOrder" to plan.displayOrder,
                "description" to plan.description.trim(),
                "promotionalLabel" to plan.promotionalLabel.trim(),
                "enabled" to plan.enabled
            )
        }
        val functions = FirebaseFunctions.getInstance(FirebaseSyncManager.auth.app, "us-central1")
        val response = functions.getHttpsCallable(functionName)
            .call(
                mapOf(
                    "appId" to app.appId,
                    "packageName" to app.packageName,
                    "plans" to plans
                )
            )
            .await()
            .getData() as? Map<*, *>
            ?: throw IllegalStateException("Billing service returned an invalid response.")
        if (
            response["success"] != true ||
            response["appId"] != app.appId ||
            response["packageName"] != app.packageName
        ) {
            throw IllegalStateException("Billing service did not confirm the requested operation.")
        }
        if (functionName == "publishGooglePlayBillingConfig" && response["isPublished"] != true) {
            throw IllegalStateException("Billing service did not confirm publishing this app's configuration.")
        }
        return response
    }

    private suspend fun requireSuperAdmin(context: Context) {
        if (
            !AdminSessionManager.canModifyProductionData(context) ||
            !AdminSessionManager.isSingleAdminSession(context)
        ) {
            throw SecurityException("Verified Super Admin access is required.")
        }
        AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(context, CONTROL_APP_ID)
            .getOrElse { throw it }
    }

    private fun readManifest(context: Context): JSONObject {
        val root = context.assets.open(MANIFEST_ASSET).bufferedReader().use { reader ->
            JSONObject(reader.readText())
        }
        if (root.optInt("schemaVersion") != 1) {
            throw IllegalStateException("Unsupported Google Play billing manifest schema.")
        }
        return root.optJSONObject("apps")
            ?: throw IllegalStateException("Google Play billing manifest has no app registry.")
    }

    private fun parseManifestPlans(
        appId: String,
        packageName: String,
        pricingTier: String,
        plans: JSONObject
    ): List<GooglePlayPlanConfiguration> = planIds.map { planId ->
        val plan = plans.optJSONObject(planId)
            ?: throw IllegalStateException("Billing plan '$planId' is missing for '$appId'.")
        GooglePlayPlanConfiguration(
            appId = appId,
            packageName = packageName,
            planId = planId,
            productId = plan.optString("productId").normalizedManifestValue(),
            basePlanId = plan.optString("basePlanId").normalizedManifestValue(),
            offerId = plan.optString("offerId").normalizedManifestValue(),
            pricingTier = pricingTier,
            billingPeriod = plan.optString("billingPeriod").trim(),
            priceInr = plan.optInt("priceInr", 0),
            productIdReference = plan.optString("productIdReference").normalizedManifestValue(),
            basePlanIdReference = plan.optString("basePlanIdReference").normalizedManifestValue(),
            planType = plan.optString("planType", "PREPAID").trim().ifBlank { "PREPAID" },
            autoRenewal = plan.optBoolean("autoRenewal", false),
            allowPrepaidExtension = plan.optBoolean("allowPrepaidExtension", false),
            mustRepurchaseAfterExpiry = plan.optBoolean("mustRepurchaseAfterExpiry", true),
            countryAvailability = plan.optString("countryAvailability", "IN").trim().ifBlank { "IN" },
            currency = plan.optString("currency", "INR").trim().ifBlank { "INR" },
            consoleAction = plan.optString("consoleAction").trim(),
            configurationStatus = plan.optString("configurationStatus", "NOT_CONFIGURED")
                .trim()
                .ifBlank { "NOT_CONFIGURED" },
            enabled = plan.optBoolean("enabled", false),
            description = plan.optString("description", plan.optString("subtitle")).trim(),
            promotionalLabel = plan.optString("promotionalLabel").trim(),
            durationDays = plan.optInt(
                "durationDays",
                when (planId) {
                    "1_month" -> 30
                    "3_months" -> 90
                    "6_months" -> 180
                    else -> 365
                }
            ),
            displayOrder = plan.optInt(
                "displayOrder",
                planIds.indexOf(planId) + 1
            ),
            updatedAtMillis = plan.optLong("updatedAtMillis", 0L),
            manifestProductId = plan.optString("productId").normalizedManifestValue(),
            manifestBasePlanId = plan.optString("basePlanId").normalizedManifestValue()
        )
    }

    private fun toAdminModel(
        app: AppTenantModel,
        packageName: String,
        manifestPlans: List<GooglePlayPlanConfiguration>,
        remote: Map<String, Any?>?
    ): GooglePlayBillingAppAdminModel {
        val draftPlans = remote?.get("draftPlans") as? Map<*, *>
        val publishedPlans = remote?.get("publishedPlans") as? Map<*, *>
        val sourcePlans = draftPlans ?: publishedPlans
        val editingPlans = manifestPlans.map { initial ->
            val source = sourcePlans?.get(initial.planId) as? Map<*, *>
            val published = publishedPlans?.get(initial.planId) as? Map<*, *>
            val productId = (source?.get("productId") as? String)?.trim() ?: initial.productId
            val basePlanId = (source?.get("basePlanId") as? String)?.trim() ?: initial.basePlanId
            val offerId = (source?.get("offerId") as? String)?.trim() ?: initial.offerId
            val productVerified = published?.get("productId") == productId &&
                published["productIdVerified"] == true
            val basePlanVerified = published?.get("basePlanId") == basePlanId &&
                published["basePlanIdVerified"] == true
            val offerVerified = published?.get("offerId") == offerId &&
                published["offerIdVerified"] == true
            val priceInr = (source?.get("priceInr") as? Number)?.toInt() ?: initial.priceInr
            val durationDays = (source?.get("durationDays") as? Number)?.toInt() ?: initial.durationDays
            val displayOrder = (source?.get("displayOrder") as? Number)?.toInt() ?: initial.displayOrder
            val updatedAtMillis = (source?.get("updatedAtMillis") as? Number)?.toLong()
                ?: initial.updatedAtMillis
            val hasConfiguredIds = productId.isNotBlank() && !productId.isPlaceholder() &&
                basePlanId.isNotBlank() && !basePlanId.isPlaceholder()
            val derivedStatus = when {
                productVerified && basePlanVerified && (offerId.isBlank() || offerVerified) ->
                    "VERIFIED AGAINST PLAY CONSOLE"
                hasConfiguredIds -> "CONFIGURED"
                else -> "NOT_CONFIGURED"
            }
            val remoteEnabled = (source?.get("enabled") as? Boolean)
            initial.copy(
                productId = productId,
                basePlanId = basePlanId,
                offerId = offerId,
                productIdVerified = productVerified,
                basePlanIdVerified = basePlanVerified,
                offerIdVerified = offerVerified,
                publishedEnabled = remote?.get("isPublished") == true &&
                    published != null &&
                    published["enabled"] != false,
                priceInr = priceInr,
                durationDays = durationDays,
                displayOrder = displayOrder,
                description = (source?.get("description") as? String) ?: initial.description,
                promotionalLabel = (source?.get("promotionalLabel") as? String) ?: initial.promotionalLabel,
                updatedAtMillis = updatedAtMillis,
                configurationStatus = derivedStatus,
                enabled = remoteEnabled ?: initial.enabled
            )
        }
        return GooglePlayBillingAppAdminModel(
            appId = app.id,
            appName = app.name,
            packageName = packageName,
            plans = editingPlans,
            isPublished = remote?.get("isPublished") == true,
            publishedVersion = (remote?.get("publishedVersion") as? Number)?.toInt() ?: 0,
            draftVersion = (remote?.get("draftVersion") as? Number)?.toInt() ?: 0
        )
    }

    private fun String.isPlaceholder(): Boolean = startsWith("<") && endsWith(">")

    private fun String.normalizedManifestValue(): String =
        trim().takeUnless { it == "null" || it.isPlaceholder() }.orEmpty()

    private fun <T> Result<T>.rethrowCancellation(): Result<T> {
        exceptionOrNull()?.let { error ->
            if (error is CancellationException) throw error
        }
        return this
    }
}
