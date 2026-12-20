plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("androidx.baselineprofile")
}

android {
    namespace = "com.iosphone.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.iosphone.contacts"
        minSdk = 31
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "1.0.0"
        buildConfigField("boolean", "BENCH", "false")
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/release.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "iosphone2026"
            keyAlias = "iosphone"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "iosphone2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
        // Built only for :benchmark (Macrobenchmark): release code, release key, plus a flag that enables the seeded list.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("release")
            matchingFallbacks += listOf("release")
            isDebuggable = false
            buildConfigField("boolean", "BENCH", "true")
        }
    }

    // The baseline-profile variants (nonMinifiedRelease / benchmarkRelease) are created by the plugin. Only for the one that
    // records the profile: seed a synthetic list so an empty emulator has rows to scroll. Never in a shipped build.
    buildTypes.configureEach {
        if (name == "nonMinifiedRelease") buildConfigField("boolean", "BENCH", "true")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*", "/META-INF/DEPENDENCIES")
    }
}

composeCompiler {
    stabilityConfigurationFile.set(rootProject.layout.projectDirectory.file("app/compose_compiler_config.conf"))
}

baselineProfile {
    // Layout-optimised dex: the classes that run at start-up are packed together (R8, AGP 8.2+).
    dexLayoutOptimization = true
    // The profile is generated on demand (CI workflow "Baseline profile") and committed; a normal release build only merges it.
    automaticGenerationDuringBuild = false
    saveInSrc = true
}

dependencies {
    baselineProfile(project(":baselineprofile"))
    implementation(project(":core"))
    implementation(project(":blurview"))
    val bom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.startup:startup-runtime:1.2.0")
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")
}
