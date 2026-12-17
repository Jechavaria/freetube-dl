# Changelog — FreeTube DL

Formato: `versionName (versionCode)` — fecha. Esquema **semver pre-1.0** (`0.MINOR.PATCH`):
PATCH = arreglo/retoque menor · MINOR = cambio sustancial o función nueva · MAJOR → 1.0.0 cuando sea estable.

## 0.14.0 (17) — 2026-12-17  ·  función nueva
- **Carruseles de Instagram**: ahora se detectan los posts con varias fotos/vídeos
  y puedes **elegir cuáles descargar** (rejilla con casillas), tanto en la app como
  al compartir.
- **Posts de solo fotos**: antes fallaban con "No video formats found"; ahora se
  descargan como imagen.
- **Reintentos** en la extracción (arregla el `Errno 103 / connection abort` puntual
  de Instagram).
- Fix: en el visor de fotos a pantalla completa, los botones Guardar/Compartir ya no
  quedan tapados por la barra de navegación.

## 0.13.0 (16) — 2026-12-17  ·  función nueva
- **APK mucho más ligero**: solo librerías arm64 (el teléfono) → de ~250 MB a ~90 MB.
- **Hasta 2 descargas a la vez**, cada una con su propia notificación de progreso,
  más un resumen "N descargas en curso".
- **Visor de fotos a pantalla completa** en Estados (con zoom de pellizco) y botones
  Guardar/Compartir; los vídeos siguen abriéndose en el reproductor propio.

## 0.12.0 (15) — 2026-12-17  ·  función nueva
- **Estados de WhatsApp**: nueva pestaña para ver, **guardar** y **compartir** los estados
  (fotos y vídeos) de tus contactos, y reproducir los vídeos en el reproductor propio.
  Acceso correcto por SAF (autorizas la carpeta `.Statuses` una vez, sin permisos peligrosos).

## 0.11.0 (14) — 2026-12-17  ·  función nueva
- **Compartir desde otras apps con hoja flotante** (estilo SnapTube): al compartir un
  enlace desde Instagram, TikTok, Facebook o YouTube, aparece una **hoja encima de la red
  social** con la miniatura y las calidades. Eliges una, se encola en segundo plano y la
  hoja se cierra → sigues navegando sin salir de la app.
- Extrae el enlace aunque venga con texto alrededor. Esos sitios se resuelven con yt-dlp
  (públicos); Instagram privado/con login puede fallar.

## 0.9.0 (13) — 2026-12-17  ·  sustancial
- **Notificación de progreso** en vivo (barra que avanza, visible con pantalla bloqueada):
  "Descargando X%" → "Procesando…" (merge) → "✅ Guardado". Servicio en primer plano.
- **Cola de descargas**: pega **varios enlaces** y se descargan uno tras otro (álbum),
  con botones "Descargar todo: Audio / Vídeo". Cada enlace se re-extrae en fresco.
- La descarga ya corre en segundo plano (sigue aunque salgas de la app).
- Pide permiso de notificaciones en Android 13+.

## 0.8.2 (12) — 2026-12-17
- Fix: el estado de la pantalla de descarga y la descarga en curso ya **no se pierden**
  al cambiar de pestaña o rotar. Estado y trabajo movidos a un `HomeViewModel`
  (alcance de Activity, descarga en `viewModelScope`). Guarda contra descargas duplicadas.

## 0.8.1 (11) — 2026-12-16
- Fix 403 al descargar: NewPipeExtractor subido a **v0.27.1** (v0.26.5 usaba los clientes
  ANDROID/IOS de YouTube, que ahora exigen PoToken → 403). Mantener siempre ≥ 0.27.1.
- Versionado ordenado + versión visible en la barra superior.

## 0.8.0 (10) — 2026-12-16  ·  sustancial
- **Nuevo motor: NewPipeExtractor** (opción C). Extracción nativa en Java, instantánea,
  todas las resoluciones. yt-dlp queda solo de reserva (sitios no soportados / conversión).
- Descarga directa por HTTP; merge de vídeo-solo → MP4 con Media3 Transformer (sin ffmpeg,
  AVC+AAC sin transcodear). Modelo neutral (MediaInfo/MediaFormat) y facade Extractor.

## 0.7.1 (9) — 2026-12-16
- Fix 403 en yt-dlp forzando clientes `web_safari`/`android_vr` (parche previo a NewPipe).

## 0.7.0 (8) — 2026-12-16  ·  sustancial
- Reproductor propio (Media3), miniaturas en la pestaña Descargas y menú ⋮
  (Enviar / Convertir / Borrar) por archivo.

## 0.6.0 (7)  ·  sustancial
- Pestaña **Descargas**: ver/reproducir lo descargado y convertir de formato.

## 0.5.0 (6)  ·  sustancial
- Velocidad: actualización inteligente de yt-dlp (≤ 1 vez/día, solo si hay versión nueva),
  reutilizar la extracción al descargar, y preferir progresivo (sin merge).

## 0.4.0 (5)
- Icono de ajustes junto a "Vídeo"/"Audio" con paneles avanzados (resolución/formato).

## 0.3.0 (4)
- UX: miniatura del vídeo, tamaño por formato y 3 opciones rápidas de vídeo + 3 de audio.

## 0.2.0 (3)
- Scoped storage: descarga a almacenamiento propio y publica en la Galería (MediaStore).

## 0.1.0 (1) — primer build
- App base (Kotlin + Compose) con motor yt-dlp: pegar enlace, buscar formatos y descargar.
