plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release signing comes from the environment (see scripts/create-signing-key.sh), never from git.
val keystorePath: String? = System.getenv("FEEDBRAKE_KEYSTORE")

android {
    namespace = "com.reelcounter.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.reelcounter.app"
        minSdk = 28
        targetSdk = 34
        versionCode = 10
        versionName = "2.6.0"
    }

    flavorDimensions += "edition"
    productFlavors {
        // Counts every video. Needs the accessibility permission.
        create("full") { dimension = "edition" }
        // Measures time per app. Contains no accessibility service, for people whose bank objects.
        create("lite") {
            dimension = "edition"
            applicationIdSuffix = ".lite"
        }
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("FEEDBRAKE_KEYSTORE_PASSWORD")
                keyAlias = "feedbrake"
                keyPassword = System.getenv("FEEDBRAKE_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
    }

    buildFeatures {
        compose = true
    }

    lint {
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.savedstate)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
