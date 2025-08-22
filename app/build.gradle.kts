plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.arcane.bit"
    compileSdk = 33

    defaultConfig {
        applicationId = "org.arcane.bit"
        minSdk = 21
        targetSdk = 33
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
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }

    // УДАЛИТЕ ЭТОТ БЛОК ПОЛНОСТЬЮ!
    // buildFeatures {
    //     compose = true
    // }
    // composeOptions {
    //     kotlinCompilerExtensionVersion = "1.5.4"
    // }
}

dependencies {
    implementation("androidx.core:core-ktx:1.10.1")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.9.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    // УДАЛИТЕ ВСЕ ЭТИ ЗАВИСИМОСТИ COMPOSE!
    // implementation("androidx.compose.ui:ui:1.5.4")
    // implementation("androidx.compose.material3:material3:1.1.2")
    // implementation("androidx.compose.ui:ui-tooling-preview:1.5.4")
    // implementation("androidx.activity:activity-compose:1.7.2")
    // implementation("androidx.compose.ui:ui-unit:1.5.4")
    // implementation("androidx.compose.ui:ui-text:1.5.4")
    // implementation("androidx.compose.runtime:runtime:1.5.4")
}