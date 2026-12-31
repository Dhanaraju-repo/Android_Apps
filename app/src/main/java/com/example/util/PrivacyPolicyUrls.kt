package com.example.util

object PrivacyPolicyUrls {
    const val BASE_URL = "https://privacy.learning-academy.in/privacy"
    private val appIdPattern = Regex("^[a-z0-9]+(?:-[a-z0-9]+)*$")

    fun forApp(appId: String): String? =
        appId.takeIf(appIdPattern::matches)?.let { "$BASE_URL/$it" }
}
