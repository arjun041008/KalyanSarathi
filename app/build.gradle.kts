import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

// Anthropic API key: gitignored `.env` (ANTHROPIC_API_KEY=...) first, then local.properties `anthropicApiKey`.
// Both files stay out of version control; the key is only baked into BuildConfig at build time.
fun readKey(): String {
    val env = rootProject.file(".env")
    if (env.exists()) {
        env.readLines().map { it.trim() }
            .firstOrNull { it.startsWith("ANTHROPIC_API_KEY=") }
            ?.substringAfter("=")?.trim()?.trim('"')
            ?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    val local = rootProject.file("local.properties")
    if (local.exists()) {
        val props = Properties().apply { FileInputStream(local).use { load(it) } }
        return props.getProperty("anthropicApiKey", "")
    }
    return ""
}
// The placeholder from .env.example counts as "no key", so a copied-but-unedited file is caught.
val keyPlaceholder = "YOUR_ANTHROPIC_API_KEY_HERE"
val anthropicApiKey: String = readKey().takeIf { it != keyPlaceholder }.orEmpty()
if (anthropicApiKey.isEmpty()) {
    logger.warn("WARNING: no Anthropic API key found. Copy .env.example to .env and set ANTHROPIC_API_KEY. The app will build, but AI features will fail.")
}

android {
    namespace = "com.example.kalyansarathi"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kalyansarathi.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 4
        versionName = "2.0.0"

        buildConfigField("String", "ANTHROPIC_API_KEY", "\"$anthropicApiKey\"")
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
    bundle {
        // The app has its own English/Hindi switch, so Play must deliver both languages to every phone.
        language { enableSplit = false }
    }
    // The Robolectric tests read the real strings.
    testOptions { unitTests.isIncludeAndroidResources = true }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.4"
    }
}

dependencies {
    // Core Android dependencies
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    
    // Compose dependencies
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    
    // ViewModel
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    
    // Network dependencies
    implementation(libs.gson)
    implementation(libs.okhttp)
    
    // Room database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    
    // Testing dependencies
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    debugImplementation(libs.androidx.compose.ui.tooling)
}