package com.example.model

import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken

data class ApiPaymentConfigModel(
    val keyName: String,
    val keyValue: String,
    val category: String, // "GOOGLE_PLAY", "DATABASE", "CLOUDFLARE_CDN", "FIREBASE", "CUSTOM"
    val isSecret: Boolean = true,
    val description: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val updatedBy: String = "Admin"
)

object AdminApiPaymentConfigManager {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun getDefaultConfigs(): List<ApiPaymentConfigModel> = listOf(
        ApiPaymentConfigModel("DATABASE_URL", "https://android-apps-001-default-rtdb.asia-southeast1.firebasedatabase.app", "DATABASE", true, "Primary Firebase Realtime Database and Firestore endpoint"),
        ApiPaymentConfigModel("PUBLIC_ASSETS_URL", "https://app-cdn.learning-academy.in", "CLOUDFLARE_CDN", false, "Public Cloudflare CDN base URL for student assets"),
        ApiPaymentConfigModel("ASSETS_BUCKET", "learning-app-assets", "CLOUDFLARE_CDN", false, "Cloudflare R2 bucket for high-res images and posters"),
        ApiPaymentConfigModel("CONTENT_BUCKET", "learning-app-content", "CLOUDFLARE_CDN", false, "Cloudflare R2 bucket for syllabus and MCQ JSON datasets"),
        ApiPaymentConfigModel("DOCUMENTS_BUCKET", "learning-app-documents", "CLOUDFLARE_CDN", false, "Cloudflare R2 bucket for study notes and PDFs"),
        ApiPaymentConfigModel("FIREBASE_PROJECT_ID", "android-apps-001", "FIREBASE", false, "Primary Firebase project identifier"),
        ApiPaymentConfigModel("FIRESTORE_DATABASE_ID", "(default)", "FIREBASE", false, "Firestore database instance identifier"),
        ApiPaymentConfigModel("ADMIN_UID", "3XhAxWtS5tQcJsST6szBolzWNp42", "FIREBASE", true, "Verified Single Super Admin Firebase UID"),
        ApiPaymentConfigModel("ADMIN_EMAILS", "sobhadhanaraju2@gmail.com", "FIREBASE", false, "Authorized Admin Email address for panel entry"),
        ApiPaymentConfigModel("ADMIN_TENANT_ID", "APPSC-Group-2-ll5o9", "FIREBASE", false, "Identity Platform Multi-Tenant identifier")
    )
}
