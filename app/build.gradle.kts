import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

fun upstreamVersionParts(raw: String): Pair<String, Int> {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)-(\d+)$""").matchEntire(raw.trim())
        ?: error("Invalid upstream.version '$raw': expected A.B.C-D")
    val (a, b, c, d) = match.destructured
    val major = a.toInt()
    val minor = b.toInt()
    val patch = c.toInt()
    val build = d.toInt()
    val code = major * 1_000_000 + minor * 10_000 + patch * 100 + build
    return "$major.$minor.$patch" to code
}

android {
    val (parsedVersionName, parsedVersionCode) = upstreamVersionParts(
        providers.gradleProperty("upstream.version").get()
    )
    val keystoreProps = Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }

    fun signingProp(propKey: String, envKey: String): String? =
        providers.environmentVariable(envKey).orNull ?: keystoreProps.getProperty(propKey)

    namespace = "com.kmab.upstream"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kmab.upstream"
        minSdk = 26
        targetSdk = 36
        versionCode = parsedVersionCode
        versionName = parsedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (providers.gradleProperty("upstream.abiSplits").orNull == "true") {
        splits.abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        create("release") {
            val path = signingProp("storeFile", "UPSTREAM_KEYSTORE_FILE")
            if (!path.isNullOrBlank()) {
                val candidate = File(path)
                storeFile = if (candidate.isAbsolute) candidate else rootProject.file(path)
                storePassword = signingProp("storePassword", "UPSTREAM_KEYSTORE_PASSWORD")
                keyAlias = signingProp("keyAlias", "UPSTREAM_KEY_ALIAS")
                keyPassword = signingProp("keyPassword", "UPSTREAM_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isCrunchPngs = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val relSigning = signingConfigs.getByName("release")
            if (relSigning.storeFile != null) {
                signingConfig = relSigning
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(project(":engine"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime.ktx)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
