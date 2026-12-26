package com.example.model

import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken

data class ApiPaymentConfigModel(
    val keyName: String,
    val keyValue: String,
    val category: String, // "CASHFREE", "DATABASE", "RAZORPAY", "CLOUDFLARE_CDN", "FIREBASE", "CUSTOM"
    val isSecret: Boolean = true,
    val description: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val updatedBy: String = "Admin"
)

object AdminApiPaymentConfigManager {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun getDefaultConfigs(): List<ApiPaymentConfigModel> = listOf(
        ApiPaymentConfigModel("CASHFREE_APP_ID", "cf_app_default_live_9921", "CASHFREE", true, "Cashfree live application identifier"),
        ApiPaymentConfigModel("CASHFREE_ENV", "production", "CASHFREE", false, "Cashfree environment mode (production/sandbox)"),
        // Server signing secrets must be provisioned by a trusted backend, never bundled in the client.
        ApiPaymentConfigModel("CASHFREE_SECRET_KEY", "", "CASHFREE", true, "Cashfree secret API signing key"),
        ApiPaymentConfigModel("DATABASE_URL", "https://android-apps-001-default-rtdb.asia-southeast1.firebasedatabase.app", "DATABASE", true, "Primary Firebase Realtime Database and Firestore endpoint"),
        ApiPaymentConfigModel("RAZORPAY_KEY_ID", "rzp_live_appsc_group2_live_k8", "RAZORPAY", true, "Razorpay public order and payment key identifier"),
        ApiPaymentConfigModel("RAZORPAY_KEY_SECRET", "", "RAZORPAY", true, "Razorpay secure checkout secret signing key"),
        ApiPaymentConfigModel("RAZORPAY_WEBHOOK_SECRET", "", "RAZORPAY", true, "Razorpay webhook signature verification secret"),
        ApiPaymentConfigModel("PUBLIC_ASSETS_URL", "https://app-cdn.learning-academy.in", "CLOUDFLARE_CDN", false, "Public Cloudflare CDN base URL for student assets"),
        ApiPaymentConfigModel("ASSETS_BUCKET", "learning-app-assets", "CLOUDFLARE_CDN", false, "Cloudflare R2 bucket for high-res images and posters"),
        ApiPaymentConfigModel("CONTENT_BUCKET", "learning-app-content", "CLOUDFLARE_CDN", false, "Cloudflare R2 bucket for syllabus and MCQ JSON datasets"),
        ApiPaymentConfigModel("DOCUMENTS_BUCKET", "learning-app-documents", "CLOUDFLARE_CDN", false, "Cloudflare R2 bucket for study notes and PDFs"),
        ApiPaymentConfigModel("FIREBASE_PROJECT_ID", "android-apps-001", "FIREBASE", false, "Primary Firebase project identifier"),
        ApiPaymentConfigModel("FIRESTORE_DATABASE_ID", "(default)", "FIREBASE", false, "Firestore database instance identifier"),
        ApiPaymentConfigModel("ADMIN_UID", "l84p4obIBTTo6LbpyMZRG0x4HWe2", "FIREBASE", true, "Verified Single Super Admin Firebase UID"),
        ApiPaymentConfigModel("ADMIN_EMAILS", "sobhadhanaraju2@gmail.com", "FIREBASE", false, "Authorized Admin Email address for panel entry"),
        ApiPaymentConfigModel("ADMIN_TENANT_ID", "APPSC-Group-2-ll5o9", "FIREBASE", false, "Identity Platform Multi-Tenant identifier")
    )
}
