plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
    // FCM: google-services.json থাকলেই app module-এ apply হয় (নিচে);
    // ফাইল না থাকলে build ভাঙে না, push শুধু নিষ্ক্রিয় থাকে।
    id("com.google.gms.google-services") version "4.6.0" apply false
}
