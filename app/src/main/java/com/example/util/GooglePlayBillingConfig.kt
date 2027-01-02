package com.example.util

import android.util.Log
import com.example.BuildConfig
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class GooglePlayPlanConfiguration(
    val appId: String,
    val packageName: String,
    val planId: String,
    val productId: String,
    val basePlanId: String,
    val offerId: String = "",
    val productIdVerified: Boolean = false,
    val basePlanIdVerified: Boolean = false,
    val offerIdVerified: Boolean = false,
    val pricingTier: String = "",
    val billingPeriod: String = "",
    val priceInr: Int = 0,
    val productIdReference: String = "",
    val basePlanIdReference: String = "",
    val planType: String = "PREPAID",
    val autoRenewal: Boolean = false,
    val allowPrepaidExtension: Boolean = false,
    val mustRepurchaseAfterExpiry: Boolean = true,
    val countryAvailability: String = "IN",
    val currency: String = "INR",
    val consoleAction: String = "",
    val configurationStatus: String = "NOT_CONFIGURED",
    val enabled: Boolean = false,
    val publishedEnabled: Boolean = false,
    val description: String = "",
    val promotionalLabel: String = "",
    val durationDays: Int = 0,
    val displayOrder: Int = 0,
    val updatedAtMillis: Long = 0L,
    val manifestProductId: String = "",
    val manifestBasePlanId: String = ""
)

data class GooglePlayPriceExpectation(
    val amountRupees: Int,
    val currencyCode: String
)

data class GooglePlayPlanPriceQuote(
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val currencyCode: String,
    val offerToken: String,
    val matchesConfiguredPrice: Boolean
)

internal data class GooglePlayOfferPriceCandidate(
    val basePlanId: String,
    val offerId: String,
    val offerToken: String,
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val currencyCode: String
)

internal fun resolveGooglePlayPlanPrice(
    expectedProductId: String,
    actualProductId: String,
    expectedBasePlanId: String,
    expectedOfferId: String,
    expectation: GooglePlayPriceExpectation,
    offers: List<GooglePlayOfferPriceCandidate>
): GooglePlayPlanPriceQuote? {
    if (expectedProductId != actualProductId) return null
    val offer = offers.firstOrNull {
        it.basePlanId == expectedBasePlanId && it.offerId == expectedOfferId
    } ?: return null
    if (
        offer.offerToken.isBlank() ||
        offer.formattedPrice.isBlank() ||
        offer.priceAmountMicros <= 0 ||
        offer.currencyCode.isBlank()
    ) {
        return null
    }

    return GooglePlayPlanPriceQuote(
        formattedPrice = offer.formattedPrice,
        priceAmountMicros = offer.priceAmountMicros,
        currencyCode = offer.currencyCode,
        offerToken = offer.offerToken,
        matchesConfiguredPrice = expectation.amountRupees > 0 &&
            expectation.currencyCode == offer.currencyCode &&
            expectation.amountRupees.toLong() * 1_000_000L == offer.priceAmountMicros
    )
}

object GooglePlayBillingConfig {
    private const val TAG = "GooglePlayBillingConfig"
    private const val CONFIG_DOCUMENT_PREFIX = "google_play_billing__"
    val supportedPlanIds = setOf("1_month", "3_months", "6_months", "12_months")

    suspend fun getPublishedPlanConfiguration(
        planId: String,
        appId: String
    ): Result<GooglePlayPlanConfiguration> {
        val normalizedPlanId = planId.trim()
        if (normalizedPlanId.isBlank()) {
            return Result.failure(IllegalArgumentException("Google Play plan ID is empty."))
        }
        val appPlans = getPublishedAppConfiguration(appId)
            .getOrElse { return Result.failure(it) }
        return appPlans[normalizedPlanId]?.let { Result.success(it) }
            ?: Result.failure(
                IllegalArgumentException(
                    "Google Play plan '$normalizedPlanId' is not published for app '${BuildConfig.APP_ID}'."
                )
            )
    }

