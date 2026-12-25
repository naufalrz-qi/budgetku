import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
}

// rahasia.properties adalah pengganti .env di proyek Android.
// File ini tidak masuk Git. Contoh isinya ada di rahasia.contoh.properties.
val berkasRahasia = rootProject.file("rahasia.properties")
val rahasia = Properties().apply {
    if (berkasRahasia.exists()) berkasRahasia.inputStream().use { load(it) }
}

android {
    namespace = "id.budgetku"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "id.budgetku"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "1.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (berkasRahasia.exists()) {
            create("rilis") {
                storeFile = rootProject.file(rahasia.getProperty("storeFile"))
                storePassword = rahasia.getProperty("storePassword")
                keyAlias = rahasia.getProperty("keyAlias")
                keyPassword = rahasia.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Versi uji dan versi asli bisa terpasang bersamaan, datanya terpisah.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("rilis")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

room3 {
    // Room menyimpan bentuk tabel tiap versi di sini. Folder ini HARUS masuk Git,
    // karena dipakai untuk membuat dan menguji migration berikutnya.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.room3.runtime)
    implementation(libs.androidx.sqlite.bundled)
    ksp(libs.androidx.room3.compiler)

    implementation(libs.androidx.biometric)
    // Biometric 1.1.0 membawa Fragment versi lama; dinaikkan agar cocok dengan Activity terbaru.
    implementation(libs.androidx.fragment)

    // Pengingat hutang tetap jalan setelah HP dinyalakan ulang.
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
