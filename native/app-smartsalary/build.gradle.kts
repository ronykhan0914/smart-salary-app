plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Smart Salary আলাদা অ্যাপের খোলস (Batch 1)। applicationId ও signing ধারাবাহিকতা
// বিদ্যমান :app-এর হুবহু, যাতে ইনস্টল করা অ্যাপের উপর আপডেট পথ খোলা থাকে।
// ফিচার এখনো :app-এই চলমান; এই মডিউলে শুধু navigation খোলস + About।
android {
    namespace = "com.ronykhan.smartsalary.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ronykhan.smart.salary"
        minSdk = 24
        targetSdk = 35
        // বিদ্যমান serial ধারা অক্ষত: পরের serial >= 2654 (1.0.2654 / code 2655),
        // CI-তে NATIVE_VERSION_NAME/NATIVE_VERSION_CODE-ই authoritative (:app-এর মতো)।
        versionCode = System.getenv("NATIVE_VERSION_CODE")?.toIntOrNull() ?: 2655
        versionName = System.getenv("NATIVE_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.2654"
    }
    signingConfigs {
        create("stableRelease") {
            val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (!System.getenv("ANDROID_KEYSTORE_PATH").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("stableRelease")
            }
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation(project(":core-brand"))
    testImplementation("junit:junit:4.13.2")
}
