import java.io.File
import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun signingValue(propKey: String, envKey: String): String? =
    keystoreProps.getProperty(propKey)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(envKey)?.trim()?.takeIf { it.isNotEmpty() }

val githubRepo = signingValue("githubRepo", "GITHUB_REPO") ?: "yusuf-sadur/prayer-times-app"

val releaseKeystoreBase64 = System.getenv("RELEASE_KEYSTORE_BASE64")?.trim()?.takeIf { it.isNotEmpty() }
val releaseStorePassword = signingValue("storePassword", "RELEASE_STORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "RELEASE_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "RELEASE_KEY_PASSWORD")
val releaseStoreFile: File? = signingValue("storeFile", "RELEASE_STORE_FILE")?.let { path ->
    File(path).let { if (it.isAbsolute) it else rootProject.file(path) }
} ?: releaseKeystoreBase64?.let { b64 ->
    val target = rootProject.file(".gradle/signing/${project.name}-release.jks")
    target.parentFile?.mkdirs()
    target.writeBytes(Base64.getMimeDecoder().decode(b64))
    target.setReadable(false, false)
    target.setReadable(true, true)
    target.setWritable(false, false)
    target.setWritable(true, true)
    target
} ?: rootProject.file("keystore/prayer-times-release.jks").takeIf { it.exists() }

android {
    namespace = "com.prayertimes.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.prayertimes.app"
        minSdk = 33
        targetSdk = 36
        versionCode = 10
        versionName = "1.2.1"

        buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (
            releaseStoreFile != null &&
            releaseStoreFile.exists() &&
            releaseStorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null
        ) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        } else {
            val anyEnvSigningSet = listOf(
                "RELEASE_KEYSTORE_BASE64",
                "RELEASE_STORE_FILE",
                "RELEASE_STORE_PASSWORD",
                "RELEASE_KEY_ALIAS",
                "RELEASE_KEY_PASSWORD",
            ).any { !System.getenv(it).isNullOrBlank() }
            if (anyEnvSigningSet) {
                val missing = buildList {
                    if (releaseStoreFile == null || !releaseStoreFile.exists()) {
                        add("storeFile/RELEASE_STORE_FILE/RELEASE_KEYSTORE_BASE64")
                    }
                    if (releaseStorePassword == null) add("storePassword/RELEASE_STORE_PASSWORD")
                    if (releaseKeyAlias == null) add("keyAlias/RELEASE_KEY_ALIAS")
                    if (releaseKeyPassword == null) add("keyPassword/RELEASE_KEY_PASSWORD")
                }
                logger.warn(
                    "Release signing partially configured for :${project.name}; missing ${missing.joinToString(", ")}. Falling back to debug signing."
                )
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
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

ksp {
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    implementation(libs.okhttp)
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.profileinstaller)
}
