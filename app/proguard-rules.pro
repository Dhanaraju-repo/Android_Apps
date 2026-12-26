# Disable R8 aggressive optimization passes to prevent build hangs and multi-hour release stalls
-dontoptimize

# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Preserve line numbers and source file names for readable release crash stack traces
-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Razorpay Checkout ProGuard Rules
-keepattributes *Annotation*
-dontwarn com.razorpay.**
-keep class com.razorpay.** {*;}
-optimizations !class/marking/final
-keepclasseswithmembers class * {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keepclasseswithmembers class * {
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Cashfree Payment Gateway Rules
-dontwarn com.cashfree.pg.**
-keep class com.cashfree.pg.** { *; }

# Google Play Billing Rules
-keep class com.android.billingclient.api.** { *; }

# Kotlin Metadata (required for Kotlin reflection, Gson/Moshi default values, and Room)
-keep class kotlin.Metadata { *; }

# Firebase, Firestore, App Check & App Model Serialization Rules
-keepattributes Signature, InnerClasses, EnclosingMethod
-keep class com.google.firebase.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.example.model.** { *; }
-keep class com.example.data.** { *; }
-keep class com.example.db.** { *; }
-keep class com.example.repository.** { *; }
-keep class com.example.service.** { *; }
-keep class com.example.voice.** { *; }
-keep class com.example.util.** { *; }
-keep class com.example.ui.theme.LuxuryFontConfig { *; }
-keep class com.example.ui.screens.AdminContactSettings { *; }
-keep class com.example.ui.screens.DocSection { *; }

# AndroidX Room, Startup & Credentials / Google One Tap
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class androidx.startup.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**

# Google Mobile Ads (AdMob) & UMP Consent SDK
-keep class com.google.android.gms.ads.** { *; }
-keep class com.google.android.ump.** { *; }
-dontwarn com.google.android.gms.ads.**
-dontwarn com.google.android.ump.**

# Retrofit, OkHttp, Moshi & Gson Rules
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keep class retrofit2.** { *; }
-keep class com.google.gson.** { *; }
-keep class com.google.gson.annotations.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken { *; }
-keep class com.squareup.moshi.** { *; }

# Kotlinx Serialization Rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

