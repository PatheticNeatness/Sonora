plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.sonora.music"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.sonora.music"
        minSdk = 26
        targetSdk = 37
        versionCode = 68
        versionName = "1.10.13"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val githubRepo = (findProperty("sonora.githubRepo") as String?) ?: "PatheticNeatness/Sonora"
        buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
    }

    val releaseKeystorePath = (findProperty("sonora.keystorePath") as String?)
        ?: System.getenv("SONORA_KEYSTORE_PATH")
    val releaseKeystoreFile = releaseKeystorePath?.takeIf { it.isNotBlank() }?.let { file(it) }?.takeIf { it.isFile }

    signingConfigs {
        if (releaseKeystoreFile != null) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = (findProperty("sonora.keystorePassword") as String?)
                    ?: System.getenv("SONORA_KEYSTORE_PASSWORD")
                keyAlias = (findProperty("sonora.keyAlias") as String?)
                    ?: System.getenv("SONORA_KEY_ALIAS")
                keyPassword = (findProperty("sonora.keyPassword") as String?)
                    ?: System.getenv("SONORA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Use a dedicated release keystore when configured via gradle.properties or env vars;
            // fall back to the debug key for local sideload builds so existing installs upgrade smoothly.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
            // The native FairPlay helper is a standalone executable shipped as libsonorahelper.so.
            useLegacyPackaging = true
            keepDebugSymbols += "**/libsonorahelper.so"
        }
    }
}

val appVersionName = android.defaultConfig.versionName ?: "0"
val copyDebugApk = tasks.register("copyDebugApkToProjectRoot") {
    mustRunAfter("assembleDebug")
    outputs.upToDateWhen { false }
    doLast {
        val src = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk").get().asFile
        if (src.exists()) {
            src.copyTo(File(rootProject.projectDir, "Sonora-v$appVersionName-debug.apk"), overwrite = true)
        }
    }
}
val copyReleaseApk = tasks.register("copyReleaseApkToProjectRoot") {
    mustRunAfter("assembleRelease")
    outputs.upToDateWhen { false }
    doLast {
        val src = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
        if (src.exists()) {
            src.copyTo(File(rootProject.projectDir, "Sonora-v$appVersionName-release.apk"), overwrite = true)
        }
    }
}
afterEvaluate {
    tasks.named("assembleDebug") { finalizedBy(copyDebugApk) }
    tasks.named("assembleRelease") { finalizedBy(copyReleaseApk) }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-process:2.11.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation("androidx.media3:media3-datasource-okhttp:1.11.2")
    implementation("androidx.media3:media3-ui:1.11.2")

    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
