plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val paymentsApiBaseUrl = providers.gradleProperty("paymentsApiBaseUrl")
    .orElse("http://10.0.2.2:3000")
    .get()
    .trimEnd('/')

android {
    namespace = "com.example.androidpayments"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.androidpayments"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "PAYMENTS_API_BASE_URL", "\"$paymentsApiBaseUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            manifestPlaceholders["usesCleartextTraffic"] = "true"
        }
        release {
            isMinifyEnabled = false
            manifestPlaceholders["usesCleartextTraffic"] = "false"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.razorpay:checkout:1.6.41")
    implementation("com.cashfree.pg:api:2.8.1")
}
