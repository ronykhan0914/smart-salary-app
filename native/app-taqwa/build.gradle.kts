import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.util.ArrayList
import java.util.Base64

// তাকওয়া — সম্পূর্ণ আলাদা Native Android অ্যাপ (মালিক: আব্দুর রহিম খান)।
// মূল যৌথ অ্যাপ (:app / Smart Salary) অক্ষত; এই module তার কোনো কোড ব্যবহার করে না।
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// --- Base64 asset decode -----------------------------------------------------
// GitHub connector দিয়ে binary (PNG/JPG/WebP/MP3) push করা যায় না, তাই অনুমোদিত
// ছবি/অডিও assets-src/*.b64 (UTF-8 text) হিসেবে থাকে। Build-এর আগে এই task
// সেগুলো decode করে generated res-এ বসায় এবং SHA-256 মিলিয়ে যাচাই করে;
// hash না মিললে build fail হবে (নষ্ট/বদলে যাওয়া asset চুপচাপ ঢুকবে না)।
// ফাইলের নামে "__" = ফোল্ডার বিভাজক, যেমন res__drawable-nodpi__taqwa_logo.png.b64
// -> generated/taqwaRes/drawable-nodpi/taqwa_logo.png
val taqwaAssetsSrcDir = file("assets-src")
val taqwaGeneratedResDir = file("build/generated/taqwaRes")
val taqwaMainResDir = file("src/main/res")
val taqwaAssetHashes = mapOf(
    "drawable-nodpi/taqwa_logo.png" to "0bd00ea55d9943c46a47a1037b5429e8db71d0218b704b0108680984911c1ffe",
    "drawable-nodpi/mosque_bg.jpg" to "239e1df691d4132ba393791763b4916a327b8f55ffdadc371cabed0ade031294",
    "drawable-nodpi/nasa_sun.webp" to "6e0ded014da9d8260fea0b0e390a1f31279a84503ca8eeaeff1c421b8057bbe3",
    "drawable-nodpi/editor_roni.jpg" to "cf8ef89517499ebdf7f4af543094a63bca3e56f52cc40ad752060ea9ac845c8b",
    "drawable/ic_launcher_foreground.png" to "c9e403fdb367718391c139ef47bb467fd9df0ecac55731aaf699d6bdf807761a",
    "raw/subhanallah.mp3" to "e01c4b84bc4a661d7fbf93b98b86114ed3ce2f79a3a4eb38d3ece32dfec70a64",
    "mipmap-mdpi/ic_launcher.png" to "4c50966fd5d71aa2b3d0badef788f99aee47c1bdb582310c302f627857739fb2",
    "mipmap-mdpi/ic_launcher_round.png" to "8142645c61b315e844bacc2765389cd0b23c89865cdd62714c6612a9c09a6881",
    "mipmap-hdpi/ic_launcher.png" to "e90a2c039a1a601b73bc53e491f05400972cdff6db29c4f50287572b1e1a1b83",
    "mipmap-hdpi/ic_launcher_round.png" to "57cd08751306084049ac13eb490a6523db1876f9d001d76f725c5d90826990e3",
    "mipmap-xhdpi/ic_launcher.png" to "49fd531f30789cb82fc830df5e2fbfe0aa3854f67ff5f56bf3f52a479d2b5040",
    "mipmap-xhdpi/ic_launcher_round.png" to "e3c284f54ba2384c452b1a9dfaff3459bf51ebcce0efcfdb0bb5908bde83b19e",
    "mipmap-xxhdpi/ic_launcher.png" to "5fe4adad30ea6affa837a9408aa23bb2c51a118af2d69ab0fce273135a78994c",
    "mipmap-xxhdpi/ic_launcher_round.png" to "a788a3f2c611aad6158e073ae6720d703b8b20e0058bf6ce236f92663ed6a5eb",
    "mipmap-xxxhdpi/ic_launcher.png" to "22efb61b68fd5ed34ea8c3c0b94c5a9f00ccf2955c1ea0bc6268f8d8a149b882",
    "mipmap-xxxhdpi/ic_launcher_round.png" to "565a22bc36f3c38412a104326b6ce0a10c8a51f454888f05966e79dfc333ee3c",
    // বাংলা ফন্ট (Noto, OFL) ও আজানের শব্দ — feature অংশের resource
    "font/noto_sans_bengali_regular.ttf" to "9bb35b3547829ecc42041b6017e87fd4c5f1da1edcd00f59171777050f346018",
    "font/noto_sans_bengali_bold.ttf" to "22c9ff99baca4d31c531ce450a1369beed889467e1ad964f4b8a6f810aa46955",
    "font/noto_serif_bengali_regular.ttf" to "32b4aeb731e3819d7a31216c885208a96e402ceeebb30fc39723b99220708fef",
    "font/noto_serif_bengali_bold.ttf" to "96cc17640329810e2ac1b53d61ec4f429ba9bf729d4f37623a296581d79a5133",
    "raw/allahu_akbar.mp3" to "6c12f9b1734328e3ed84ab77aa34ab4fd2eacc39bf5c113c7dcfd52fe95cc973"
)

