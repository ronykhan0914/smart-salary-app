// তাকওয়া — সম্পূর্ণ আলাদা Native Android অ্যাপ (মালিক: আব্দুর রহিম খান)।
// মূল যৌথ অ্যাপ (:app / Smart Salary) অক্ষত; এই module তার কোনো কোড ব্যবহার করে না।
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}


android {
    namespace = "com.ronykhan.taqwa"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ronykhan.taqwa"
        minSdk = 24
        targetSdk = 35
        // তাকওয়ার নিজস্ব version ধারা: 1.0.1 থেকে শুরু, প্রতিটি প্রকাশে শেষের
        // serial এক বাড়ে (1.0.2, 1.0.3...)। Smart Salary-র serial/env এখানে নয়।
        // CI চাইলে TAQWA_VERSION_NAME / TAQWA_VERSION_CODE দিয়ে বসাতে পারে।
        versionCode = System.getenv("TAQWA_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("TAQWA_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.1"
        // Google লগইনের Web client ID (Firebase/Google Cloud console থেকে)।
        // খালি থাকলে অ্যাপে "Google লগইন এখনো সেটআপ হয়নি" বার্তা দেখাবে;
        // ভুয়া সাইন-ইন দেখানো হবে না।
        val googleWebClientId = System.getenv("TAQWA_GOOGLE_WEB_CLIENT_ID") ?: ""
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        // অ্যাপের ভাষা বাংলা (সঙ্গে ইংরেজি fallback); dependency-র অন্য
        // ভাষার resource APK-তে ঢুকবে না — আকার কম, সব ফোনে হালকা।
        resConfigs("bn", "en")
    }

    signingConfigs {
        // Smart Salary-র সঙ্গে একই secret নাম ও একই keystore (একই মালিক/ট্রেডমার্ক;
        // আলাদা applicationId-তে একই key বৈধ)। Env না থাকলে release unsigned।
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

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time (LocalDate/HijrahChronology ইত্যাদি) API 26+; minSdk 24
        // কার্যকর রাখতে core library desugaring — Android 7/7.1 (API 24-25)
        // ফোনে NoClassDefFoundError crash হবে না।
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }

}


dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // নামাজ/কাজা রেকর্ডের নিজস্ব Room ডাটাবেস (feature/data/TaqwaDatabase)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    // Google লগইন: Android-এর আসল Credential Manager ব্যবস্থা (হালকা; Play
    // services-এর উপর চলে, নিজস্ব সাইন-ইন স্ক্রিন বানানো হয় না)। Drive ব্যাকআপের
    // জন্য এখন কোনো ভারী Drive SDK নেওয়া হয়নি — Drive প্রবাহ নমুনা, আসল সংযোগ
    // OAuth client সেটআপের পর আলাদা ধাপে আসবে।
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // বাদ: ML Kit OCR (পে-স্লিপের কাজ, তাকওয়ায় নয়), Firebase/FCM (তাকওয়ার
    // নিজস্ব google-services.json না আসা পর্যন্ত নয়), material-icons-extended
    // (আইকন অনুমোদিত ডেমোর নিজস্ব vector drawable)।
    // নির্ভুল অবস্থান: FusedLocationProvider (feature/PreciseLocation)।
    // Play services না থাকলে একই engine LocationManager-এ fallback করে,
    // তাই সব ফোনেই চলে। সংস্করণ pinned।
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // ঐচ্ছিক অ্যাপ লক (ডিফল্ট বন্ধ): সিস্টেমের BiometricPrompt।
    // PIN hash/বিলম্ব নিজস্ব কোডে (feature/applock), ভারী SDK নয়।
    implementation("androidx.biometric:biometric:1.1.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
    testImplementation("junit:junit:4.13.2")
}
