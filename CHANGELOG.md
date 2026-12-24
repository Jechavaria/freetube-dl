# Changelog — FreeTube DL

Formato: `versionName (versionCode)` — fecha. Esquema **semver pre-1.0** (`0.MINOR.PATCH`):
PATCH = arreglo/retoque menor · MINOR = cambio sustancial o función nueva · MAJOR → 1.0.0 cuando sea estable.

## 0.17.1 (28) — 2026-12-24  ·  arreglo: audio en .webm clasificado como vídeo
- **La música en `.webm` (Opus) se guardaba como vídeo** (iba a Movies/ en vez de
  Music/, salía en la pestaña Vídeo con miniatura negra, y se registraba como
  `video/webm`). Pasaba con el audio de YouTube, que suele venir en Opus/WebM.
  Caso real: "Ricardo Arjona - Mojado" bajado como música.
  - Causa: el publicador decidía audio/vídeo **por la extensión** del archivo, y
    `.webm` no estaba en la lista de audio (porque un .webm también puede ser vídeo).
  - Arreglo: ahora quien descarga le dice al publicador si el formato era solo-audio;
    ya no se adivina por la extensión. El MIME de un `.webm` de audio pasa a `audio/webm`.
  - Nota: corrige las descargas **nuevas**. Las ya guardadas mal (p.ej. ese "Mojado")
    siguen en Movies/ hasta volver a bajarlas o moverlas.

## 0.17.0 (27) — 2026-12-24  ·  autoactualización dentro de la app
- **La app se actualiza sola** (como SnapTube): comprueba en GitHub Releases si hay
  versión nueva —automáticamente una vez al día al abrir, y con el botón "Buscar
  actualizaciones" del menú ⋮—, muestra las novedades y, si aceptas, **descarga el APK
  y lanza el instalador**. Ya no hay que pasar el APK a mano.
  - La primera vez, el móvil pedirá permiso para "instalar apps de fuentes
    desconocidas" para FreeTube DL (permiso por app, una sola vez).
  - Nota: para instalar encima sin desinstalar, las versiones deben estar firmadas con
    la misma clave (hoy la de depuración); al pasar a la firma propia habrá una
    reinstalación puntual.

## 0.16.3 (26) — 2026-12-24  ·  arreglo: notificación "descargando" atascada
- **Notificación que se quedaba "descargando" horas** aunque el archivo ya estaba
  guardado (había que forzar la detención en Ajustes). Causa: con descargas
  simultáneas, una tarea que terminaba podía volver a publicar la notificación-resumen
  justo después de que otra ya hubiera parado el servicio, dejándola huérfana.
  - Inicio/fin de tareas ahora **serializado**, con marca de "parando" que impide
    re-publicar el resumen una vez que se para.
  - Al terminar se quita la notificación por las dos vías (primer plano y normal) y
    como red de seguridad también al destruir el servicio.
  - **Tope de 45 min por tarea**: si algo se cuelga (red o fusión de pistas), la
    descarga se cancela y se limpia, en vez de quedarse colgada indefinidamente.

## 0.16.2 (25) — 2026-12-23  ·  portadas reales
- **Portada de la fuente en todo el historial**: al descargar se guarda la miniatura
  original (la de YouTube/IG/etc.) y el historial la muestra **sea audio o vídeo**. Así
  la música también tiene su carátula, no solo la nota. (Las descargas anteriores no la
  tienen guardada: vídeos usan su fotograma y audios sin carátula muestran la nota.)
- Al borrar una descarga se borra también su portada guardada.

## 0.16.1 (24) — 2026-12-23  ·  arreglo de miniaturas
- **Vídeos sin portada**: algunos vídeos aparecían en **negro** (cogía el fotograma 0,
  que suele ser negro) o en **blanco** (los .webm, que Coil no sabe leer). Ahora el
  fotograma se toma a ~1 s y, si aun así no hay portada, se muestra un fondo miel con
  icono de película + play en vez de un hueco vacío. Ningún elemento queda en blanco.
- Icono de reserva por tipo (película / nota musical / imagen) detrás de la miniatura.

