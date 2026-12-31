plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
android {
    namespace = "com.ronykhan.smart.salary"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ronykhan.smart.salary"
        minSdk = 24
        targetSdk = 35
        // Release builds set NATIVE_VERSION_CODE/NATIVE_VERSION_NAME in CI so the
        // signed APK upgrades the installed app, keeping the existing version serial.
        // Default = installed 1.0.2643-এর পরের serial, যাতে CI env ছাড়া build-ও
        // আপডেট হিসেবে ইনস্টল হয়। Signing identity অপরিবর্তিত (নিচে)।
        versionCode = System.getenv("NATIVE_VERSION_CODE")?.toIntOrNull() ?: 2645
        versionName = System.getenv("NATIVE_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.2644"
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
            // R8: material-icons-extended-এর হাজারো অব্যবহৃত আইকন (মাত্র ৮টি
            // ব্যবহৃত) ও অন্যান্য মৃত কোড বাদ যাবে — APK 11.5MB থেকে অনেক কমবে,
            // startup/মেমরিও হালকা হবে। shrinkResources অব্যবহৃত res বাদ দেয়
            // (splash অডিও res/raw/keep.xml দিয়ে রক্ষা করা)।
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
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    testImplementation("junit:junit:4.13.2")
}
