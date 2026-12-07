plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Release signing from env / .env (Makefile exports these)
// NOTE: names must NOT collide with SigningConfig properties (keyAlias, etc.)
val envKeystorePath: String = System.getenv("TUNEQ_KEYSTORE") ?: "tuneq.jks"
val envKeystorePass: String = System.getenv("TUNEQ_KEYSTORE_PASSWORD") ?: ""
val envKeyAlias: String = System.getenv("TUNEQ_KEY_ALIAS") ?: "tuneq"
val envKeyPass: String = System.getenv("TUNEQ_KEY_PASSWORD") ?: envKeystorePass
val hasReleaseKeystore = envKeystorePass.isNotEmpty() && rootProject.file(envKeystorePath).exists()

android {
    namespace = "com.tuneq.app"
    compileSdk = 35
    // Must match flake.nix androidenv — Nix store is read-only (AGP cannot install)
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.tuneq.app"
        minSdk = 26
        targetSdk = 35
        // Delta versioning: versionName = "Delta {code}" from version.properties
        // Same appId + higher versionCode ⇒ installs over the previous APK.
        // (Manual parse — `java.util` clashes with the Gradle `java` extension.)
        val code = rootProject.file("version.properties")
            .readLines()
            .firstOrNull { it.startsWith("VERSION_CODE=") }
            ?.substringAfter("=")
            ?.trim()
            ?.toIntOrNull()
            ?: 1
        versionCode = code
        versionName = "Delta $code"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(envKeystorePath)
                storePassword = envKeystorePass
                keyAlias = envKeyAlias
                keyPassword = envKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":core:eq"))
    implementation(project(":core:audio"))
    implementation(project(":core:design"))

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // Core only — extended (~20MB AAR) was the size hog; power icon is drawn locally
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.core:core-ktx:1.15.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
