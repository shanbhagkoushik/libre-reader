plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.reader.app"
    compileSdk = rootProject.ext.get("compileSdk") as Int
    defaultConfig {
        applicationId = "com.reader.app"
        minSdk = rootProject.ext.get("minSdk") as Int
        targetSdk = rootProject.ext.get("targetSdk") as Int
        versionCode = 6
        versionName = "0.6"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-Xopt-in=kotlin.RequiresOptIn")
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = rootProject.ext.get("composeCompiler") as String
    }
    packaging {
        resources.excludes += "META-INF/*"
    }
    signingConfigs {
        val storePath = project.findProperty("RELEASE_STORE_FILE")?.toString()
        if (!storePath.isNullOrBlank() && file(storePath).isFile) {
            create("release") {
                storeFile = file(storePath)
                storePassword = project.findProperty("RELEASE_STORE_PASSWORD")?.toString().orEmpty()
                keyAlias = project.findProperty("RELEASE_KEY_ALIAS")?.toString().orEmpty()
                keyPassword = project.findProperty("RELEASE_KEY_PASSWORD")?.toString().orEmpty()
            }
        }
    }
    splits {
        abi {
            isEnable = project.findProperty("splitApks")?.toString()?.toBoolean() == true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = project.findProperty("minifyRelease")?.toString()?.toBoolean() == true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.nio)
    implementation(project(":core"))
    implementation(project(":data"))
    implementation(project(":ui"))
    implementation(project(":features:library"))
    implementation(project(":features:reader"))
    implementation(project(":features:collections"))
    implementation(project(":features:annotations"))
    implementation(project(":features:settings"))

    // Room (the widget queries the database directly)
    implementation(libs.room.runtime)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // Compose
    implementation(libs.compose.ui)

    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size)
    implementation(libs.androidx.activity.compose)

    // Navigation
    implementation(libs.navigation.compose)
    implementation(libs.hilt.navigation.compose)

    // Coil
    implementation(libs.coil.compose)

    // Core AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation("com.google.android.material:material:1.11.0")

    // Glance (App Widgets with Compose)
    implementation(libs.glance)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    // WorkManager
    implementation(libs.workmanager.runtime)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.turbine)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.compose.test.junit4)
    androidTestImplementation(libs.compose.test.manifest)
    androidTestImplementation(libs.robolectric)
}
