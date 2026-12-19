import java.io.File
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "br.com.gestaoculturalpro.gcpshot"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.com.gestaoculturalpro.gcpshot"
        minSdk = 26
        targetSdk = 35
        versionCode = 904
        versionName = "0.9.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    val keystoreBase64 = System.getenv("GCPSHOT_KEYSTORE_BASE64")
    val hasCustomKeystore = !keystoreBase64.isNullOrBlank()
    val customKeystoreFile = layout.buildDirectory.file("gcpshot-release.jks").get().asFile

    signingConfigs {
        if (hasCustomKeystore) {
            create("releaseCustom") {
                customKeystoreFile.parentFile?.mkdirs()
                customKeystoreFile.writeBytes(Base64.getDecoder().decode(keystoreBase64.trim()))
                storeFile = customKeystoreFile
                storePassword = System.getenv("GCPSHOT_KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("GCPSHOT_KEY_ALIAS") ?: "gcpshot"
                keyPassword = System.getenv("GCPSHOT_KEY_PASSWORD") ?: (System.getenv("GCPSHOT_KEYSTORE_PASSWORD") ?: "")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasCustomKeystore) {
                signingConfigs.getByName("releaseCustom")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    // Official releases must never fall back to the debug key: a debug-signed APK cannot update the
    // installed app and is flagged by Play Protect. CI sets GCPSHOT_REQUIRE_RELEASE_SIGNING=1.
    if (!hasCustomKeystore && System.getenv("GCPSHOT_REQUIRE_RELEASE_SIGNING") == "1") {
        gradle.taskGraph.whenReady {
            if (allTasks.any { it.name.contains("Release") && (it.name.startsWith("assemble") || it.name.startsWith("package")) }) {
                throw GradleException("Assinatura oficial ausente: configure os secrets GCPSHOT_KEYSTORE_* para gerar o APK de release.")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.android.material:material:1.12.0")

    // On-device bundled offline OCR (Latin script: PT-BR, EN, ES)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
