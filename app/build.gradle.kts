plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    // QEMU ships as lib*.so and must be extracted to nativeLibraryDir to be executable.
    packaging { jniLibs { useLegacyPackaging = true } }
    // The bundled disk image is already gzip-compressed; storing it avoids a slow, pointless re-deflate.
    androidResources { noCompress += listOf("bin") }
    namespace = "dev.dreer.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.dreer.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-" + (System.getenv("GITHUB_SHA")?.take(7) ?: "local")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