    suspend fun getPublishedPlanConfigurations(
        appId: String
    ): Result<Map<String, GooglePlayPlanConfiguration>> =
        getPublishedAppConfiguration(appId)

    suspend fun getPublishedPlanIdForProductId(
        productId: String,
        appId: String
    ): Result<String> {
        val normalizedProductId = productId.trim()
        if (normalizedProductId.isBlank()) {
            return Result.failure(IllegalArgumentException("Google Play product ID is empty."))
        }
        val appPlans = getPublishedAppConfiguration(appId)
            .getOrElse { return Result.failure(it) }
        return appPlans.values.firstOrNull { it.productId == normalizedProductId }
            ?.let { Result.success(it.planId) }
            ?: Result.failure(
                IllegalArgumentException(
                    "Product ID '$normalizedProductId' is not published for app '${BuildConfig.APP_ID}'."
                )
            )
    }

    private suspend fun getPublishedAppConfiguration(
        appId: String
    ): Result<Map<String, GooglePlayPlanConfiguration>> {
        val requestedAppId = appId.trim()
        if (requestedAppId != BuildConfig.APP_ID) {
            return Result.failure(
                IllegalArgumentException(
                    "Google Play billing configuration is scoped to '${BuildConfig.APP_ID}', " +
                        "not requested app '$requestedAppId'."
                )
            )
        }
        val remoteResult = try {
            val snapshot = FirebaseSyncManager.firestore
                .collection("global_admin_configs")
                .document("$CONFIG_DOCUMENT_PREFIX$requestedAppId")
                .get()
                .await()
            val document = snapshot.data
            if (document == null) {
                Result.failure(
                    IllegalStateException(
                        "Google Play billing is not published for app '$requestedAppId'."
                    )
                )
            } else {
                resolvePublishedAppConfiguration(
                    document = document,
                    expectedAppId = BuildConfig.APP_ID,
                    expectedPackageName = BuildConfig.APPLICATION_ID,
                    onInvalidPlan = { Log.e(TAG, it) }
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            Result.failure(
                IllegalStateException(
                    "Unable to load the published Google Play billing configuration for '$requestedAppId'.",
                    exception
                )
            )
        }

        if (remoteResult.isSuccess) {
            return remoteResult
        }

        val fallbackResult = resolveVerifiedFallbackConfiguration(
            rawConfig = BuildConfig.GOOGLE_PLAY_BILLING_CONFIG_JSON,
            requestedAppId = requestedAppId,
            expectedAppId = BuildConfig.APP_ID,
            expectedPackageName = BuildConfig.APPLICATION_ID
        )
        if (fallbackResult.isSuccess) {
            Log.w(
                TAG,
                "Firestore published billing config unavailable for '$requestedAppId' " +
                    "(${remoteResult.exceptionOrNull()?.message}); using verified embedded config."
            )
            return fallbackResult
        }
        return remoteResult
    }

    internal fun resolveVerifiedFallbackConfiguration(
        rawConfig: String,
        requestedAppId: String,
        expectedAppId: String,
        expectedPackageName: String
    ): Result<Map<String, GooglePlayPlanConfiguration>> {
        val parsed = parseAppConfiguration(
            rawConfig = rawConfig,
            requestedAppId = requestedAppId,
            expectedAppId = expectedAppId,
            expectedPackageName = expectedPackageName
        ).getOrElse { return Result.failure(it) }

        val verifiedPlans = parsed.filterValues { plan ->
            plan.planId in supportedPlanIds &&
                plan.enabled &&
                plan.productId.isNotBlank() &&
                !plan.productId.isPlaceholder() &&
                plan.basePlanId.isNotBlank() &&
                !plan.basePlanId.isPlaceholder() &&
                plan.productIdVerified &&
                plan.basePlanIdVerified &&
                (plan.offerId.isBlank() || plan.offerIdVerified) &&
                plan.configurationStatus == "VERIFIED AGAINST PLAY CONSOLE"
        }
        if (verifiedPlans.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    "No Play-Console-verified embedded plans are available for '$expectedAppId'."
                )
            )
        }
        return Result.success(verifiedPlans)
    }

