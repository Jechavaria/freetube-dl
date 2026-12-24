plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.local.dl"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.local.dl"
        // minSdk 29 (Android 10): la app usa APIs de scoped storage (MediaStore
        // RELATIVE_PATH/VOLUME_EXTERNAL_PRIMARY) y NotificationChannel. Por debajo
        // había ramas muertas y hasta un posible cierre al abrir (canal de
        // notificación requiere API 26). 29 cubre la inmensa mayoría de móviles.
        minSdk = 29
        targetSdk = 36

        // --- Versionado (semver pre-1.0) -------------------------------------
        // versionName = 0.MINOR.PATCH   (ver CHANGELOG.md)
        //   PATCH (+0.0.1): arreglo o retoque menor (p.ej. fix de un 403).
        //   MINOR (+0.1.0): cambio sustancial o función nueva (p.ej. motor NewPipe).
        //   MAJOR -> 1.0.0: cuando sea estable y completa.
        // versionCode: entero monótono, SIEMPRE +1 en cada build que se publique.
        versionCode = 28
        versionName = "0.17.1"

        // El teléfono es arm64; dejamos solo esos .so (python/ffmpeg/aria2c pesan mucho
        // por ABI). Baja el APK de ~250MB a ~90MB.
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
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
        buildConfig = true // para mostrar BuildConfig.VERSION_NAME en la UI
    }
    lint {
        // Avisos de "hay una versión más nueva": las versiones están ancladas a
        // propósito (build reproducible y probado en esta toolchain de Termux);
        // actualizar es una decisión deliberada, no algo que perseguir cada vez.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion")
        // La app es solo arm64 por tamaño (python/ffmpeg/aria2); ChromeOS x86 no aplica.
        disable += "ChromeOsAbiSupport"
        // El sufijo -v26 en mipmap-anydpi es el estándar para iconos adaptables
        // (quitarlo rompe la resolución del recurso), aunque minSdk sea 29.
        disable += "ObsoleteSdkInt"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // yt-dlp/ffmpeg/aria2 necesitan sus .so extraídos al disco (los lee por File).
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    val ytdlp = "0.18.1"
    implementation("io.github.junkfood02.youtubedl-android:library:$ytdlp")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$ytdlp")
    implementation("io.github.junkfood02.youtubedl-android:aria2c:$ytdlp")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-transformer:1.4.1") // muxear vídeo+audio sin ffmpeg
    implementation("androidx.media3:media3-common:1.4.1")

    // Opción C: extracción nativa (rápida, todas las resoluciones), tipo NewPipe.
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0") // downloader de NewPipe + bajada directa
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
