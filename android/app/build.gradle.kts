import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun prop(key: String, default: String): String =
    localProps.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: System.getenv(key)?.takeIf { it.isNotBlank() }
        ?: default

fun runGit(vararg args: String): String? = runCatching {
    val process = ProcessBuilder(listOf("git", *args))
        .directory(rootProject.projectDir)
        .redirectErrorStream(true)
        .start()
    val output = process.inputStream.bufferedReader().readText().trim()
    if (process.waitFor() == 0 && output.isNotBlank()) output else null
}.getOrNull()

val apiBaseUrl = prop("API_BASE_URL", "https://guildgain.yourdomain.com/")
val authentikIssuerUrl = prop("AUTHENTIK_ISSUER_URL", "https://auth.yourdomain.com/application/o/guildgain/")
val authentikClientId = prop("AUTHENTIK_CLIENT_ID", "guildgain-android")
val authentikRedirectUri = prop("AUTHENTIK_REDIRECT_URI", "com.guildgain.auth://callback")
val deepLinkHost = prop("DEEP_LINK_HOST", "guildgain.yourdomain.com")
val redirectScheme = authentikRedirectUri.substringBefore("://").ifBlank { "com.guildgain.auth" }
val appVersionName = prop("APP_VERSION_NAME", "0.1.0").removePrefix("v").ifBlank { "0.1.0" }
val appVersionCode = prop("APP_VERSION_CODE", "").toIntOrNull()
    ?: runGit("rev-list", "--count", "HEAD")?.toIntOrNull()
    ?: 1
val gitCommitSha = prop("GIT_COMMIT_SHA", "").ifBlank {
    System.getenv("GITHUB_SHA")?.take(7)?.takeIf { it.isNotBlank() }
        ?: runGit("rev-parse", "--short", "HEAD")
        ?: "dev"
}
val buildTimeEpochSec = System.currentTimeMillis() / 1000L

android {
    namespace = "com.guildgain.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.guildgain.app"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        buildConfigField("String", "AUTHENTIK_ISSUER_URL", "\"$authentikIssuerUrl\"")
        buildConfigField("String", "AUTHENTIK_CLIENT_ID", "\"$authentikClientId\"")
        buildConfigField("String", "AUTHENTIK_REDIRECT_URI", "\"$authentikRedirectUri\"")
        buildConfigField("String", "DEEP_LINK_HOST", "\"$deepLinkHost\"")
        buildConfigField("String", "GIT_SHA", "\"$gitCommitSha\"")
        buildConfigField("long", "BUILD_TIME_EPOCH", "${buildTimeEpochSec}L")
        buildConfigField("String", "GITHUB_REPO", "\"NoahSKipp/GuildGain\"")

        manifestPlaceholders["appAuthRedirectScheme"] = redirectScheme
        manifestPlaceholders["deepLinkHost"] = deepLinkHost
    }

    // Stable signing key (CI secret). Without one, every CI run generates a fresh debug key, so
    // Android refuses to install a new APK over an older one ("App not installed").
    val ciKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    if (ciKeystorePath != null && file(ciKeystorePath).exists()) {
        signingConfigs {
            create("stable") {
                storeFile = file(ciKeystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "guildgain"
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
                    ?: System.getenv("ANDROID_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("stable")?.let { signingConfig = it }
        }
        release {
            // This is what people download. Without the stable key it is signed like a debug
            // build, as an unsigned APK cannot be installed.
            signingConfig = signingConfigs.findByName("stable") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.health.connect)
    implementation(libs.appauth)
    implementation(libs.androidx.security.crypto)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
}