    internal fun resolvePublishedPlanConfiguration(
        document: Map<*, *>,
        expectedAppId: String,
        expectedPackageName: String,
        planId: String
    ): Result<GooglePlayPlanConfiguration> {
        val plans = resolvePublishedAppConfiguration(
            document = document,
            expectedAppId = expectedAppId,
            expectedPackageName = expectedPackageName
        ).getOrElse { return Result.failure(it) }
        return plans[planId.trim()]?.let { Result.success(it) }
            ?: Result.failure(
                IllegalArgumentException(
                    "Google Play plan '${planId.trim()}' is not published for app '$expectedAppId'."
                )
            )
    }

    internal fun resolvePublishedPlanIdForProductId(
        document: Map<*, *>,
        expectedAppId: String,
        expectedPackageName: String,
        productId: String
    ): Result<String> {
        val appPlans = resolvePublishedAppConfiguration(
            document = document,
            expectedAppId = expectedAppId,
            expectedPackageName = expectedPackageName
        ).getOrElse { return Result.failure(it) }
        val normalizedProductId = productId.trim()
        if (normalizedProductId.isBlank()) {
            return Result.failure(IllegalArgumentException("Google Play product ID is empty."))
        }
        return appPlans.values.firstOrNull { it.productId == normalizedProductId }
            ?.let { Result.success(it.planId) }
            ?: Result.failure(
                IllegalArgumentException(
                    "Product ID '$normalizedProductId' is not published for app '$expectedAppId'."
                )
            )
    }

