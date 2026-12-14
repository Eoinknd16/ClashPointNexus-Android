plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.eoinknd16.nexus"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.eoinknd16.nexus"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("NEXUS_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("NEXUS_VERSION_NAME") ?: "0.1.0"
    }

    // Signing keys are never in this repo. Release APKs are built unsigned and CI signs them with
    // apksigner (.github/scripts/sign-apk.sh), which adds the proof that the old key handed over
    // to the current one, so existing installs update in place. Debug builds are signed with the
    // current key when CI provides it (NEXUS_KEYSTORE_*), so they install over release builds on
    // Android 9+; built anywhere else they use the usual Android debug key.
    val keystore = System.getenv("NEXUS_KEYSTORE_FILE")?.takeIf { it.isNotBlank() && file(it).exists() }
    signingConfigs {
        if (keystore != null) create("nexus") {
            storeFile = file(keystore)
            storePassword = System.getenv("NEXUS_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("NEXUS_KEY_ALIAS") ?: "nexus"
            keyPassword = System.getenv("NEXUS_KEY_PASSWORD") ?: System.getenv("NEXUS_KEYSTORE_PASSWORD")
        }
    }

    // phone = the launcher; tv = the TV section on its own, for Fire TV / Android TV.
    flavorDimensions += "form"
    productFlavors {
        create("phone") { dimension = "form" }
        create("tv") {
            dimension = "form"
            applicationIdSuffix = ".tv"
        }
    }

    // Lint's release check has been crashing inside lint itself on CI; the build doesn't need it.
    lint { checkReleaseBuilds = false; abortOnError = false }

    buildTypes {
        debug {
            if (keystore != null) signingConfig = signingConfigs.getByName("nexus")
        }
        release {
            // R8 off again until it's verified on a device (it was a suspect in the v0.2.26 crashes).
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // ML Kit's on-device AI library is built with a newer Kotlin; its API is
        // plain and reads fine, so accept the newer metadata.
        freeCompilerArgs += listOf("-Xskip-metadata-version-check")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    // Installs the baseline profiles that ship inside Compose etc. on sideloaded installs,
    // so code is pre-compiled instead of running interpreted for the first sessions.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // Ed25519 signature check for updates (ReleaseSignature); Android only has it built in from 13.
    implementation("com.google.crypto.tink:tink-android:1.15.0")
    // Album-art colours for the Spotify control centre.
    implementation("androidx.palette:palette-ktx:1.0.0")
    // On-device Gemini Nano (the phone's built-in AI) for Ask Nexus.
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")
    debugImplementation(libs.androidx.compose.ui.tooling)
}
