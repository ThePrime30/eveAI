import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
// Release signing comes from keystore.properties (repo root, or keystore/keystore.properties) or from the
// environment variables SIGNING_STORE_FILE, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD.
// None of these are in the public repository: without them `assembleRelease` produces an unsigned APK and
// `assembleDebug` a debug-signed one.
val releaseSigning: Map<String, String>? = run {
    val props = Properties()
    listOf("keystore.properties", "keystore/keystore.properties").map { rootProject.file(it) }
        .firstOrNull { it.isFile }?.inputStream()?.use { props.load(it) }
    fun value(key: String, env: String): String? = (props.getProperty(key) ?: System.getenv(env))?.takeIf { it.isNotBlank() }
    val m = mapOf(
        "storeFile" to value("storeFile", "SIGNING_STORE_FILE"),
        "storePassword" to value("storePassword", "SIGNING_STORE_PASSWORD"),
        "keyAlias" to value("keyAlias", "SIGNING_KEY_ALIAS"),
        "keyPassword" to value("keyPassword", "SIGNING_KEY_PASSWORD"),
    )
    if (m.values.all { it != null } && rootProject.file(m["storeFile"]!!).isFile) m.mapValues { it.value!! } else null
}
android {
    namespace = "com.eveai.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.eveai.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "2.1" // shown to users as "NymAsk version 2.1" (formerly eveAI)
        // The NymAsk server (formerly eveAI) (Cloudflare Worker, see worker/README.md). The app holds no API keys; it only knows this URL.
        // Build with -PeveEndpoint=https://eveai.<subdomain>.workers.dev
        val endpoint = (project.findProperty("eveEndpoint") as String?)?.trim()?.ifBlank { null }
            ?: "https://eveai.eveai-app.workers.dev"
        require(endpoint.startsWith("https://") && !endpoint.contains('"')) { "eveEndpoint must be an https:// URL" }
        buildConfigField("String", "EVE_ENDPOINT", "\"$endpoint\"")
        resourceConfigurations += listOf("en", "bn", "hi", "ar", "es", "fr", "in", "zh")
    }
    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = rootProject.file(releaseSigning.getValue("storeFile"))
                storePassword = releaseSigning.getValue("storePassword")
                keyAlias = releaseSigning.getValue("keyAlias")
                keyPassword = releaseSigning.getValue("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseSigning != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        error += setOf("NewApi", "InlinedApi")
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "MissingTranslation")
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
ksp { arg("room.generateKotlin", "true") }
dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("dev.chrisbanes.haze:haze:1.1.1")
    implementation("io.noties.markwon:core:4.6.2")
    implementation("io.noties.markwon:ext-strikethrough:4.6.2")
    implementation("io.noties.markwon:ext-tables:4.6.2")
    implementation("io.noties.markwon:linkify:4.6.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
