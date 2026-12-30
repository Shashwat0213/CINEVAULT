plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.cinevault.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "CINEVAULT.in"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "5.0.1"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("cinevaultRelease") {
            val envPath = System.getenv("CINEVAULT_KEYSTORE_PATH")
            val defaultPath = "${System.getProperty("user.home")}/.android/debug.keystore"
            storeFile = file(if (!envPath.isNullOrBlank()) envPath else defaultPath)
            storePassword = System.getenv("CINEVAULT_KEYSTORE_PASS") ?: "android"
            keyAlias = System.getenv("CINEVAULT_KEY_ALIAS") ?: "androiddebugkey"
            keyPassword = System.getenv("CINEVAULT_KEY_PASS") ?: "android"
        }
    }

    buildTypes {
        release {
            // Non-debuggable AOT build for silky 60/90/120 FPS Compose performance.
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("cinevaultRelease")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("androidx.activity:activity-compose:1.9.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    constraints {
        implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.9.20")
        implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.9.20")
        implementation("com.squareup.okio:okio:3.8.0")
        implementation("com.squareup.okio:okio-jvm:3.8.0")
    }

    debugImplementation("androidx.compose.ui:ui-tooling")
}
