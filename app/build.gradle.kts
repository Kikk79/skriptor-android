import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release-Signatur: Werte aus keystore.properties (nicht eingecheckt).
// Fehlt die Datei, wird der Release-Build unsigniert gebaut.
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val hasReleaseKey = keystoreProps.containsKey("storeFile")

// Key fuer die Zusammenfassung aus der lokalen .env (nicht eingecheckt).
// Nur Debug-Builds bekommen ihn eingebaut — ein Release-APK ist oeffentlich auslesbar.
val dotenv = Properties().apply {
    val file = rootProject.file(".env")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun quoted(value: String) = value.trim().removeSurrounding("\"").replace("\\", "\\\\").replace("\"", "\\\"")
val summaryDebugKey = quoted(dotenv.getProperty("SUMMARY_API_KEY", ""))

// Adresse des eigenen Zusammenfassungs-Dienstes: nie im Quelltext. Sie kommt aus der lokalen .env
// (SUMMARY_BASE_URL) oder per -PsummaryBaseUrl=…; fehlt beides, traegt man sie in den Einstellungen ein.
val summaryBaseUrl = quoted((findProperty("summaryBaseUrl") as String?) ?: dotenv.getProperty("SUMMARY_BASE_URL", ""))

android {
    namespace = "com.skriptor.android"
    compileSdk = 35

    defaultConfig {
        // ACHTUNG: Die applicationId ist nach dem ersten Play-Upload unveraenderlich.
        applicationId = "com.skriptor.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resourceConfigurations += listOf("de", "en")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = rootProject.file(keystoreProps["storeFile"] as String)
                storePassword = keystoreProps["storePassword"] as String
                keyAlias = keystoreProps["keyAlias"] as String
                keyPassword = keystoreProps["keyPassword"] as String
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("String", "SUMMARY_API_KEY", "\"\"")
            buildConfigField("String", "SUMMARY_BASE_URL", "\"$summaryBaseUrl\"")
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField("String", "SUMMARY_API_KEY", "\"$summaryDebugKey\"")
            buildConfigField("String", "SUMMARY_BASE_URL", "\"$summaryBaseUrl\"")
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
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.security.crypto)
    implementation(libs.okhttp)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Das android.jar enthaelt org.json nur als Stub — fuer JVM-Tests die echte Bibliothek.
    testImplementation(libs.org.json)
}