val decodeTaqwaAssets by tasks.registering {
    inputs.dir(taqwaAssetsSrcDir)
    outputs.dir(taqwaGeneratedResDir)
    val srcDir = taqwaAssetsSrcDir
    val outDir = taqwaGeneratedResDir
    val mainResDir = taqwaMainResDir
    val hashes = taqwaAssetHashes
    doLast {
        if (outDir.exists()) {
            val stack = ArrayList<File>()
            val toDelete = ArrayList<File>()
            stack.add(outDir)
            while (!stack.isEmpty()) {
                val cur = stack.removeAt(stack.size - 1)
                toDelete.add(cur)
                val children = cur.listFiles()
                if (children != null) {
                    for (child in children) stack.add(child)
                }
            }
            var i = toDelete.size - 1
            while (i >= 0) {
                toDelete[i].delete()
                i -= 1
            }
        }
        val allFiles = srcDir.listFiles()
        if (allFiles == null) {
            throw IllegalStateException("assets-src folder not found: " + srcDir.path)
        }
        val seen = ArrayList<String>()
        for (f in allFiles) {
            if (f.isFile && f.name.endsWith(".b64")) {
                val noExt = f.name.substring(0, f.name.length - 4)
                val noPrefix = if (noExt.startsWith("res__")) noExt.substring(5) else noExt
                val rel = noPrefix.replace("__", "/")
                val expected = hashes[rel]
                if (expected == null) {
                    throw IllegalStateException("Unknown asset: " + f.name + " -> " + rel)
                }
                val text = String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)
                val bytes = Base64.getMimeDecoder().decode(text)
                val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                val hex = StringBuilder()
                for (b in digest) {
                    val v = b.toInt() and 0xff
                    hex.append(Character.forDigit(v shr 4, 16))
                    hex.append(Character.forDigit(v and 0x0f, 16))
                }
                if (hex.toString() != expected) {
                    throw IllegalStateException(
                        "Asset hash mismatch: " + rel + " (expected " + expected + ", got " + hex.toString() + ")"
                    )
                }
                val existing = File(mainResDir, rel)
                if (!existing.exists()) {
                    val target = File(outDir, rel)
                    val parent = target.parentFile
                    if (parent != null) parent.mkdirs()
                    Files.write(target.toPath(), bytes)
                }
                seen.add(rel)
            }
        }
        for (key in hashes.keys) {
            if (!seen.contains(key)) {
                throw IllegalStateException("Missing asset in assets-src: " + key)
            }
        }
    }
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

    sourceSets["main"].res.srcDir(taqwaGeneratedResDir)
}

afterEvaluate {
    tasks.named("preBuild") { dependsOn(decodeTaqwaAssets) }
}


dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    // নামাজ/কাজা রেকর্ডের নিজস্ব Room ডাটাবেস (feature/data/TaqwaDatabase)
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    // Google লগইন: Android-এর আসল Credential Manager ব্যবস্থা (হালকা; Play
    // services-এর উপর চলে, নিজস্ব সাইন-ইন স্ক্রিন বানানো হয় না)। Drive ব্যাকআপের
    // জন্য এখন কোনো ভারী Drive SDK নেওয়া হয়নি — Drive প্রবাহ নমুনা, আসল সংযোগ
    // OAuth client সেটআপের পর আলাদা ধাপে আসবে।
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    // বাদ: ML Kit OCR (পে-স্লিপের কাজ, তাকওয়ায় নয়), Firebase/FCM (তাকওয়ার
    // নিজস্ব google-services.json না আসা পর্যন্ত নয়), material-icons-extended
    // (আইকন অনুমোদিত ডেমোর নিজস্ব vector drawable)।
    // নির্ভুল অবস্থান: FusedLocationProvider (feature/PreciseLocation)।
    // Play services না থাকলে একই engine LocationManager-এ fallback করে,
    // তাই সব ফোনেই চলে। সংস্করণ pinned।
    implementation("com.google.android.gms:play-services-location:21.4.0")
    // ঐচ্ছিক অ্যাপ লক (ডিফল্ট বন্ধ): সিস্টেমের BiometricPrompt।
    // PIN hash/বিলম্ব নিজস্ব কোডে (feature/applock), ভারী SDK নয়।
    implementation("androidx.biometric:biometric:1.4.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    testImplementation("junit:junit:4.13.2")
}
