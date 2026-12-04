import groovy.json.JsonSlurper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

val firebaseEmulator = providers.gradleProperty("stockmateFirebaseEmulator").orNull == "true"
val localOnly = providers.gradleProperty("stockmateLocalOnly").orNull == "true"

val firebaseConfig = layout.projectDirectory.file("google-services.json").asFile
val firebaseProject = firebaseConfig.takeIf { !firebaseEmulator && !localOnly && it.isFile }?.let {
    JsonSlurper().parse(it) as Map<*, *>
}
val firebaseClient = (firebaseProject?.get("client") as? List<*>)?.filterIsInstance<Map<*, *>>()?.firstOrNull {
    val info = it["client_info"] as? Map<*, *>
    val android = info?.get("android_client_info") as? Map<*, *>
    android?.get("package_name") == "pl.stockmate"
}
require(firebaseProject == null || firebaseClient != null) { "google-services.json needs an Android client for pl.stockmate." }

android {
    namespace = "pl.stockmate"
    compileSdk = 36

    defaultConfig {
        applicationId = "pl.stockmate"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "FIREBASE_EMULATOR", "false")
        manifestPlaceholders["firebaseEmulator"] = "false"
        if (firebaseProject != null && firebaseClient != null) {
            val info = firebaseProject["project_info"] as Map<*, *>
            val client = firebaseClient["client_info"] as Map<*, *>
            val apiKey = (firebaseClient["api_key"] as List<*>).filterIsInstance<Map<*, *>>().first()
            resValue("string", "google_app_id", requireNotNull(client["mobilesdk_app_id"]).toString())
            resValue("string", "google_api_key", requireNotNull(apiKey["current_key"]).toString())
            resValue("string", "project_id", requireNotNull(info["project_id"]).toString())
            resValue("string", "gcm_defaultSenderId", requireNotNull(info["project_number"]).toString())
        }
    }
    buildTypes {
        debug {
            if (firebaseEmulator) applicationIdSuffix = ".firebase.test"
            buildConfigField("boolean", "FIREBASE_EMULATOR", firebaseEmulator.toString())
            manifestPlaceholders["firebaseEmulator"] = firebaseEmulator.toString()
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    val cameraX = "1.4.2"
    implementation("androidx.camera:camera-camera2:$cameraX")
    implementation("androidx.camera:camera-lifecycle:$cameraX")
    implementation("androidx.camera:camera-view:$cameraX")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.room:room-runtime:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
