plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "it.clubaudiolibro.myborsello"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "it.clubaudiolibro.myborsello"
        minSdk = 31
        targetSdk = 37
        // la Action di rilascio li ricava dal tag
        versionCode = (findProperty("versionCode") as String?)?.toIntOrNull() ?: 10000
        versionName = (findProperty("versionName") as String?)?.takeIf { it != "unspecified" } ?: "1.0.0"
    }

    signingConfigs {
        create("release") {
            // la chiave arriva solo dall'ambiente della Action, mai dal codice
            System.getenv("SIGNING_STORE")?.let {
                storeFile = file(it)
                storePassword = System.getenv("SIGNING_PASSWORD")
                keyAlias = "myborsello"
                keyPassword = System.getenv("SIGNING_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = when {
                System.getenv("SIGNING_STORE") != null -> signingConfigs.getByName("release")
                hasProperty("firmaDiProva") -> signingConfigs.getByName("debug")
                else -> null
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

room {
    // lo schema di ogni versione resta nella repo: serve a scrivere e provare le migrazioni
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.okhttp)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)

    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // backup settimanale su Google Drive, come in FilmShelf
    implementation(libs.play.services.auth)
    implementation(libs.work.runtime)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.test.core)
}
