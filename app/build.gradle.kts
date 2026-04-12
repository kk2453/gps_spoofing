// ghost_gps/app/build.gradle.kts  (APP — inside the app/ folder)

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.ghostgps.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ghostgps.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    // OpenStreetMap (FREE — no API key needed!)
    implementation("org.osmdroid:osmdroid-android:6.1.18")

    // Location services
    implementation("com.google.android.gms:play-services-location:21.3.0")

    // Lifecycle (for service)
    implementation("androidx.lifecycle:lifecycle-service:2.8.4")
}