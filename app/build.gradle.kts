plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.roborazzi)
}

/**
 * CI passes the GitHub Actions run number as VERSION_CODE, so every push gets a
 * higher version code automatically and Android accepts it as an update.
 * Local builds fall back to 1.
 */
val ciVersionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()

/** Release signing comes from GitHub Secrets via environment variables; see .github/workflows/build.yml. */
val keystorePath: String? = System.getenv("SIGNING_KEYSTORE_PATH")
val keystorePassword: String? = System.getenv("SIGNING_PASSWORD")

android {
    namespace = "com.daffyderp.rhylotic"
    compileSdk = 35

    defaultConfig {
        // Phones only: ML Kit's native readers are ~20 MB per CPU type, and x86 is just emulators.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        applicationId = "com.daffyderp.rhylotic"
        minSdk = 26
        targetSdk = 35
        versionCode = ciVersionCode
        versionName = "0.1.$ciVersionCode"
        buildConfigField("String", "UPDATE_REPO", "\"EmotionalLeaves/writing-\"")
    }

    signingConfigs {
        if (keystorePath != null && keystorePassword != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = System.getenv("SIGNING_KEY_ALIAS") ?: "rhylotic"
                keyPassword = keystorePassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isIncludeAndroidResources = true }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin")
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":feature:notes"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:update"))
    implementation(project(":feature:backup"))
    implementation(project(":feature:web"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.work.runtime.ktx)
    implementation(libs.biometric)
    testImplementation(libs.work.testing)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.paging.compose)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.ui.test.manifest)
}
