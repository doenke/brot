import java.security.KeyStore

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Version x.yy.zzz from scripts/version.mjs (CI passes -PappVersion=…); local builds are "dev".
val appVersion = (findProperty("appVersion") as String?) ?: "0.0.0"
val (vMajor, vDays, vRun) = appVersion.split(".").map { it.toIntOrNull() ?: 0 } + listOf(0, 0, 0)

android {
    namespace = "de.kanonenwiese.brot"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "de.kanonenwiese.brot"
        // Galaxy Tab S7 FE (SM-T733) shipped with Android 11.
        minSdk = 30
        targetSdk = 37
        // Must grow with every release so Obtainium sees updates: 1.12.57 → 10120057.
        versionCode = (vMajor * 10_000_000 + vDays * 10_000 + vRun).coerceAtLeast(1)
        versionName = if (findProperty("appVersion") == null) "dev" else appVersion
    }

    signingConfigs {
        // Release key from the environment (CI secrets); without it the release build stays unsigned.
        val keystore = System.getenv("BROT_KEYSTORE")
        if (keystore != null && file(keystore).exists()) {
            val key = findReleaseKey(file(keystore))
            create("release") {
                storeFile = file(keystore)
                storePassword = key.storePassword
                keyAlias = key.alias
                keyPassword = key.keyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.anthropic.java)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
    // Screenshot checks without an emulator: Robolectric renders Compose on the JVM (see ScreenshotTest).
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

/** Alias and passwords that actually open the release key (tolerates stray whitespace and PKCS12 vs. JKS). */
data class ReleaseKey(val storePassword: String, val alias: String, val keyPassword: String)

fun findReleaseKey(store: File): ReleaseKey {
    val storePw = System.getenv("BROT_KEYSTORE_PASSWORD").orEmpty().trim()
    val wanted = System.getenv("BROT_KEY_ALIAS").orEmpty().trim()
    val ks = KeyStore.getInstance(store, storePw.toCharArray())
    val keys = ks.aliases().toList().filter { ks.isKeyEntry(it) }
    val alias = keys.firstOrNull { it == wanted } ?: keys.firstOrNull { it.equals(wanted, ignoreCase = true) }
        ?: keys.singleOrNull()
        ?: error("Release key: alias not found among ${keys.size} keys in the keystore")
    if (alias != wanted) logger.warn("Release key: BROT_KEY_ALIAS does not match exactly, using the only/similar alias")
    val candidates = listOfNotNull(System.getenv("BROT_KEY_PASSWORD")?.trim()?.takeIf { it.isNotEmpty() }, storePw)
    val keyPw = candidates.firstOrNull { pw -> runCatching { ks.getKey(alias, pw.toCharArray()) != null }.getOrDefault(false) }
        ?: error("Release key: neither BROT_KEY_PASSWORD nor the keystore password opens the key")
    return ReleaseKey(storePw, alias, keyPw)
}
