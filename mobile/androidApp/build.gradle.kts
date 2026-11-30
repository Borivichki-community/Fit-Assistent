import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":mobile:shared"))

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.google.material)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.kotlinx.datetime)
    implementation(libs.appauth)
    implementation(libs.androidx.security.crypto)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.compose.test.junit4)
    debugImplementation(libs.compose.test.manifest)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.testExt.junit)
    androidTestImplementation(libs.compose.test.junit4)
}

android {
    namespace = "dev.andre.nutritionist.android"
    val localSettings = Properties()
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { localSettings.load(it) }
    // Домен https-ссылок на карточки; пока его нет, ссылки имеют свою схему приложения.
    val cardLinkDomain = providers.gradleProperty("CARD_LINK_DOMAIN").orNull
        ?: localSettings.getProperty("CARD_LINK_DOMAIN", "")
    require(cardLinkDomain.matches(Regex("[A-Za-z0-9.-]*"))) { "CARD_LINK_DOMAIN must be a bare host name" }
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "dev.andre.nutritionist.android"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["appAuthRedirectScheme"] = "com.budgetntr.fitassistant"
        buildConfigField("String", "CARD_LINK_DOMAIN", "\"${cardLinkDomain}\"")
        // Зарезервированный адрес .invalid не существует: без домена https-ссылки не перехватываются.
        manifestPlaceholders["cardLinkHost"] = cardLinkDomain.ifBlank { "cards.fitassistant.invalid" }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        debug {
            val host = providers.gradleProperty("DEV_BACKEND_HOST").orNull
                ?: localSettings.getProperty("DEV_BACKEND_HOST", "10.0.2.2")
            require(host.matches(Regex("[A-Za-z0-9.-]+"))) { "DEV_BACKEND_HOST must be a hostname or IPv4 address" }
            buildConfigField("String", "DEV_BACKEND_HOST", "\"${host}\"")
        }
        release {
            buildConfigField("String", "DEV_BACKEND_HOST", "\"10.0.2.2\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}
