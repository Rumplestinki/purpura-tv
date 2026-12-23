import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val twitchClientIdDesdeEnv = providers.environmentVariable("TWITCH_CLIENT_ID")
    .map { it.trim() }
    .orElse("")
val twitchClientIdDesdeLocal = providers.fileContents(
    rootProject.layout.projectDirectory.file("local.properties"),
).asText.map { contenido ->
    Properties().apply { load(StringReader(contenido)) }
        .getProperty("TWITCH_CLIENT_ID")
        ?.trim()
        .orEmpty()
}.orElse("")
val twitchClientId = twitchClientIdDesdeEnv
    .zip(twitchClientIdDesdeLocal) { desdeEnv, desdeLocal ->
        desdeEnv.ifEmpty { desdeLocal }
    }
    .get()
// Firma de la versión release: local.properties o variable de entorno en mayúsculas
// (PURPURA.FIRMA.ARCHIVO...). Si falta alguno de los cuatro datos se usa la de depuración.
val propiedadesLocales: Properties = providers.fileContents(
    rootProject.layout.projectDirectory.file("local.properties"),
).asText.map { contenido ->
    Properties().apply { load(StringReader(contenido)) }
}.orElse(Properties()).get()
fun datoDeFirma(nombre: String): String? =
    (propiedadesLocales.getProperty(nombre) ?: providers.environmentVariable(nombre.uppercase()).orNull)
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
val firmaArchivo = datoDeFirma("purpura.firma.archivo")
val firmaClave = datoDeFirma("purpura.firma.clave")
val firmaAlias = datoDeFirma("purpura.firma.alias")
val firmaClaveAlias = datoDeFirma("purpura.firma.claveAlias")
val hayFirmaPropia = listOf(firmaArchivo, firmaClave, firmaAlias, firmaClaveAlias).all { it != null }

val twitchClientIdEscapado = twitchClientId
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

android {
    namespace = "dev.purpura.tv"
    compileSdk = 36
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "dev.purpura.tv"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.gradleProperty("purpura.versionCode").get().toInt()
        versionName = providers.gradleProperty("purpura.versionName").get()
        buildConfigField("String", "TWITCH_CLIENT_ID", "\"$twitchClientIdEscapado\"")
    }

    signingConfigs {
        if (hayFirmaPropia) {
            create("publicacion") {
                storeFile = file(firmaArchivo!!)
                storePassword = firmaClave
                keyAlias = firmaAlias
                keyPassword = firmaClaveAlias
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Con los cuatro datos de firma propia se firma con ella; si no, con la de
            // depuración para poder instalar encima con `adb install -r`.
            signingConfig = signingConfigs.getByName(if (hayFirmaPropia) "publicacion" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = false
        buildConfig = true
        shaders = false
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.tv.material)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.ui.compose)
    implementation(libs.androidx.media3.session)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