## 0.16.0 (23) — 2026-12-23  ·  auditoría + personalidad (candidata a 1.0)
- **Logo de marca nuevo**: icono adaptable "gota de miel + flecha" (adiós al azul
  genérico), con versión monocroma para iconos temáticos de Android 13+.
- **Más personalidad**: wordmark "FreeTube **DL**" con acento miel y el logo en la barra;
  arranque sin destello blanco (fondo papel miel en claro, cálido en oscuro).
- **Animaciones**: colapsar/expandir el historial con fundido, entrada animada de las
  filas, punto "en vivo" que late en las descargas activas, icono de tema con fundido
  y cambio de pestaña animado.
- **Auditoría (Android Lint): 0 errores.** Se corrigió un posible cierre al abrir en
  Android 7 (canal de notificación sin comprobar versión) subiendo minSdk a 29.
- **Audio robusto**: preferir pista original ahora tiene respaldo (nunca se queda sin
  audio aunque el etiquetado falle).
- **Fotos en el historial**: las imágenes descargadas aparecen, con píldora "Fotos".
- **Anti-doble-toque**: un toque accidental repetido no encola dos veces lo mismo.
- **Más robustez**: temporales únicos (dos descargas con el mismo título no se pisan);
  si Android no puede guardar en galería, avisa y no deja basura.
- **Limpieza**: fuera código y dependencias sin usar (navigation, workmanager, caché
  muerta de yt-dlp); nombres y recursos sin usar.

## 0.15.4 (22) — 2026-12-23  ·  arreglo
- **Filtros Vídeos/Música**: si el filtro no tenía elementos (pero sí había del otro
  tipo), la lista salía vacía sin aviso y parecía roto. Ahora muestra "No hay vídeos/
  música todavía".

## 0.15.3 (21) — 2026-12-23  ·  cambio sustancial (UX)
- **Pantalla unificada**: el historial de descargas vive ahora en la misma pantalla de
  descargar. Mientras no busques nada, ves **todo el histórico** ordenado por lo más
  reciente primero, con **píldoras Todos / Vídeos / Música** para filtrar.
- **Descargas en curso visibles**: antes el progreso solo estaba en la notificación;
  ahora las descargas activas se muestran en la lista con su barra y porcentaje, y al
  terminar aparece el archivo nuevo automáticamente.
- **Buscar colapsa el historial**: al pegar un enlace y buscar, el histórico se contrae
  para elegir formato; la **X** del buscador borra el enlace y vuelve a desplegarlo.
- **Música con nota musical**: las filas de audio llevan una tarjeta con nota musical
  (antes se veían vacías, solo los vídeos tenían portada).
- La pestaña aparte "Descargas" desaparece (queda Descargas + Estados).

## 0.15.2 (20) — 2026-12-23  ·  retoque
- **Selector de tema en la barra superior**: icono que cicla Sistema → Claro → Oscuro
  y recuerda tu elección entre sesiones (antes solo seguía al sistema).

## 0.15.1 (19) — 2026-12-23  ·  identidad visual + arreglo
- **Color de marca "amarillo miel"** (Material 3): la app deja de copiar el color del
  fondo de pantalla y tiene identidad propia. Modo claro de papel cálido (sin blanco
  quemante) y modo oscuro cálido con la miel como acento.
- **Audio en el idioma correcto**: YouTube ahora mete doblajes automáticos a otros
  idiomas; antes una descarga podía salir con el audio doblado. Ahora se usa siempre la
  **pista original** del vídeo (vídeo con merge y descargas de solo audio/MP3).

## 0.15.0 (18) — 2026-12-22  ·  función nueva
- **Soporte de Threads** (Meta): yt-dlp no lo soporta, así que se añadió un extractor
  propio. Pega un enlace de `threads.com`/`threads.net` (incluidos los `/share/…`) y
  descarga el vídeo o la foto del post.
- Límite: baja el medio **principal** del post (1 vídeo o 1 foto). En posts con varias
  fotos se descarga la primera; los carruseles completos de Threads siguen cerrados por
  Meta (requieren sesión). Instagram/TikTok/YouTube no se ven afectados.
- Interno: descarga directa de vídeo por enlace (OkHttp → galería), reutilizada por el
  extractor de Threads.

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
