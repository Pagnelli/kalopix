import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Clé de signature lue hors du dépôt (/keystore/keystore.properties sur la machine de compilation).
// Absente : repli sur la clé de débogage.
val signature = Properties().apply {
    val f = file("/keystore/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "org.agnelli.foodadvisor"
    compileSdk = 34

    defaultConfig {
        applicationId = "org.agnelli.foodadvisor"
        minSdk = 26
        targetSdk = 34
        versionCode = 12
        versionName = "0.12"
        // le téléphone est un arm64 ; les autres architectures doubleraient l'APK pour rien
        ndk { abiFilters += "arm64-v8a" }
    }

    // bibliothèques natives compressées dans l'APK : téléchargement plus léger
    packaging {
        jniLibs { useLegacyPackaging = true }
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }

    // la table CIQUAL reste lisible telle quelle
    androidResources { noCompress += "tsv" }

    signingConfigs {
        if (signature.containsKey("storeFile")) {
            create("agnelli") {
                storeFile = file(signature.getProperty("storeFile"))
                storePassword = signature.getProperty("storePassword")
                keyAlias = signature.getProperty("keyAlias")
                keyPassword = signature.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("agnelli") ?: signingConfigs.getByName("debug")
        }
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            freeCompilerArgs.add("-Xlambdas=class")
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    val bom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(bom)
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // codes-barres : ZXing, sans les services Google (le téléphone est une version chinoise)
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    // IA locale : moteur LiteRT-LM de Google, le même que PodNotes (Gemma 4, avec la vision)
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.17.1")
}
