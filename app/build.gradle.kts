plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.jnbp.speedwave"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.github.jnbp.speedwave"
        minSdk = 31
        targetSdk = 37
        versionCode = 3
        versionName = "0.1.0"
    }

    androidResources {
        localeFilters += listOf("en", "de")
    }

    buildTypes {
        release {
            // Leaves out what no part of the app uses: most of the libraries.
            optimization {
                enable = true
            }
            proguardFiles("keep.pro")
        }
        // The release as it goes to the store, but installable from Android Studio.
        create("staging") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.maplibre.android)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
}
