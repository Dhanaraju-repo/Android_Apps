package com.example.util

import com.example.BuildConfig
import org.json.JSONObject

object GooglePlayBillingConfig {
    fun getBasePlanId(planId: String, appId: String): String {
        val normalizedPlanId = planId.trim()
        val normalizedAppId = appId.trim()
        if (normalizedPlanId.isBlank() || normalizedAppId.isBlank()) return ""
        val raw = BuildConfig.GOOGLE_PLAY_BASE_PLAN_IDS_JSON.trim()
        if (raw.isBlank() || raw == "{}") return ""
        return try {
            val configured = JSONObject(raw)
            configured.optString("$normalizedAppId:$normalizedPlanId")
                .takeIf { it.isNotBlank() }
                ?: configured.optString(normalizedPlanId).trim()
        } catch (_: Exception) {
            ""
        }
    }
}
