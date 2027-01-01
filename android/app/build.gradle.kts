import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Imzo kaliti kodga qo'shilmaydi: keystore-ramz.properties repozitoriydan tashqarida turadi.
val ksFile = rootProject.file("keystore-ramz.properties")
val ks = Properties().apply { if (ksFile.exists()) ksFile.inputStream().use { load(it) } }
val abi = (project.findProperty("abi") as String?)

android {
    namespace = "uz.ayusuf.media"
    compileSdk = 35
    defaultConfig {
        applicationId = "uz.ramzfilm.media"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += (abi?.split(",") ?: listOf("arm64-v8a", "armeabi-v7a")) }
    }
    signingConfigs {
        if (ksFile.exists()) create("release") {
            storeFile = file(ks.getProperty("storeFile"))
            storePassword = ks.getProperty("storePassword")
            keyAlias = ks.getProperty("keyAlias")
            keyPassword = ks.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ksFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { jniLibs { useLegacyPackaging = true }; resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}") }
    sourceSets["main"].assets.srcDirs("src/main/assets", "../../shared")
    // Siqilgan (R8) yig‘ilmani qurilmada tekshirish uchun: -PselfTest
    if (project.hasProperty("selfTest")) sourceSets["release"].apply { java.srcDirs("src/debug/java"); manifest.srcFile("src/debug/AndroidManifest.xml") }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "1700m"; it.systemProperty("robolectric.graphicsMode", "NATIVE"); System.getenv("ROBO_DIR")?.let { d -> it.systemProperty("robolectric.offline", "true"); it.systemProperty("robolectric.dependency.dir", d) } } } }
    androidResources { ignoreAssetsPatterns += listOf("!namuna.mp4") }
    lint { checkReleaseBuilds = false }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("com.antonkarpenko:ffmpeg-kit-full-gpl:2.2.3")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")
    implementation("com.alphacephei:vosk-android:0.3.75")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(bom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.6.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
