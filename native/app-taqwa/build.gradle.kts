plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// তাকওয়া আলাদা অ্যাপের খোলস (Batch 1)।
// applicationId com.ronykhan.taqwa প্রস্তাবিত — মালিক আব্দুর রহিম খান (রনি)-র
// চূড়ান্ত নিশ্চিতকরণ বাকি; নিশ্চিত না হওয়া পর্যন্ত release প্রকাশ নয়।
// Splash অ্যানিমেশন/অডিও আলাদা কাজে চলছে — এই ব্যাচে ছোঁয়া হয়নি।
android {
    namespace = "com.ronykhan.taqwa.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ronykhan.taqwa"
        minSdk = 24
        targetSdk = 35
        // নতুন ধারা প্রস্তাব: 1.0.1 / code 1 থেকে শুরু, CI-তে
        // TAQWA_VERSION_NAME/TAQWA_VERSION_CODE দিয়ে বাড়বে। চূড়ান্ত সিদ্ধান্ত মালিকের।
        versionCode = System.getenv("TAQWA_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("TAQWA_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.1"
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
