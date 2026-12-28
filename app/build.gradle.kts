import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.dwip.podbox"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dwip.podbox"
        minSdk = 26
        targetSdk = 36
        versionCode = (project.findProperty("podboxVersionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("podboxVersionName") as String?) ?: "1.0.0"
    }

    ndkVersion = "27.0.12077973"

    defaultConfig {
        ndk {
            // Whisper runs on the phone CPU; arm64 is the main target, armv7 for older phones.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // Fixed signing key: the keystore file + password come from CI secrets
    // (PODBOX_KEYSTORE_BASE64 / PODBOX_KEYSTORE_PASSWORD), so every build upgrades over the last
    // one instead of asking for an uninstall/reinstall. Without them, debug signing is used.
    val podboxKeystore = rootProject.file("app/podbox-signing.jks")
    val podboxStorePassword: String? = System.getenv("PODBOX_KEYSTORE_PASSWORD")
    val hasPodboxKey = podboxKeystore.exists() && !podboxStorePassword.isNullOrBlank()
    signingConfigs {
        if (hasPodboxKey) {
            val signPw = podboxStorePassword ?: ""
            create("podbox") {
                storeFile = podboxKeystore
                storePassword = signPw
                keyAlias = "podbox"
                keyPassword = signPw
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasPodboxKey) {
                signingConfigs.getByName("podbox")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            if (hasPodboxKey) {
                signingConfig = signingConfigs.getByName("podbox")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }

    androidResources {
        // Keep the 75 MB ggml model uncompressed so it can be memory-mapped instead of inflated.
        noCompress += "bin"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.8")

    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")

    implementation("androidx.media3:media3-exoplayer:1.9.5")
    implementation("androidx.media3:media3-session:1.9.5")
    implementation("androidx.media3:media3-common:1.9.5")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
    // Liquid Glass / Backdrop (Kyant0/AndroidLiquidGlass, Apache-2.0)
    implementation("io.github.kyant0:backdrop:1.0.2")

    // Motion: Lottie for looping loaders and vector animation
    implementation("com.airbnb.android:lottie-compose:6.7.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
