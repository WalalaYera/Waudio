# Waudio

Se llamaba WoiceRec hasta 0.13.0. El repo también se renombró; GitHub redirige la dirección anterior, que usan 0.13.0 y 0.14.0 para actualizarse, así que no hay que crear otro repo llamado WoiceRec. El paquete `com.woicerec.app` y los nombres internos no cambian: si cambiara el paquete, Android la instalaría como otra app y se perderían las grabaciones y las actualizaciones.

Grabadora de voz para Android que transcribe en el teléfono dividiendo en frases, describe los sonidos sin voz y permite reducir el ruido al reproducir. Todo el procesamiento ocurre en el teléfono; internet solo se usa para descargar modelos y actualizaciones.

- Estado del arte y matrices de selección: https://claude.ai/artifact/THVN1XBsJNzgEr66WxWtPn
- Maqueta interactiva (primera versión): https://claude.ai/artifact/JjPD3bedpmXYepFHVJw4q7
- Releases de prueba (APK arm64): https://github.com/WalalaYera/Waudio/releases

## Estado de las funciones

Leyenda: ✅ **Agregada · en testing** (implementada, falta validarla en teléfonos reales) · 🟡 **Parcial** (existe la interfaz, falta la funcionalidad) · ⬜ **Pendiente** · ❌ **Quitada o descartada**

### Primer inicio

| Función | Estado | Notas |
|---|---|---|
| Tutorial deslizable (bienvenida, Grabar, Biblioteca, Escuchar, Ajustes) | ✅ | `ui/onboarding/OnboardingScreen.kt`; se muestra una vez |
| Última página: descargar el modelo de transcripción con un botón | ✅ | La descarga sigue al tocar Empezar; si se omite, queda en Ajustes |
| Aviso si se va a descargar con datos móviles | ✅ | |
| "Ver el tutorial de nuevo" en Ajustes → Ayuda | ✅ | |

### Grabador

| Función | Estado | Notas |
|---|---|---|
| Grabar en M4A (AAC) con permiso de micrófono | ✅ | `audio/AudioRecorder.kt` |
| Calidad baja / estándar / alta | ✅ | 16 / 44,1 / 48 kHz |
| Pausar y reanudar | ✅ | |
| Cronómetro | ✅ | También en la navegación si se graba desde otra pantalla |
| Al detener: guardar en la biblioteca y transcribir | ✅ | Según el ajuste "Transcribir al terminar de grabar" |
| Marcas durante la grabación | ✅ | Botón Marcar y notificación; al grabar, una tabla muestra el tiempo desde la marca anterior y el tiempo en la grabación (`ui/recorder/MarksTable.kt`), bajo el cronómetro: el botón de detener baja con un leve rebote (decisión del usuario); en el reproductor, tocar una marca salta ahí |
| Grabar con la pantalla apagada o en otra app | ✅ | `audio/RecordingService.kt` (servicio de micrófono) y `RecordingSession.kt`; la notificación permite pausar, marcar y detener, con los colores de la paleta (`RecordingNotification.kt`). El permiso se pide al grabar aunque el micrófono ya esté concedido: antes, quien venía de una versión anterior nunca la veía. Límite: ~12 h |
| Ondas alrededor del botón de grabar: flor con voz, estrella con sonido sin voz | ✅ | `ui/recorder/RecordButton.kt` y `audio/VoiceMonitor.kt` (Silero VAD en vivo, solo con la pantalla visible). Antes de Android 10 siempre es flor |
| Burbuja flotante para grabar sobre otras apps | ✅ | Píldora con grabar, pausar, marcar y detener (`bubble/`); la dibuja `RecordingService`. Se abre con un botón en Grabar o, con el ajuste "Burbuja al salir de la app" (apagado por defecto), sola al cambiar de app mientras se graba. Se achica a los 4 s sin tocarla; una ventana nunca cambia de tamaño: cada aspecto (`BubbleLook`) tiene la suya y la nueva se pone encima de la anterior (`BubbleWindow.refresh`), porque agrandarla cuadro a cuadro parpadeaba en el teléfono del usuario. Dentro de Waudio no se ve mientras se graba, porque taparía los mismos controles. Arrastrarla a la X mientras se graba solo la esconde. El servicio se inicia con la app visible: es lo que permite abrir el micrófono después desde otra app. Permiso opcional "Mostrar sobre otras apps"; desde Android 15, a las apps instaladas desde un APK puede pedir antes "Permitir ajustes restringidos". Maqueta: https://claude.ai/artifact/HEfdtRkmpraupUFHG4wfN7 |
| ~~Transcripción en vivo mientras se graba~~ | ❌ | Descartada por ahora (decisión del usuario) |
| Formato de grabación: M4A o WAV | ✅ | Ajustes → Grabación. `audio/MicRecorder.kt` lee el micrófono y escribe con `WavSink` o `AacSink` |
| Recuperar grabaciones cortadas de golpe, con sus marcas | ✅ | Al abrir la app. `audio/M4aFile.kt`: cada trozo de audio lleva un encabezado ADTS, con el que se rehace el índice; por eso desde 0.18.0 no se usa `MediaRecorder`. Los M4A cortados con versiones anteriores no se pueden recuperar |
| Avisar y detener por falta de espacio | ✅ | `RecordingSession.minutesLeft`: deja 100 MB libres; avisa con menos de 1 h antes de grabar y de 15 min al grabar. Al llegar al límite detiene y guarda |
| Avisar si el micrófono está en silencio | ✅ | Otra app lo usa o está bloqueado. En pantalla y con una notificación sin sonido ni vibración (`RecordingAlert.kt`). Antes de Android 10 se detecta por ceros seguidos |