    private fun resolvePublishedAppConfiguration(
        document: Map<*, *>,
        expectedAppId: String,
        expectedPackageName: String,
        onInvalidPlan: (String) -> Unit = {}
    ): Result<Map<String, GooglePlayPlanConfiguration>> {
        if (
            document["configType"] != "google_play_billing" ||
            document["appId"] != expectedAppId ||
            document["packageName"] != expectedPackageName
        ) {
            return Result.failure(
                IllegalStateException(
                    "Published Google Play billing identity does not match app '$expectedAppId' " +
                        "and package '$expectedPackageName'."
                )
            )
        }
        if (document["isPublished"] != true) {
            return Result.failure(
                IllegalStateException("Google Play billing is not published for app '$expectedAppId'.")
            )
        }
        val rawPlans = document["publishedPlans"] as? Map<*, *>
            ?: return Result.failure(
                IllegalStateException("Published Google Play billing config is missing its plans.")
            )
        val plans = linkedMapOf<String, GooglePlayPlanConfiguration>()
        val invalidPlanMessages = mutableListOf<String>()
        rawPlans.forEach { (rawPlanId, rawPlanValue) ->
            val planId = rawPlanId as? String
            if (planId == null) {
                invalidPlanMessages += "Published plan ID is not a string."
                return@forEach
            }
            if (planId !in supportedPlanIds) {
                invalidPlanMessages += "Unsupported published Google Play plan '$planId'."
                return@forEach
            }
            val values = rawPlanValue as? Map<*, *>
            if (values == null) {
                invalidPlanMessages += "Published Google Play plan '$planId' is invalid."
                return@forEach
            }
            if (values["enabled"] == false) return@forEach
            val productId = (values["productId"] as? String)?.trim().orEmpty()
            val basePlanId = (values["basePlanId"] as? String)?.trim().orEmpty()
            val offerId = (values["offerId"] as? String)?.trim().orEmpty()
            if (productId.isBlank() || productId.isPlaceholder()) {
                invalidPlanMessages += "Published Product ID is missing for '$expectedAppId:$planId'."
                return@forEach
            }
            if (basePlanId.isBlank() || basePlanId.isPlaceholder()) {
                invalidPlanMessages += "Published Base Plan ID is missing for '$expectedAppId:$planId'."
                return@forEach
            }
            if (
                values["productIdVerified"] != true ||
                values["basePlanIdVerified"] != true ||
                (offerId.isNotBlank() && values["offerIdVerified"] != true)
            ) {
                invalidPlanMessages +=
                    "Google Play identifiers are not server-verified for '$expectedAppId:$planId'."
                return@forEach
            }
            plans[planId] = GooglePlayPlanConfiguration(
                appId = expectedAppId,
                packageName = expectedPackageName,
                planId = planId,
                productId = productId,
                basePlanId = basePlanId,
                offerId = offerId,
                productIdVerified = true,
                basePlanIdVerified = true,
                offerIdVerified = true,
                configurationStatus = "VERIFIED AGAINST PLAY CONSOLE",
                enabled = true,
                publishedEnabled = true
            )
        }
        invalidPlanMessages.forEach(onInvalidPlan)
        if (plans.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    invalidPlanMessages.firstOrNull()
                        ?: "Published Google Play config for '$expectedAppId' has no active plans."
                )
            )
        }
        return Result.success(plans)
    }

    fun getPlanConfiguration(planId: String, appId: String): Result<GooglePlayPlanConfiguration> =
        resolvePlanConfiguration(
            rawConfig = BuildConfig.GOOGLE_PLAY_BILLING_CONFIG_JSON,
            requestedAppId = appId,
            expectedAppId = BuildConfig.APP_ID,
            expectedPackageName = BuildConfig.APPLICATION_ID,
            requestedPlanId = planId
        )

    fun getPlanIdForProductId(productId: String, appId: String): Result<String> {
        return resolvePlanIdForProductId(
            rawConfig = BuildConfig.GOOGLE_PLAY_BILLING_CONFIG_JSON,
            requestedAppId = appId,
            expectedAppId = BuildConfig.APP_ID,
            expectedPackageName = BuildConfig.APPLICATION_ID,
            productId = productId
        )
    }

    internal fun resolvePlanIdForProductId(
        rawConfig: String,
        requestedAppId: String,
        expectedAppId: String,
        expectedPackageName: String,
        productId: String
    ): Result<String> {
        val normalizedProductId = productId.trim()
        if (normalizedProductId.isBlank()) {
            return Result.failure(IllegalArgumentException("Google Play product ID is empty."))
        }
        val appPlans = parseAppConfiguration(
            rawConfig = rawConfig,
            requestedAppId = requestedAppId,
            expectedAppId = expectedAppId,
            expectedPackageName = expectedPackageName
        ).getOrElse { return Result.failure(it) }
        val matchedPlan = appPlans.values.firstOrNull {
            it.productId == normalizedProductId && !it.productId.isPlaceholder()
        }
        return matchedPlan?.let { Result.success(it.planId) }
            ?: Result.failure(
                IllegalArgumentException(
                    "Product ID '$normalizedProductId' is not configured for app '$expectedAppId'."
                )
            )
    }

    internal fun resolvePlanConfiguration(
        rawConfig: String,
        requestedAppId: String,
        expectedAppId: String,
        expectedPackageName: String,
        requestedPlanId: String
    ): Result<GooglePlayPlanConfiguration> {
        val normalizedPlanId = requestedPlanId.trim()
        if (normalizedPlanId.isBlank()) {
            return Result.failure(IllegalArgumentException("Google Play plan ID is empty."))
        }
        val plans = parseAppConfiguration(
            rawConfig = rawConfig,
            requestedAppId = requestedAppId,
            expectedAppId = expectedAppId,
            expectedPackageName = expectedPackageName
        ).getOrElse { return Result.failure(it) }
        val plan = plans[normalizedPlanId]
            ?: return Result.failure(
                IllegalArgumentException(
                    "Google Play plan '$normalizedPlanId' is not configured for app '$expectedAppId'."
                )
            )
        if (plan.productId.isBlank() || plan.productId.isPlaceholder()) {
            return Result.failure(
                IllegalStateException(
                    "Google Play Product ID is missing or unverified for app '$expectedAppId', " +
                        "plan '$normalizedPlanId' in config/google-play-billing.json."
                )
            )
        }
        if (plan.basePlanId.isBlank() || plan.basePlanId.isPlaceholder()) {
            return Result.failure(
                IllegalStateException(
                    "Google Play Base Plan ID is missing or unverified for app '$expectedAppId', " +
                        "plan '$normalizedPlanId' in config/google-play-billing.json."
                )
            )
        }
        return Result.success(plan)
    }

    internal fun parseAppConfiguration(
        rawConfig: String,
        requestedAppId: String,
        expectedAppId: String,
        expectedPackageName: String
    ): Result<Map<String, GooglePlayPlanConfiguration>> {
        val normalizedRequestedAppId = requestedAppId.trim()
        if (normalizedRequestedAppId != expectedAppId) {
            return Result.failure(
                IllegalArgumentException(
                    "Google Play billing configuration is scoped to '$expectedAppId', " +
                        "not requested app '$normalizedRequestedAppId'."
                )
            )
        }
        if (expectedAppId.isBlank() || expectedPackageName.isBlank()) {
            return Result.failure(
                IllegalStateException("The app ID or package name in BuildConfig is empty.")
            )
        }

        return try {
            val appConfig = JsonParser.parseString(rawConfig).asJsonObject
            val configuredAppId = appConfig.requiredString("appId")
                ?: return Result.failure(IllegalStateException("App-scoped billing config is missing appId."))
            val configuredPackageName = appConfig.requiredString("packageName")
                ?: return Result.failure(
                    IllegalStateException("App-scoped billing config is missing packageName.")
                )
            if (configuredAppId != expectedAppId) {
                return Result.failure(
                    IllegalStateException(
                        "Billing config app ID '$configuredAppId' does not match APK app ID '$expectedAppId'."
                    )
                )
            }
            if (configuredPackageName != expectedPackageName) {
                return Result.failure(
                    IllegalStateException(
                        "Billing config package '$configuredPackageName' does not match APK package " +
                            "'$expectedPackageName'."
                    )
                )
            }

            val plansJson = appConfig.get("plans")
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?: return Result.failure(IllegalStateException("App-scoped billing config is missing plans."))
            val plans = linkedMapOf<String, GooglePlayPlanConfiguration>()
            plansJson.entrySet().forEach { (planId, rawPlan) ->
                val planJson = rawPlan.takeIf { it.isJsonObject }?.asJsonObject
                    ?: return Result.failure(
                        IllegalStateException("Billing config for plan '$planId' must be an object.")
                    )
                plans[planId] = GooglePlayPlanConfiguration(
                    appId = configuredAppId,
                    packageName = configuredPackageName,
                    planId = planId,
                    productId = planJson.requiredString("productId").orEmpty(),
                    basePlanId = planJson.requiredString("basePlanId").orEmpty(),
                    offerId = planJson.requiredString("offerId").orEmpty(),
                    productIdVerified = planJson.optionalBoolean("productIdVerified") ?: false,
                    basePlanIdVerified = planJson.optionalBoolean("basePlanIdVerified") ?: false,
                    offerIdVerified = planJson.optionalBoolean("offerIdVerified") ?: false,
                    billingPeriod = planJson.requiredString("billingPeriod").orEmpty(),
                    productIdReference = planJson.requiredString("productIdReference").orEmpty(),
                    basePlanIdReference = planJson.requiredString("basePlanIdReference").orEmpty(),
                    configurationStatus = planJson.requiredString("configurationStatus")
                        ?: "NOT_CONFIGURED",
                    consoleAction = planJson.requiredString("consoleAction").orEmpty(),
                    enabled = planJson.optionalBoolean("enabled") ?: false
                )
            }
            Result.success(plans)
        } catch (exception: Exception) {
            Result.failure(
                IllegalArgumentException("Unable to parse app-scoped Google Play billing configuration.", exception)
            )
        }
    }

    private fun JsonObject.requiredString(name: String): String? {
        val value = get(name) ?: return null
        return value.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString
            ?.trim()
    }

    private fun JsonObject.optionalBoolean(name: String): Boolean? {
        val value = get(name) ?: return null
        return value.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }
            ?.asBoolean
    }

    private fun String.isPlaceholder(): Boolean =
        startsWith("<") && endsWith(">")
}
