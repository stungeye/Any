import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing. The values live in keystore.properties, which git ignores. See
// docs/build-and-release.md.
val releaseSigning =
    Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }
val missingReleaseSigning =
    listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        .map { "release.$it" }
        .filter { releaseSigning.getProperty(it).isNullOrBlank() }
val releaseStoreFile = releaseSigning.getProperty("release.storeFile")?.let { rootProject.file(it) }
val releaseSigningProblem =
    when {
        missingReleaseSigning.isNotEmpty() ->
            "keystore.properties is missing ${missingReleaseSigning.joinToString()}."
        releaseStoreFile?.isFile != true ->
            "The keystore file named by release.storeFile does not exist."
        else -> null
    }

android {
    namespace = "com.stungeye.any"
    // 37.1 is required by Compose 1.13+ (BOM 2026.11.01). targetSdk stays at 37.
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 1
            }
    }
    defaultConfig {
        applicationId = "com.stungeye.any"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (releaseSigningProblem == null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseSigning.getProperty("release.storePassword")
                keyAlias = releaseSigning.getProperty("release.keyAlias")
                keyPassword = releaseSigning.getProperty("release.keyPassword")
            }
        }
    }

    buildTypes {
        // Its own ID, so it can be installed next to the release build.
        debug { applicationIdSuffix = ".debug" }
        release {
            signingConfig = signingConfigs.findByName("release")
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
        aidl = false
        buildConfig = false
        shaders = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            // Robolectric reads the app's resources and manifest.
            isIncludeAndroidResources = true
            // Robolectric needs these on Java 17 and up. The list is from its setup guide:
            // https://robolectric.org/getting-started/
            all {
                it.jvmArgs(
                    "--add-opens=java.base/java.lang=ALL-UNNAMED",
                    "--add-opens=java.base/java.util=ALL-UNNAMED",
                    "--add-opens=java.base/java.io=ALL-UNNAMED",
                    "--add-opens=java.base/java.net=ALL-UNNAMED",
                    "--add-opens=java.base/java.security=ALL-UNNAMED",
                    "--add-opens=java.base/java.text=ALL-UNNAMED",
                    "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                    "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
                    "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
                )
                // SharedRepoGuideTest reads it, so a change to it must run the tests again.
                it.inputs.file(rootProject.file("docs/shared-repo-guide.md"))
            }
        }
    }

    lint {
        warningsAsErrors = true
        // These warn when a newer AGP, library, or SDK comes out, which would fail an unchanged
        // build. They stay in the report. Versions are bumped on purpose, as [build] work.
        informational +=
            setOf(
                "AndroidGradlePluginVersion",
                "GradleDependency",
                "NewerVersionAvailable",
                "OldTargetApi",
            )
    }
}

kotlin {
    jvmToolchain(21)
}

// Runs at the start of a release build, so a missing key fails fast and leaves no unsigned build.
val checkReleaseSigning =
    tasks.register("checkReleaseSigning") {
        // A local copy: the configuration cache cannot store a reference to the build script.
        val problem = releaseSigningProblem
        doLast {
            if (problem != null) {
                throw GradleException(
                    "Cannot sign the release build. $problem See Signing in docs/build-and-release.md."
                )
            }
        }
    }

tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseSigning) }

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(project(":llm"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    implementation(composeBom)
    androidTestImplementation(composeBom)

    // Core Android dependencies
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.webkit)

    // Compose
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    // Tooling
    debugImplementation(libs.androidx.compose.ui.tooling)
    // Instrumented tests
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Local tests: JUnit, and Compose UI tests on Robolectric
    testImplementation(composeBom)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver3)
    testImplementation(libs.okhttp.tls)
    testImplementation(testFixtures(project(":llm")))

    // Instrumented tests: jUnit rules and runners
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)

    // Navigation
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.navigation3.runtime)

    // ViewModels
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
