# FreeTube DL

Descargador de vídeo/audio para Android, hecho desde cero. Sin anuncios ni telemetría,
con los permisos mínimos. Kotlin + Jetpack Compose (Material 3).

## Características
- Pega un enlace → extrae formatos al instante y descarga.
- Motor nativo **NewPipeExtractor** (rápido, todas las resoluciones); **yt-dlp** de reserva
  para sitios no soportados y conversiones.
- 3 calidades rápidas de vídeo + 3 de audio, y panel avanzado por resolución/bitrate.
- Merge de vídeo+audio a MP4 con **Media3 Transformer** (sin ffmpeg, sin recodificar).
- Pestaña **Descargas**: reproductor propio (Media3), miniaturas, enviar/convertir/borrar.
- Guarda en la Galería vía MediaStore (sin `MANAGE_EXTERNAL_STORAGE`).

## Compilar
```bash
./gradlew assembleDebug
# APK en app/build/outputs/apk/debug/
```
Requiere JDK 21 y el SDK de Android (`local.properties` con `sdk.dir=...`).

## Versionado
Semver pre-1.0 (`0.MINOR.PATCH`). Ver [CHANGELOG.md](CHANGELOG.md).

## Licencia
Uso personal. NewPipeExtractor es GPLv3; yt-dlp es Unlicense.
