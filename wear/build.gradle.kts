plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.jnbp.speedwave.wear"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // The same as the phone app: the Data Layer links only apps of one name and one signature.
        applicationId = "io.github.jnbp.speedwave"
        minSdk = 33
        targetSdk = 36
        versionCode = 1_000_004
        versionName = "0.1.1"
    }

    androidResources {
        localeFilters += listOf("en", "de")
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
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
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.wear.compose.material3)
    implementation(libs.androidx.wear.compose.foundation)
    implementation(libs.androidx.wear.ongoing)
    implementation(libs.androidx.concurrent.futures)
    implementation(libs.androidx.wear.tiles)
    implementation(libs.androidx.wear.protolayout)
    implementation(libs.androidx.wear.protolayout.expression)
    implementation(libs.androidx.wear.protolayout.material3)
    implementation(libs.androidx.wear.complications)
    implementation(libs.guava.listenablefuture)
}