### Biblioteca

| Función | Estado | Notas |
|---|---|---|
| Lista compacta: título, fecha y duración | ✅ | Sin etiquetas de colores (decisión del usuario) |
| Flechita que despliega el resumen | ✅ | Son las primeras 140 letras de la transcripción, sin modelo |
| Búsqueda por título | ✅ | Sin distinguir tildes |
| Ordenar por fecha, nombre o duración | ✅ | Botón junto al buscador; se recuerda. `data/LibrarySort.kt`. La papelera va siempre por fecha de borrado |
| Importar audio o video: botón Importar y menú Compartir de otras apps | ✅ | `audio/AudioImporter.kt`; los videos se guardan completos |
| Favoritas (marcar y filtrar) | ✅ | |
| Estado "procesando X%", "sin transcribir", "error" como texto | ✅ | |
| Búsqueda dentro de las transcripciones | ✅ | `data/TextSearch.kt`; muestra la frase y al abrir salta a ella |
| ~~Filtros "con voz" / "con sonidos"~~ | ❌ | Descartados (decisión del usuario) |
| Borrar y renombrar grabaciones | ✅ | En la fila desplegada de la biblioteca y en el menú ⋮ del reproductor; borrar pide confirmación y manda a la papelera |
| Papelera de 30 días | ✅ | Tercer botón de la biblioteca: restaurar, borrar o vaciar. Columna `deletedAt`; lo vencido se borra al abrir la app |

### Reproductor

