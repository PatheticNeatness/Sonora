plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

fun signingValue(property: String, variable: String): String? =
    (findProperty("takt.$property") as String?)?.takeIf { it.isNotBlank() }
        ?: System.getenv("TAKT_$variable")?.takeIf { it.isNotBlank() }
        ?: (findProperty("sonora.$property") as String?)?.takeIf { it.isNotBlank() }
        ?: System.getenv("SONORA_$variable")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.sonora.music"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.takt.music"
        minSdk = 26
        targetSdk = 37
        versionCode = 117
        versionName = "1.16.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val githubRepo = (findProperty("takt.githubRepo") as String?)?.takeIf { it.isNotBlank() }
            ?: (findProperty("sonora.githubRepo") as String?)?.takeIf { it.isNotBlank() }
            ?: "PatheticNeatness/Takt"
        buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
    }

    signingConfigs {
        create("release") {
            storeFile = signingValue("keystorePath", "KEYSTORE_PATH")?.let { file(it) }
            storePassword = signingValue("keystorePassword", "KEYSTORE_PASSWORD")
            keyAlias = signingValue("keyAlias", "KEY_ALIAS")
            keyPassword = signingValue("keyPassword", "KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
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
            src.copyTo(File(rootProject.projectDir, "Takt-v$appVersionName-debug.apk"), overwrite = true)
        }
    }
}
// A release must never silently use the build machine's debug identity.
val releaseSigning = android.signingConfigs.getByName("release")
val validateReleaseKey = tasks.register("validateReleaseKey") {
    val configured = releaseSigning.storeFile?.isFile == true &&
        releaseSigning.storePassword != null && releaseSigning.keyAlias != null && releaseSigning.keyPassword != null
    doLast {
        check(configured) { "Configure the release keystore as described in README.md or build :app:assembleDebug." }
    }
}
tasks.matching { it.name == "packageRelease" || it.name == "signReleaseBundle" }.configureEach {
    dependsOn(validateReleaseKey)
}

val releaseInput = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
val releaseOutput = File(rootProject.projectDir, "Takt-v$appVersionName-release.apk")
val previousKey = signingValue("previousKeystorePath", "PREVIOUS_KEYSTORE_PATH")
val copyReleaseApk = if (previousKey == null) {
    tasks.register("copyReleaseApkToProjectRoot") {
        dependsOn("packageRelease")
        doLast { releaseInput.get().asFile.copyTo(releaseOutput, overwrite = true) }
    }
} else {
    // Official upgrades use Android's proof of rotation. V2 & V3.0 keep compatibility
    // with older releases, while V3.1 (API 33+, or custom rotationMinSdkVersion) rotates
    // installs onto the dedicated release key while preserving installed data & signature permissions.
    val sdk = androidComponents.sdkComponents.sdkDirectory
    val buildTools = android.buildToolsVersion
    val signingTool = sdk.map { it.file("build-tools/$buildTools/lib/apksigner.jar") }
    val lineage = layout.buildDirectory.file("signing/takt.lineage").get().asFile
    val previousAlias = signingValue("previousKeyAlias", "PREVIOUS_KEY_ALIAS")
    val previousKeyPass = signingValue("previousKeyPassword", "PREVIOUS_KEY_PASSWORD")
    val rotationMinSdk = signingValue("rotationMinSdkVersion", "ROTATION_MIN_SDK_VERSION") ?: "33"
    val old = buildList {
        addAll(listOf("--ks", file(previousKey).absolutePath, "--ks-pass", "env:PREVIOUS_STORE_PASS"))
        if (previousAlias != null) addAll(listOf("--ks-key-alias", previousAlias))
        if (previousKeyPass != null) addAll(listOf("--key-pass", "env:PREVIOUS_KEY_PASS"))
    }
    val current = listOf(
        "--ks", releaseSigning.storeFile?.absolutePath.orEmpty(), "--ks-key-alias", releaseSigning.keyAlias.orEmpty(),
        "--ks-pass", "env:CURRENT_STORE_PASS", "--key-pass", "env:CURRENT_KEY_PASS",
    )
    fun JavaExec.configureSigner() {
        dependsOn(validateReleaseKey)
        classpath(signingTool)
        mainClass.set("com.android.apksigner.ApkSignerTool")
        environment("PREVIOUS_STORE_PASS", signingValue("previousKeystorePassword", "PREVIOUS_KEYSTORE_PASSWORD").orEmpty())
        if (previousKeyPass != null) environment("PREVIOUS_KEY_PASS", previousKeyPass)
        environment("CURRENT_STORE_PASS", releaseSigning.storePassword.orEmpty())
        environment("CURRENT_KEY_PASS", releaseSigning.keyPassword.orEmpty())
    }
    val rotate = tasks.register<JavaExec>("createReleaseLineage") {
        configureSigner()
        doFirst { lineage.parentFile.mkdirs() }
        args("rotate", "--out", lineage.absolutePath, "--old-signer")
        args(old)
        args(
            "--set-installed-data", "true",
            "--set-permission", "true",
            "--set-auth", "true",
            "--set-shared-uid", "false",
            "--set-rollback", "false",
            "--new-signer",
        )
        args(current)
    }
    tasks.register<JavaExec>("copyReleaseApkToProjectRoot") {
        dependsOn("packageRelease", rotate)
        configureSigner()
        args("sign", "--rotation-min-sdk-version", rotationMinSdk, "--lineage", lineage.absolutePath,
            "--v4-signing-enabled", "false")
        args(old)
        args("--next-signer")
        args(current)
        args("--out", releaseOutput.absolutePath, "--in", releaseInput.get().asFile.absolutePath)
    }
}
afterEvaluate {
    tasks.named("assembleDebug") { finalizedBy(copyDebugApk) }
    tasks.named("assembleRelease") { dependsOn(copyReleaseApk) }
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
