import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// sherpa-onnx (reconocimiento de voz y Silero VAD sobre ONNX Runtime) no está en Maven Central.
// El AAR oficial pesa 55 MB, así que no va al repo: se descarga de la release de
// GitHub la primera vez que se configura el proyecto y se verifica su SHA-256.
val sherpaVersion = "2.0.4"
val sherpaSha256 = "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc"
val sherpaAar = file("libs/sherpa-onnx-$sherpaVersion.aar")
if (!sherpaAar.exists()) {
    sherpaAar.parentFile.mkdirs()
    val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaVersion/sherpa-onnx-$sherpaVersion.aar"
    logger.lifecycle("Descargando $url")
    val tmp = File(sherpaAar.path + ".part")
    URI(url).toURL().openStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
    val hash = MessageDigest.getInstance("SHA-256").digest(tmp.readBytes()).joinToString("") { "%02x".format(it) }
    if (hash != sherpaSha256) {
        tmp.delete()
        throw GradleException("SHA-256 de sherpa-onnx no coincide: $hash")
    }
    tmp.renameTo(sherpaAar)
}

android {
    namespace = "com.woicerec.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.woicerec.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 27
        versionName = "0.18.1"
    }

    buildTypes {
        release {
            // Versiones de prueba: firmadas con la llave de debug. Cambiar antes de publicar en Play.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
    }
    // Un APK por arquitectura. arm64: casi todos los teléfonos actuales. x86_64: emulador.
    // Se omite armeabi-v7a: la transcripción sería demasiado lenta en esos equipos.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }
    packaging {
        jniLibs {
            // La API Kotlin usa solo libsherpa-onnx-jni + libonnxruntime.
            // Las APIs C y C++ vienen en el AAR pero nada las carga: ~16 MB menos.
            excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.media3.exoplayer)
    implementation(files(sherpaAar))

    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
    // En las pruebas, el JSON de Android es solo un molde vacío.
    testImplementation(libs.json)
}
