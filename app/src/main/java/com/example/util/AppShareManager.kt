package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

enum class ShareChannel {
    NATIVE_CHOOSER,
    WHATSAPP,
    TELEGRAM,
    FACEBOOK,
    SMS,
    TWITTER_X,
    CLIPBOARD
}

/**
 * Enterprise-grade App Sharing & Deep-Link Utility for APPSC Exam Prep App.
 * Handles native Android share sheets, direct social app sharing (WhatsApp, Telegram, etc.),
 * official Google Play Store links, and deep-link generation.
 */
object AppShareManager {

    fun getApplicationId(context: Context? = null): String {
        val pkg = context?.packageName?.takeIf { it.isNotBlank() }
        if (pkg != null) return pkg
        val activePkg = com.example.data.SampleData.getActiveApp().packageName.takeIf { it.isNotBlank() }
        return activePkg ?: com.example.BuildConfig.APPLICATION_ID
    }

    fun getPlayStoreWebUrl(context: Context? = null): String =
        "https://play.google.com/store/apps/details?id=${getApplicationId(context)}"

    fun getPlayStoreMarketUri(context: Context? = null): String =
        "market://details?id=${getApplicationId(context)}"

    private fun resolveActiveAppName(appName: String?): String {
        val candidate = appName?.trim().orEmpty()
        if (candidate.isNotBlank() && candidate != "APPSC Group-2") return candidate
        return com.example.data.SampleData.getActiveApp().name.ifBlank { "Exam Prep Pro" }
    }

    /**
     * Generates a high-converting, professional invitation message tailored for competitive exam aspirants.
     */
    fun buildAppShareMessage(
        appName: String = com.example.data.SampleData.getActiveApp().name.ifBlank { "Exam Preparation" },
        context: Context? = null
    ): String {
        val resolvedName = resolveActiveAppName(appName)
        val region = com.example.data.SampleData.getActiveApp().region.ifBlank { "India" }
        val playUrl = getPlayStoreWebUrl(context)
        return """
            📚 *${resolvedName.uppercase()} Official Exam Preparation App* 🎯
            
            Accelerate your exam preparation with $region's premier study companion:
            
            ⭐ 10,000+ Topic-wise & Unit-wise MCQs with Detailed Solutions
            🏆 State-level Live Leaderboard & Real-time Ranks
            ⚡ 1v1 Speed Duel Quiz Arena (10-Q Sprint)
            📝 Full-Length Grand Mock Tests & Topic Practice
            📰 Daily Current Affairs & Daily Quiz Challenge
            📥 100% Offline Mode (Practice anywhere without internet)
            
            📲 *Download Free on Google Play Store:*
            $playUrl
            
            Join thousands of serious aspirants and secure your dream government post today! 🚀
        """.trimIndent()
    }

    /**
     * Generates a score/achievement sharing message for mock tests or speed duels.
     */
    fun buildScoreShareMessage(
        testTitle: String,
        score: Double,
        maxMarks: Double,
        accuracy: Double,
        appName: String = com.example.data.SampleData.getActiveApp().name.ifBlank { "Exam Prep" },
        context: Context? = null
    ): String {
        val resolvedName = resolveActiveAppName(appName)
        val playUrl = getPlayStoreWebUrl(context)
        val examTag = resolvedName.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "ExamPrep" }
        return """
            🎯 *I just completed: $testTitle* on $resolvedName!
            
            📊 My Performance:
            • Score: ${"%.2f".format(score)} / ${maxMarks.toInt()} Marks
            • Accuracy: ${"%.1f".format(accuracy)}%
            
            Can you beat my score? Download the app and take the test:
            $playUrl
            
            #$examTag #ExamPrep #CompetitiveExams
        """.trimIndent()
    }

    /**
     * Shares the app link using either a specific channel or the native Android system share sheet.
     */
    fun shareApp(
        context: Context,
        appName: String = com.example.data.SampleData.getActiveApp().name.ifBlank { "Exam Prep" },
        channel: ShareChannel = ShareChannel.NATIVE_CHOOSER
    ) {
        val resolvedName = resolveActiveAppName(appName)
        val shareText = buildAppShareMessage(resolvedName, context)
        val subject = "$resolvedName Preparation App - Free Download on Google Play"

        when (channel) {
            ShareChannel.NATIVE_CHOOSER -> launchNativeChooser(context, shareText, subject)
            ShareChannel.WHATSAPP -> shareToPackage(context, "com.whatsapp", shareText, subject)
            ShareChannel.TELEGRAM -> shareToPackage(context, "org.telegram.messenger", shareText, subject)
            ShareChannel.FACEBOOK -> launchNativeChooser(context, shareText, subject)
            ShareChannel.SMS -> shareViaSms(context, shareText)
            ShareChannel.TWITTER_X -> shareViaTwitter(context, shareText)
            ShareChannel.CLIPBOARD -> copyToClipboard(context, getPlayStoreWebUrl(context), "Play Store link copied to clipboard!")
        }
    }

    /**
     * Shares a candidate's mock test / speed duel score with the official Play Store link.
     */
    fun shareTestScore(
        context: Context,
        testTitle: String,
        score: Double,
        maxMarks: Double,
        accuracy: Double,
        appName: String = com.example.data.SampleData.getActiveApp().name.ifBlank { "Exam Prep" }
    ) {
        val resolvedName = resolveActiveAppName(appName)
        val shareText = buildScoreShareMessage(testTitle, score, maxMarks, accuracy, resolvedName, context)
        val subject = "My $resolvedName Test Score: $testTitle"
        launchNativeChooser(context, shareText, subject)
    }

    /**
     * Launches the native Android Share Sheet (`Intent.createChooser`).
     */
    fun launchNativeChooser(context: Context, shareText: String, subject: String) {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooserIntent = Intent.createChooser(sendIntent, "Share App via").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooserIntent)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Unable to open share sheet: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Direct share to a specific package with automatic fallback to native chooser if app is not installed.
     */
    private fun shareToPackage(context: Context, packageName: String, shareText: String, subject: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, shareText)
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Target package not installed or blocked; fallback gracefully to native chooser
            launchNativeChooser(context, shareText, subject)
        }
    }

    /**
     * Direct SMS intent.
     */
    private fun shareViaSms(context: Context, shareText: String) {
        try {
            val smsIntent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("smsto:")
                putExtra("sms_body", shareText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(smsIntent)
        } catch (e: Exception) {
            launchNativeChooser(context, shareText, "Share App via SMS")
        }
    }

    /**
     * Direct Twitter / X share via web or app.
     */
    private fun shareViaTwitter(context: Context, shareText: String) {
        try {
            val twitterUrl = "https://twitter.com/intent/tweet?text=${Uri.encode(shareText)}"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(twitterUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            launchNativeChooser(context, shareText, "Share App")
        }
    }

    /**
     * Directly opens the app's Google Play Store listing page.
     * Tries the `market://` URI first for a native store experience, falling back to HTTPS Web URL.
     */
    fun openPlayStore(context: Context) {
        try {
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse(getPlayStoreMarketUri(context))).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            context.startActivity(marketIntent)
        } catch (e: Exception) {
            // Google Play Store app not available on device or emulator, open in browser
            try {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(getPlayStoreWebUrl(context))).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            } catch (ex: Exception) {
                Toast.makeText(context, "Could not open Play Store: ${ex.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Copies the official link or custom text to clipboard with Toast confirmation.
     */
    fun copyToClipboard(context: Context, text: String, toastMessage: String = "Link copied to clipboard!") {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("App Share Link", text)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to copy link", Toast.LENGTH_SHORT).show()
        }
    }
}
