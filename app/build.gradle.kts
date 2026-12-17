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
        minSdk = 24
        targetSdk = 36

        // --- Versionado (semver pre-1.0) -------------------------------------
        // versionName = 0.MINOR.PATCH   (ver CHANGELOG.md)
        //   PATCH (+0.0.1): arreglo o retoque menor (p.ej. fix de un 403).
        //   MINOR (+0.1.0): cambio sustancial o función nueva (p.ej. motor NewPipe).
        //   MAJOR -> 1.0.0: cuando sea estable y completa.
        // versionCode: entero monótono, SIEMPRE +1 en cada build que se publique.
        versionCode = 17
        versionName = "0.14.0"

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
    implementation("androidx.navigation:navigation-compose:2.8.4")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
