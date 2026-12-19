plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.defusername.unlatch"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.defusername.unlatch"
        minSdk = 30
        targetSdk = 33 // sideloaded, and tested on Android 13
        versionCode = 1
        versionName = "0.1.0"
    }
    buildTypes {
        release {
            // Never install the debug build for real use: a debugger could read the password.
            signingConfig = signingConfigs.getByName("debug") // local key; the app is not published
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildFeatures { compose = true }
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