| Función | Estado | Notas |
|---|---|---|
| Play/pausa, línea de tiempo deslizante, ±10 s | ✅ | `ui/player/Timeline.kt`: con color donde hay voz y gris en los silencios. Reemplaza la barra que la maqueta tenía en la biblioteca |
| Seguir donde quedó al reabrir un audio | ✅ | Columna `positionMs`. Si se escuchó hasta el final, empieza de nuevo. Al abrir desde una búsqueda manda la frase encontrada |
| Reproducir con la pantalla apagada o en otra app, con −5 s, pausa y +5 s | ✅ | `audio/PlaybackService.kt` con `MediaSession`; también en la pantalla de bloqueo y audífonos. Desde Android 13 el sistema dibuja los controles y saca los colores de la portada, por eso la portada usa la paleta. En pausa se cierra a los 10 min; al salir del reproductor se detiene |
| Compartir el audio original | ✅ | Menú ⋮ |
| Velocidad 0,75× a 2× | ✅ | |
| Buscar en la transcripción abierta, como en un PDF | ✅ | Lupa del encabezado; `ui/player/PlayerSearch.kt` y `TextSearch.allMatches`. Resalta todo, cuenta y salta con flechas, sin distinguir tildes. No mueve el audio: para escuchar se toca la frase. Una expresión partida entre dos burbujas no se encuentra |
| Frase actual resaltada; tocar una frase salta a ese momento | ✅ | La lista sigue al audio hasta que se la mueve a mano; ahí aparece un botón con una flecha, hacia arriba o abajo según dónde esté la frase actual |
| Aviso si el audio no se puede reproducir | ✅ | |
| ~~Pestaña Sonidos~~ | ❌ | Quitada en 0.12.0 (aprobado por el usuario): estaba siempre vacía |
| "Solo voz": saltar los tramos sin voz | ✅ | |
| Transcripción como chat: una burbuja por frase, siempre a la izquierda | ✅ | Decisión del usuario: nunca a la derecha |
| "Transcribir ahora" y "Volver a transcribir" (menú ⋮) | ✅ | |
| Menú ⋮ con Renombrar y Borrar | ✅ | |
| Copiar y compartir como texto, toda la transcripción o una frase | ✅ | Menú ⋮; en una frase, mantener presionada la burbuja |
| Exportar archivo TXT, Markdown o SRT: compartir o guardar | ✅ | `export/TranscriptExport.kt`; tiempos opcionales en TXT y Markdown |
| Editar el texto de una burbuja | ✅ | Mantener presionada; volver a transcribir avisa que se pierden los cambios |
| "Reducir ruido" (apagado → suave → fuerte) | ✅ | Se puede cambiar mientras suena; avisa si el teléfono no alcanza |
| ~~Pestaña Resumen~~ | ❌ | Descartada por ahora (decisión del usuario). Investigación archivada en `docs/ideas/resumen.md` |

### Transcripción y análisis

| Función | Estado | Notas |
|---|---|---|
| Canary-180m int8, modelo por defecto | ✅ | 207 MB y ~0,8 GB de RAM. En PC, 4,4 % de palabras erradas (13,7 % con murmullo) y unas 3 veces más rápido que Whisper-small. Solo español e inglés en la app, sin detección de idioma. Quien ya usaba la app conserva el modelo que tenía elegido |
| ~~Whisper-small~~ | ❌ | Quitado en 0.17.1 (decisión del usuario). Al actualizar se borra su archivo (375 MB) y quien lo usaba pasa a Canary, que debe descargar. Con él se fue la detección automática de idioma, que solo queda en Parakeet |
| Parakeet v3 int8, elegible en Ajustes → Transcripción | ✅ | 672 MB y ~1,6 GB de RAM. En PC, con 100 frases en español (FLEURS), 2,9 % de palabras erradas contra 5,3 % de Whisper-small; con murmullo, 11,8 % contra 23,6 %; unas 5 veces más rápido. Detecta el idioma solo. |
| Silero VAD: cortar en cada pausa (0,4 s, máx. 12 s) | ✅ | En assets, 630 KB |
| División en frases por oraciones, comas o pausas | ✅ | `ml/PhraseSplitter.kt`; con Canary, tiempos estimados dentro de cada tramo (~0,4 s de error) |
| Idioma: español o inglés con Canary; Parakeet lo detecta | ✅ | |
| ~~Identificación de hablantes~~ | ❌ | Quitada en 0.6.0: con CAM++ y clustering propio, en audios reales de 2 personas salían 5 o 6 hablantes. Las columnas `speaker`, `embedding` y `speakerCount` quedan en la base sin uso |
| Medir velocidad y calidad en teléfonos reales | ⬜ | En el PC: 0,45× la duración del audio |
| Tiempos por palabra con Parakeet | ✅ | `ml/TokenWords.kt` une los tokens en palabras |
| ~~Whisper turbo~~ | ❌ | Descartado: más lento, 2,3 GB de RAM y repite palabras en tramos largos |
| Recuperar análisis interrumpidos | ✅ | Si el sistema cierra la app a mitad, la grabación vuelve a "sin transcribir" al abrirla. Si ya tenía transcripción, se muestra la anterior con un aviso y un botón para reintentar |
| Cancelar una transcripción en curso o en espera | ✅ | En el reproductor y en la fila desplegada de la biblioteca. Se detiene al terminar la frase actual; si ya había una transcripción, queda la anterior |
| Transcribir lo pendiente al descargar el modelo | ✅ | `AppContainer.transcribeWhenReady`: solo lo que quedó en NEEDS_MODEL. Lo cancelado o interrumpido no se reintenta solo |
| Liberar la memoria del modelo al terminar | ✅ | `AnalysisPipeline`: cuando no queda nada en la fila |
| Audios largos sin agotar la memoria | ✅ | `ml/Pcm.kt`: el audio decodificado va a un archivo temporal (~115 MB por hora) |
| ~~Análisis en segundo plano con WorkManager~~ | ❌ | Descartado por ahora (decisión del usuario). Si el sistema cierra la app, hay que relanzarlo a mano |
| ~~Transcripción en la nube (opcional)~~ | ❌ | Descartada por ahora (decisión del usuario) |

