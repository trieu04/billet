import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// Push cần file cấu hình Firebase không được commit; thiếu file thì app vẫn build và tự tắt push.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

val localProperties = Properties().apply {
    val source = rootProject.file("local.properties")
    if (source.exists()) source.inputStream().use(::load)
}

/** Thứ tự ưu tiên: biến môi trường, `-P`/gradle.properties, rồi `local.properties`. */
fun config(name: String, fallback: String = ""): String =
    providers.environmentVariable(name).orNull
        ?: providers.gradleProperty(name).orNull
        ?: localProperties.getProperty(name)
        ?: fallback

fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "vn.devt.billet"
    compileSdk = 37

    defaultConfig {
        applicationId = "vn.devt.billet"
        minSdk = 26
        targetSdk = 37
        versionCode = config("BILLET_VERSION_CODE", "1").toInt()
        versionName = "0.1.0"
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", quoted(config("BILLET_GOOGLE_WEB_CLIENT_ID")))
    }

    val releaseStore = config("BILLET_RELEASE_STORE_FILE")
    signingConfigs {
        if (releaseStore.isNotBlank()) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = config("BILLET_RELEASE_STORE_PASSWORD")
                keyAlias = config("BILLET_RELEASE_KEY_ALIAS")
                keyPassword = config("BILLET_RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            buildConfigField(
                "String",
                "API_BASE_URL",
                quoted(config("BILLET_API_BASE_URL", "http://localhost:6701/api/v1")),
            )
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            buildConfigField(
                "String",
                "API_BASE_URL",
                quoted(config("BILLET_API_BASE_URL", "https://billet.devt.vn/api/v1")),
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.maxHeapSize = "2g"
            it.maxParallelForks = 3
        }
    }

    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.biometric)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.coil.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.icons)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.core.ktx)
    implementation(libs.core.splash)
    implementation(libs.coroutines.android)
    implementation(libs.coroutines.play)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.exifinterface)
    implementation(libs.firebase.messaging)
    implementation(libs.googleid)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.mlkit.text)
    implementation(libs.navigation.compose)
    implementation(libs.okhttp)
    implementation(libs.play.location)
    implementation(libs.serialization.json)

    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
