plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Set by scripts/release.sh. Without it, this is a development build, which never updates itself.
val version = providers.environmentVariable("VERSION").getOrElse("0.0.0")
val (major, minor, patch) = version.substringBefore('-').split('.').map(String::toInt)
val releaseKeystore = providers.environmentVariable("UNLATCH_KEYSTORE").orNull
val updateUrl = providers.environmentVariable("UPDATE_URL")
    .getOrElse("https://github.com/defUserName-404/unlatch/releases/latest/download")

android {
    namespace = "com.defusername.unlatch"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.defusername.unlatch"
        minSdk = 30
        targetSdk = 33 // sideloaded, and tested on Android 13
        versionCode = maxOf(1, major * 10_000 + minor * 100 + patch)
        versionName = version
        buildConfigField("String", "UPDATE_URL", "\"$updateUrl\"")
    }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("UNLATCH_KEY_PASSWORD")
                keyAlias = "unlatch"
                keyPassword = storePassword
            }
        }
    }
    buildTypes {
        release {
            // Never install the debug build for real use: a debugger could read the password.
            // Local builds use the debug key, so they cannot be installed over a real release.
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { disable += listOf("ExpiredTargetSdkVersion", "OldTargetApi") }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.4")
    // QR scanning, fully on the phone. ML Kit is avoided: it adds the INTERNET permission.
    implementation("androidx.camera:camera-camera2:1.5.0")
    implementation("androidx.camera:camera-lifecycle:1.5.0")
    implementation("androidx.camera:camera-view:1.5.0")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
}