### Sonidos sin voz

| Función | Estado | Notas |
|---|---|---|
| ~~Etiquetas de sonido (YAMNet o CED-tiny)~~ | ❌ | Descartada por ahora (decisión del usuario). La pestaña Sonidos y el interruptor de Ajustes se quitaron en 0.12.0 |
| ~~Descripción en lenguaje natural ("lluvia y una puerta que se cierra")~~ | ❌ | Descartada por ahora (decisión del usuario). Investigación: CLAP, Gemma 3n |
| Entrenar un detector propio de sonidos sin voz | ⬜ | Plan de 6 pasos en el documento de estado del arte |

### Supresión de ruido

| Función | Estado | Notas |
|---|---|---|
| Ajustes: modelo e intensidad | ✅ | |
| Reducir ruido al reproducir, sin modificar el archivo | ✅ | `audio/NoiseReducer.kt` y `NoiseAudioProcessor.kt` sobre Media3 |
| Modelo Rápido: GTCRN | ✅ | En assets, 0,5 MB. En PC, +10 dB de relación señal a ruido con seis ruidos reales; 7 s de cálculo por minuto de audio |
| Modelo Mayor calidad: DPDFNet2 | ✅ | En assets, 10 MB. +13 dB; 17 s por minuto. Falta medir si los teléfonos alcanzan |
| ~~RNNoise y DeepFilterNet3~~ | ❌ | Reemplazados: sherpa-onnx ya trae GTCRN y DPDFNet2, sin compilar código nativo |
| Aplicar al grabar (modifica el archivo) | ⬜ | Se quitó el interruptor, que no hacía nada. Baja prioridad: al reproducir se logra lo mismo sin perder el original |
| ~~Usar audio limpio para transcribir~~ | ❌ | Medido en PC con ruido fuerte (0 dB): empeora. Parakeet pasa de 5,7 % a 12,8 % de palabras erradas con DPDFNet2 y a 17,9 % con GTCRN (20 frases) |

Regla: la supresión de ruido nunca se aplica antes del clasificador de sonidos, porque borraría justo lo que se quiere describir.

### Ajustes

