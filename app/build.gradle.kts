import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun resolveSigningProp(propName: String, envName: String): String? {
    val fromFile = keystoreProperties.getProperty(propName)?.trim()
    if (!fromFile.isNullOrEmpty()) return fromFile
    val fromEnv = System.getenv(envName)?.trim()
    return if (!fromEnv.isNullOrEmpty()) fromEnv else null
}

val releaseStorePath = resolveSigningProp("storeFile", "ANNAPURNA_KEYSTORE_PATH")
val releaseStorePassword = resolveSigningProp("storePassword", "ANNAPURNA_KEYSTORE_PASSWORD")
val releaseKeyAlias = resolveSigningProp("keyAlias", "ANNAPURNA_KEY_ALIAS")
val releaseKeyPassword = resolveSigningProp("keyPassword", "ANNAPURNA_KEY_PASSWORD")
val hasReleaseSigning = releaseStorePath != null
        && rootProject.file(releaseStorePath).exists()
        && releaseStorePassword != null
        && releaseKeyAlias != null
        && releaseKeyPassword != null

android {
    namespace = "com.example.annapurna"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.shashanks1011.annapurna"
        minSdk = 24
        targetSdk = 37
        versionCode = 14
        versionName = "2.8.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {

    // UI & Layout Libraries
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.core.splashscreen)

    // Installs the Baseline Profile in src/release/generated/baselineProfiles
    // on first run (API 24-32; newer Android versions and Play handle it).
    // See docs/startup-measurement.md.
    implementation(libs.profileinstaller)
    implementation(libs.material)
    implementation(libs.recyclerview)
    implementation(libs.cardview)

    // Lifecycle components
    implementation(libs.lifecycle.livedata)
    implementation(libs.lifecycle.viewmodel)

    // Room Database for local offline storage
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)

    // Media3 ExoPlayer for video streaming and local video playback
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)

    // On-device translation of imported recipe metadata (no text leaves the device;
    // language packs of roughly 30 MB download on demand over Wi-Fi)
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)

    // Glide for thumbnails and images
    implementation(libs.glide)
    annotationProcessor(libs.glide.compiler)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.room.testing)
}
