plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.light.sdk)
}

android {
    compileSdk = rootProject.ext["compileSdk"] as Int

    defaultConfig {
        minSdk = rootProject.ext["minSdk"] as Int
        targetSdk = rootProject.ext["targetSdk"] as Int

        manifestPlaceholders["sdkVersion"] = property("sdkVersion") as String

        // LiteRT ships a native library per ABI and they are the bulk of this APK.
        // The LP3 is arm64; x86_64 is kept only so the tool still runs on the emulator.
        // Dropping the two 32-bit ABIs saves ~7 MB for architectures no target has.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        create("lightsdkDev") {
            storeFile = file("../sdk/keys/lightsdk-dev.jks")
            storePassword = "android"
            keyAlias = "lightsdk-dev"
            keyPassword = "android"
            enableV3Signing = true
            enableV4Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("lightsdkDev")
        }
        release {
            signingConfig = signingConfigs.getByName("lightsdkDev")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        // A .tflite must be mmap-able, so it must not be stored compressed.
        noCompress += "tflite"
    }

    lint {
        warningsAsErrors = false
        error += "RestrictedApi"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(rootProject.ext["jvmTarget"] as String)
        targetCompatibility = JavaVersion.toVersion(rootProject.ext["jvmTarget"] as String)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget(rootProject.ext["jvmTarget"] as String))
    }
}

dependencies {
    // sdk:client re-exports Ktor + kotlinx.serialization as `api`, so nothing else
    // is needed for the network layer.
    implementation(project(":sdk:client")) {
        // This tool never scans a barcode, and ML Kit's bundled models are ~20 MB of
        // the APK. sdk:ui pulls them in for LightQrCodeScanner; dropping them here
        // costs only that one component, which is not used.
        exclude(group = "com.google.mlkit", module = "barcode-scanning")
        exclude(group = "androidx.camera", module = "camera-mlkit-vision")
    }
    // One observation table for both kingdoms — see data/Observation.kt.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // No CameraX here on purpose: the SDK exposes LightCameraCapture, and declaring
    // camerax directly fails the build-configuration scan. light-botany's CameraScreen
    // is the reference for how to drive it (including the colour-display dance around
    // LightOS's grayscale filter).

    // LiteRT (formerly TensorFlow Lite) — executes the on-device bird model. The models
    // themselves are downloaded at first run, not bundled, so this adds only the native
    // runtime (~4 MB for arm64) and no assets.
    //
    // Permitted by a fork-local entry in LocalDependencyAllowlist, not by upstream's own
    // list — see that file for why it is kept separate.
    implementation("com.google.ai.edge.litert:litert:1.2.0")

    testImplementation(libs.kotlin.test)
}
