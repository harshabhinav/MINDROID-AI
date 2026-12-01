import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

/**
 * The release signing key's details, kept outside the project (and outside OneDrive) so they are
 * never committed or synced: %USERPROFILE%/.mindroid-keys/keystore.properties, created by
 * scripts/create-release-key.ps1. Without it, release builds are simply left unsigned.
 */
val releaseKeys: Properties? = (System.getenv("MINDROID_KEYSTORE_PROPERTIES")?.let(::File)
    ?: File(System.getProperty("user.home"), ".mindroid-keys/keystore.properties"))
    .takeIf { it.isFile }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "ai.mindroid.app"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()
    // Same NDK as :llm-engine, so packaging can strip debug symbols from native libraries.
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        applicationId = "ai.mindroid.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 11
        versionName = "1.0.0-rc1"

        // llama.cpp is built for 64-bit ARM phones only (DeviceTier marks 32-bit devices unsupported).
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    packaging {
        // ggml picks the best CPU variant (libggml-cpu-android_*.so) by scanning the native library
        // folder, so libraries must be extracted to disk at install time rather than read from the APK.
        jniLibs { useLegacyPackaging = true }
    }

    signingConfigs {
        if (releaseKeys != null) {
            create("release") {
                storeFile = File(releaseKeys.getProperty("storeFile"))
                storePassword = releaseKeys.getProperty("storePassword")
                keyAlias = releaseKeys.getProperty("keyAlias")
                keyPassword = releaseKeys.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // Test builds for phones: shrunk exactly like release (about a quarter of the debug size) but
        // signed with the debug key, so they install over debug builds and keep the user's data.
        // Not a release: the signed release APK is produced only after the device test pass.
        create("beta") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            versionNameSuffix = "-beta"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":design-system"))
    implementation(project(":local-storage"))
    implementation(project(":model-manager"))
    implementation(project(":voice-engine"))
    implementation(project(":llm-engine"))
    implementation(project(":agent-engine"))
    implementation(project(":accessibility-engine"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.core)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