| Función | Estado | Notas |
|---|---|---|
| Fuente, tamaño de letra y vista previa | ✅ | |
| Tema sistema / claro / oscuro | ✅ | |
| Paletas de color y negro AMOLED | ✅ | 6 paletas de un color, 6 de dos colores, dos colores a elección (tono y viveza; la claridad la fija la app para que se lea) y los colores del fondo de pantalla en Android 12 o superior. Bosque y naranjo por defecto y primera en la lista (decisión del usuario; antes fueron Coral y Bosque; quien ya usaba la app conserva la suya) |
| Ícono de la app: 9 combinaciones de colores | ✅ | Ajustes → Logo. `logo/LogoIcon.kt`, un `activity-alias` por ícono: **nunca quitar ni renombrar uno publicado**, quien lo tenga elegido no podría abrir la app. Android no permite colores libres en el ícono real. Bosque y naranjo por defecto desde 0.15.1, en el alias original `.MainActivity` |
| Logo con colores libres | ✅ | Ajustes → Logo → Tus colores. Es un acceso en la pantalla de inicio (`logo/LogoShortcut.kt`), no reemplaza al ícono |
| Fondo decorativo: patrón (Fiestas, Jaguar, Gatitos, Perritos) o foto propia, con intensidad deslizante | ✅ | Ajustes → Apariencia. `ui/Backdrop.kt`, `data/BackdropPhoto.kt`; la foto es una copia reducida dentro de la app y no va a la copia de seguridad. "Liso" por defecto |
| Permisos: micrófono, notificaciones, segundo plano, instalar actualizaciones y mostrar sobre otras apps | ✅ | Ajustes → Permisos (`ui/settings/PermissionCards.kt`): muestra cuáles faltan y los vuelve a pedir; si Android ya no pregunta, abre los ajustes del teléfono. El de segundo plano lleva a la ficha de la app, sin el permiso de exención directa, que Play restringe |
| Ajustes por categorías | ✅ | Cada una muestra su valor actual |
| Descarga y borrado de modelos | ✅ | |
| Buscar e instalar la última versión | ✅ | `update/AppUpdater.kt`; lee `versiones.json` del repo (la API de GitHub queda de respaldo: solo acepta 60 consultas por hora desde cada red, y en la del usuario se agotaban) al tocar el botón o sola, una vez al día al abrir la app; verifica el SHA-256 y comprueba que el APK sea el mismo paquete con la misma firma (`update/ApkVerifier.kt`). Necesita que las Releases sean públicas y que el APK termine en `-arm64.apk` |
| Aviso de versión nueva en la biblioteca | ✅ | `ui/library/UpdateBanner.kt`. "Ahora no" oculta el aviso de esa versión. Sin interruptor para apagar la búsqueda (decisión del usuario); Ajustes → Actualizaciones explica que consulta GitHub. No instalar sin preguntar mientras se use la llave de desarrollo |
| Espacio usado: grabaciones, papelera, modelos y temporales | ✅ | Ajustes → Espacio usado (`ui/settings/StorageCards.kt`). Permite vaciar la papelera y borrar un modelo descargado que no es el elegido |
| Audios y transcripciones fuera de la copia de seguridad en la nube | ✅ | `res/xml/data_extraction_rules.xml` y `backup_rules.xml`; solo se respaldan los ajustes |
| Copia de seguridad manual: guardar y restaurar | ✅ | Ajustes → Copia de seguridad. ZIP con `waudio.json` y los audios (`data/BackupFile.kt`), sin cifrar y sin la papelera. Restaurar agrega lo que falta y no repite; reconoce cada grabación por fecha y duración. Si cambia el formato, subir `VERSION` y seguir leyendo las anteriores |

### Distribución

| Función | Estado | Notas |
|---|---|---|
| APK por arquitectura, publicado como Release en GitHub | ✅ | Firmado con la llave de debug |
| Firma propia y publicación en Play | ⬜ | Obligatorio antes de difundir la app: ver la sección siguiente |

### Antes de difundir la app: cambiar la llave de firma

**Recordatorio pedido por el usuario (23-12-2026).** Si habla de publicar en Play, lanzar, compartir la app con más gente, firmas o llaves, recordárselo antes de cualquier otra cosa.

- **Por qué:** las versiones se firman con la llave de desarrollo de Android, cuya contraseña es pública. Quien copie el archivo puede firmar actualizaciones falsas; si se pierde, no se puede actualizar a nadie.
- **Riesgo del cambio:** publicar sin más un APK con otra llave deja a los usuarios actuales sin actualizaciones. Tendrían que desinstalar y perderían las grabaciones.

Plan:

1. Respaldar la llave actual, cifrada y fuera del repo. Sigue haciendo falta después del cambio.
2. Crear la llave propia con contraseña fuerte, guardarla fuera del repo y respaldarla.
3. Firmar con rotación de llaves (`apksigner rotate` y `apksigner sign --lineage`): la nueva para Android 9 o superior y la antigua para Android 8, que no admite rotación. Revisar `--rotation-min-sdk-version`, porque por defecto la rotación solo rige desde Android 13.
4. `ApkVerifier` ya acepta una llave nueva si trae el historial de la anterior. Quienes tengan 0.14.4 o anterior dependen solo de la comprobación de Android.
5. Probar la actualización en teléfonos reales, sin desinstalar, antes de publicarla.
6. Para Play, revisar cómo se combina con Play App Signing: si Play firma con otra llave, quienes instalaron desde GitHub no podrán pasar a esa versión sin desinstalar.

## Licencias

