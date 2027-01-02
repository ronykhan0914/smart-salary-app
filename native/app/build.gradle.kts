import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.util.ArrayList
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
// FCM চালু হতে native/app/google-services.json লাগবে (Firebase console থেকে,
// package com.ronykhan.smart.salary)। ফাইল বসালেই plugin apply হবে;
// ফাইল না থাকলে build চলবে, FirebaseApp init হবে না এবং push কোড
// নিজে থেকে নিষ্ক্রিয় থাকবে (PushNotifications-এ guard আছে)।
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}
// --- Base64 asset decode (Batch 1 parity: মূল লোগো/splash প্রতিকৃতি) --------
// GitHub connector দিয়ে binary push হয় না, তাই মূল ছবি assets-src/*.b64
// (UTF-8 text) থাকে; build-এর আগে decode করে generated res-এ বসে এবং
// SHA-256 মিলিয়ে যাচাই হয় — hash না মিললে build fail।
// নামে "__" = ফোল্ডার বিভাজক: res__drawable-nodpi__smart_salary_logo.png.b64
val parityAssetsSrcDir = file("assets-src")
val parityGeneratedResDir = file("build/generated/parityRes")
val parityGeneratedAssetsDir = file("build/generated/parityAssets")
// বাংলা OCR মডেল (tessdata_fast 4.1.0 ben.traineddata, Apache-2.0):
// assets-src/*.b64 থেকে decode হয়ে assets/tessdata/ben.traineddata হয়।
val parityAssetFileHashes = mapOf(
    "tessdata/ben.traineddata" to "31163084c279aaebd376216f0c3d5c17ad4b5fee8db49dae79c20000b5de5964"
)
val parityAssetHashes = mapOf(
    "drawable-nodpi/ic_launcher_foreground.png" to "7cde54c75652ce2192388269910bd1648ef113bef8ff7c66de06c07857726aae",
    "drawable-nodpi/smart_salary_logo.png" to "7b047463716f1c5ec26baa936a3ab608dc28aa2584bfaae6f4233f8f61816e32",
    "drawable-nodpi/splash_portrait.png" to "407551489e81dd8fc80f455afa0f60b402f466131dd6f6b8f3bd793d7f72330e",
    "mipmap-hdpi/ic_launcher.png" to "adaed107768eec4518a981035c86a2111c46ccf5788052f740048d4df6f0c4d2",
    "mipmap-hdpi/ic_launcher_round.png" to "843ab9568ecd88a0770ce480dd73a52269ba48d9211a488a5e6a3e224261f5d7",
    "mipmap-mdpi/ic_launcher.png" to "62b8c74eac871d42cfc2c7cc97e066e3723e9f7979ec142190bf609acb09d853",
    "mipmap-mdpi/ic_launcher_round.png" to "2069d4ba977e6de9170f714306eb3ac9ed51edcb2493213617030ed236e4c243",
    "mipmap-xhdpi/ic_launcher.png" to "bbfb20dc7c8bc4747438fa958989f9bf38551bef4d9f85e32f3b398936ad8fa8",
    "mipmap-xhdpi/ic_launcher_round.png" to "0ac1bed672ff024682d495ccbf89615a496093f4187a9a51c7b161d839a1b65c",
    "mipmap-xxhdpi/ic_launcher.png" to "5017917249a549e6d7c4a31a7ac2ddbf393183a37b8881b98c9375f26178d5ad",
    "mipmap-xxhdpi/ic_launcher_round.png" to "334776a85f76ea189df2be7f7635a9f9917e632dcca0d76e94a70f28f7ada00b",
    "mipmap-xxxhdpi/ic_launcher.png" to "10e035983fe4ed517d1910262cb763dbe439b49ba6a192f2791903688f78540e",
    "mipmap-xxxhdpi/ic_launcher_round.png" to "aad0bfe34a12a3133349ca8404b721f18af11edaa361951907bc0968160e8adc"
)
val decodeParityAssets by tasks.registering {
    inputs.dir(parityAssetsSrcDir)
    outputs.dir(parityGeneratedResDir)
    outputs.dir(parityGeneratedAssetsDir)
    val srcDir = parityAssetsSrcDir
    val outDir = parityGeneratedResDir
    val assetsOutDir = parityGeneratedAssetsDir
    val hashes = parityAssetHashes
    val assetHashes = parityAssetFileHashes
    doLast {
        if (outDir.exists()) outDir.deleteRecursively()
        if (assetsOutDir.exists()) assetsOutDir.deleteRecursively()
        val allFiles = srcDir.listFiles()
            ?: throw IllegalStateException("assets-src folder not found: " + srcDir.path)
        val seen = ArrayList<String>()
        for (f in allFiles) {
            if (f.isFile && f.name.endsWith(".b64")) {
                val noExt = f.name.substring(0, f.name.length - 4)
                val isAsset = noExt.startsWith("assets__")
                val noPrefix = when {
                    noExt.startsWith("res__") -> noExt.substring(5)
                    isAsset -> noExt.substring(8)
                    else -> noExt
                }
                val rel = noPrefix.replace("__", "/")
                val expected = (if (isAsset) assetHashes else hashes)[rel]
                    ?: throw IllegalStateException("Unknown asset: " + f.name + " -> " + rel)
                val text = String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)
                val bytes = Base64.getMimeDecoder().decode(text)
                val hex = MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString("") { "%02x".format(it) }
                if (hex != expected) throw IllegalStateException(
                    "Asset hash mismatch: " + rel + " (expected " + expected + ", got " + hex + ")")
                val target = File(if (isAsset) assetsOutDir else outDir, rel)
                target.parentFile?.mkdirs()
                Files.write(target.toPath(), bytes)
                seen.add(rel)
            }
        }
        for (key in hashes.keys) if (!seen.contains(key))
            throw IllegalStateException("Missing asset in assets-src: " + key)
        for (key in assetHashes.keys) if (!seen.contains(key))
            throw IllegalStateException("Missing asset in assets-src: " + key)
    }
}

