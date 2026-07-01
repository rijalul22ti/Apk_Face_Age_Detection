plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.agedetection"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }
    experimentalProperties["android.experimental.manifest.allow-namespace-sharing"] = "true"

    defaultConfig {
        applicationId = "com.example.agedetection"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    // CameraX
    val cameraxVersion = "1.4.2" // Gunakan versi stabil terbaru
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // MediaPipe Face Detection
//    implementation("com.google.mediapipe:tasks-vision:0.10.20")
    implementation("org.tensorflow:tensorflow-lite-api:2.13.0")
    implementation("org.tensorflow:tensorflow-lite-support-api:0.4.4")
}