El código propio queda sin licencia por ahora (decisión del usuario, 24-12-2026): no agregar una sin que lo pida. Los avisos de terceros están desde 0.17.1 en `assets/licencias` (Ajustes → Ayuda → Licencias) y en `AVISOS-DE-TERCEROS.md`; actualizarlos al sumar o cambiar un modelo o una biblioteca. Requisitos y opciones en [docs/licencias.md](docs/licencias.md). Volver a preguntarlo solo si quiere abrir el proyecto. No usar sherpa-onnx 1.x: incluye código GPL.

## Diseño

Aplicado en 0.12.0 a partir de la maqueta aprobada: https://claude.ai/artifact/1anQ8TiwfLUKnXSQoPbP1S

Inspirado en [KODA](https://github.com/Ivorisnoob/Koda), que es GPL-3.0: se toman ideas y medidas, nunca código.

- Dos colores: el principal tiñe el fondo y los botones (`primary`); el secundario va en `secondary` y `secondaryContainer` (ondas, línea de tiempo, corazón, pestaña elegida, Importar). En las paletas de un color ambos coinciden.
- Colores: siempre los roles de `MaterialTheme.colorScheme`, nunca fijos. Las paletas se generan en `ui/theme/Palette.kt`; `DesignTest` exige contraste de 4,5:1 en todas.
- Formas: 8, 12, 20, 28 y 36 dp. Las listas son grupos de tarjetas (`groupShape`) separadas por 3 dp.
- Solo vertical (decisión del usuario): `screenOrientation="portrait"` en el manifiesto. Al subir a targetSdk 36, Android lo ignora en tablets y plegables abiertos.
- Letra: Archivo expandida (licencia OFL, en `assets/licencias`) solo en títulos y cronómetro; el resto usa la del sistema. Las letras enormes usan `cappedSp`.
- Movimiento: resortes en todo lo que se toca (`bouncy`). Sin vibración, porque se oiría en la grabación.
- Transición entre pantallas: deslizar según el orden de la píldora, resorte de rigidez 400 (como KODA) y amortiguación 0,75 para un leve rebote. Tocar la sección ya abierta no navega: el contenido se sacude unos 13 dp hacia los lados.
- Logo: una sola cuerda sinusoidal que vibra en W y vuelve al reposo, naranja sobre verde bosque (decisión del usuario; el anterior, de tres cuerdas sobre blanco, no gustó). Lo genera `herramientas/logo.py`. El ícono es `@drawable/logo_app`. Si en un Samsung sale un ícono antiguo, revisar primero Theme Park (Good Lock): congela los íconos de las apps, y así pasó en el teléfono del usuario.
- Patrones de fondo: los genera `herramientas/patrones.py`; ahí se explica cómo sumar uno. El texto que va directo sobre el fondo usa `onSurface`, no el gris: `DesignTest` revisa que se lea.
- Piezas comunes en `ui/Components.kt`: `BigTitle`, `BouncyButton`, `CircleButton`, `ButtonGroup`, `GroupCard`.
- Se usa Material 3 estable, sin Material Expressive, que pide compileSdk 37 y AGP 9.1.

## Desarrollo

- Kotlin, Jetpack Compose, Material 3, Room, DataStore. minSdk 26, targetSdk 34, AGP 8.5, Kotlin 2.0, Gradle 8.7.
- JDK: el de Android Studio (`C:\Program Files\Android\Android Studio\jbr`). No hay NDK instalado, por eso se usa sherpa-onnx ya compilado.
- sherpa-onnx 2.0.4: `app/build.gradle.kts` descarga el AAR y verifica su SHA-256. No se versiona.
- Compilar: `./gradlew assembleRelease` genera `app/build/outputs/apk/release/app-arm64-v8a-release.apk`.
- Pruebas: `./gradlew testDebugUnitTest` (división en frases, unión de tokens en palabras, exportación, búsqueda, remuestreo, reducción de ruido, WAV, reparación de M4A, espacio libre, burbuja, copia de seguridad, línea de tiempo, orden de la biblioteca, contraste de las paletas y ondas del botón).
- Los modelos se cambian en `AppContainer.kt`; sus contratos están en `ml/Models.kt`.
- Al publicar una versión: subir `versionCode` y `versionName`, compilar, crear la Release con `gh release create` y adjuntar el APK de arm64. Después correr `python herramientas/versiones.py` y subir `versiones.json` a `main`: **sin ese paso la app no se entera de la versión nueva**.
- Textos de la app, comentarios y commits en español.
