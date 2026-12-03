import java.util.Properties
import org.gradle.api.NamedDomainObjectContainer
import ru.ok.tracer.mapping_plugin.TracerConfig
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

// Firebase подключается файлом google-services.json (см. docs/planning/firebase-setup.md); без него приложение собирается
// и работает как прежде, а отчёты никуда не уходят.
if (file("google-services.json").isFile) {
    apply(plugin = libs.plugins.googleServices.get().pluginId)
    apply(plugin = libs.plugins.firebaseCrashlytics.get().pluginId)
}

// Tracer: токены берутся в личном кабинете apptracer.ru. Без них плагин не подключается, SDK выключен.
val tracerLocal = Properties()
rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { tracerLocal.load(it) }
fun tracerSetting(name: String): String =
    providers.gradleProperty(name).orNull ?: tracerLocal.getProperty(name, "")
val tracerPluginToken = tracerSetting("TRACER_PLUGIN_TOKEN")
val tracerAppToken = tracerSetting("TRACER_APP_TOKEN")
val isTracerConfigured = tracerPluginToken.isNotBlank() && tracerAppToken.isNotBlank()
if (isTracerConfigured) {
    apply(plugin = libs.plugins.tracer.get().pluginId)
    extensions.configure<NamedDomainObjectContainer<TracerConfig>>("tracer") {
        maybeCreate("defaultConfig").apply {
            pluginToken = tracerPluginToken
            appToken = tracerAppToken
            // Отладочные сборки не сжимаются, файл соответствия имён им не нужен.
            uploadMapping = false
        }
        maybeCreate("release").apply { uploadMapping = true }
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

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    // Tracer (VK/RuStore): сбои и ANR без сервисов Google; включается токенами, см. docs/planning/firebase-setup.md
    implementation(libs.tracer.crash.report)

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
        buildConfigField("String", "AUTH_REDIRECT", "\"com.budgetntr.fitassistant://oauth2redirect\"")
        buildConfigField("String", "CARD_LINK_DOMAIN", "\"${cardLinkDomain}\"")
        buildConfigField("boolean", "TRACER_ENABLED", isTracerConfigured.toString())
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
            buildConfigField("String", "DEV_BACKEND_HOST", "\"api.fit-assistent.ru\"")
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
