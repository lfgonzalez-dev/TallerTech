import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Clave de Google Maps (MAPS_API_KEY): solo desde local.properties (no versionado) o -P.
// La ubicación del taller es fija (WorkshopLocation); sin clave, la pantalla del mapa lo indica.
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun localConfig(key: String): String =
    (providers.gradleProperty(key).orNull ?: localProps.getProperty(key) ?: "").trim()
fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    buildFeatures { buildConfig = true }
    namespace = "com.tallertech.app"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.tallertech.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // La clave solo va al manifiesto; BuildConfig únicamente sabe si existe (nunca su valor).
        val mapsKey = localConfig("MAPS_API_KEY")
        manifestPlaceholders["MAPS_API_KEY"] = mapsKey
        buildConfigField("boolean", "MAPS_KEY_CONFIGURED", mapsKey.isNotEmpty().toString())

        // URL HTTPS de la API REST propia (backend + Firestore): tallertech.api.url en local.properties
        // o -PapiBaseUrl=https://host/. Sin configurar, apunta a un dominio .invalid: la app funciona
        // sin conexión y la sincronización queda en espera.
        val apiUrl = localConfig("apiBaseUrl").ifEmpty { localConfig("tallertech.api.url") }
            .ifEmpty { "https://api.tallertech.invalid/" }
        require(apiUrl.startsWith("https://") && apiUrl.endsWith("/")) { "La URL de la API debe usar https:// y terminar en /" }
        buildConfigField("String", "API_BASE_URL", quoted(apiUrl))
        // Avisos en tiempo real (SSE) aplazados: solo se activan con tallertech.realtime.events=true.
        buildConfigField("boolean", "REALTIME_EVENTS", localConfig("tallertech.realtime.events").equals("true").toString())
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation("androidx.work:work-runtime:2.10.1")
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.play.services.maps)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)

    val roomVersion = "2.8.5"

    implementation("androidx.room:room-runtime:$roomVersion")
    annotationProcessor("androidx.room:room-compiler:$roomVersion")
}
