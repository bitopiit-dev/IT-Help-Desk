import com.android.build.gradle.api.ApkVariantOutput
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services)
}

// Release signing credentials. Never write passwords in this file.
// Local machine: copy keystore.properties.example to keystore.properties (gitignored) and fill it in.
// CI: the release workflow sets BGL_KEYSTORE_FILE, BGL_KEYSTORE_PASSWORD, BGL_KEY_ALIAS, BGL_KEY_PASSWORD.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingValue(propKey: String, envKey: String): String? =
    keystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

val releaseStoreFile: File =
    rootProject.file(signingValue("storeFile", "BGL_KEYSTORE_FILE") ?: "app/keystore/release.jks")

val hasReleaseSigning: Boolean = releaseStoreFile.exists() &&
    listOf(
        "storePassword" to "BGL_KEYSTORE_PASSWORD",
        "keyAlias" to "BGL_KEY_ALIAS",
        "keyPassword" to "BGL_KEY_PASSWORD",
    ).all { (prop, env) -> signingValue(prop, env) != null }

android {
    namespace = "com.company.ithelpdesk"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.bitopibd.bglithelpdesk"
        minSdk = 24
        targetSdk = 35
        versionCode = 15
        versionName = "2.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }

        // Keep applicationId as registered in Firebase (google-services.json). The app shows as "BGLITDesk".
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingValue("storePassword", "BGL_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "BGL_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "BGL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Signed with the release key when it is available, so a debug build installs over the
            // release app and matches the SHA-1 registered in Firebase. Otherwise (CI, new machines)
            // the standard debug key is used.
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    applicationVariants.all {
        outputs.all {
            val output = this as? ApkVariantOutput
            if (output != null) {
                output.outputFileName = "BGL-IT Help.apk"
            }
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
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)

    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.coil.compose)
    implementation(libs.androidx.exifinterface)
    implementation(libs.play.services.code.scanner)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
}