android {
    namespace = "com.ronykhan.smart.salary"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ronykhan.smart.salary"
        minSdk = 24
        targetSdk = 35
        // Unified version serial rule: versionName 1.0.S, versionCode S
        // (প্রকাশিত 1.0.2655/code 2655 ও 1.0.2656/code 2656 হুবহু এই নিয়মে)।
        // সর্বশেষ প্রকাশিত serial 2656 (2027-01-02), তাই CI env ছাড়া
        // default = পরের serial 2657 — প্রকাশিত সংস্করণের নিচে নয়।
        // Release builds CI env দিয়ে মান বসায়; সেটাই authoritative।
        // Signing identity অপরিবর্তিত (নিচে)।
        versionCode = System.getenv("NATIVE_VERSION_CODE")?.toIntOrNull() ?: 2657
        versionName = System.getenv("NATIVE_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.2657"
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
    sourceSets["main"].res.srcDir(parityGeneratedResDir)
    sourceSets["main"].assets.srcDir(parityGeneratedAssetsDir)
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class:1.3.1")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    // পে-স্লিপ OCR: ML Kit Text Recognition v2, bundled model — ছবি
    // ফোনেই পড়া হয়, ইন্টারনেট লাগে না (মূল Tesseract.js-এর Native রূপ)।
    // সীমা: ML Kit-এ বাংলা script model নেই (Latin/Chinese/Devanagari/
    // Japanese/Korean মাত্র) — ইংরেজি লেবেল ও সংখ্যা পড়া যাবে, বাংলা
    // লেবেল বাংলা OCR (নিচে Tesseract ben) পড়ে; দুই ফল মিলিয়ে ব্যবহৃত হয়।
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // বাংলা OCR: Tesseract 5 (Tesseract4Android, JitPack) + ben মডেল
    // assets-এ বান্ডল — সম্পূর্ণ অফলাইন, মূল Tesseract.js ben-এর সমতুল্য।
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.8.0")
    // FCM push (দৈনিক কুরআন/হাদিস, channel daily-islamic)। BOM 33.7.0
    // compileSdk 35 / AGP 8.7.3 ধারার সঙ্গে মিলিয়ে বাছাই করা।
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    // Google Drive backup: AuthorizationClient (drive.appdata scope,
    // মূল GIS পথের Native রূপ)। Android OAuth client নিবন্ধন লাগবে।
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    testImplementation("junit:junit:4.13.2")
    // JVM unit tests need the real org.json implementation, not Android SDK stubs.
    testImplementation("org.json:json:20240303")
}

afterEvaluate {
    tasks.named("preBuild") { dependsOn(decodeParityAssets) }
}
