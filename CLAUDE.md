# WoiceRec

Grabadora de voz para Android que transcribe en el teléfono, distingue hablantes, describe los sonidos sin voz y permite reducir el ruido al reproducir. Todo el procesamiento ocurre en el teléfono; internet solo se usa para descargar modelos.

- Estado del arte y matrices de selección: https://claude.ai/artifact/THVN1XBsJNzgEr66WxWtPn
- Maqueta interactiva (referencia de diseño): https://claude.ai/artifact/JjPD3bedpmXYepFHVJw4q7
- Releases de prueba (APK arm64): https://github.com/WalalaYera/WoiceRec/releases

## Estado de las funciones

Leyenda: ✅ **Agregada · en testing** (implementada, falta validarla en teléfonos reales) · 🟡 **Parcial** (existe la interfaz, falta la funcionalidad) · ⬜ **Pendiente**

### Primer inicio

| Función | Estado | Notas |
|---|---|---|
| Tutorial deslizable (bienvenida, Grabar, Biblioteca, Escuchar, Ajustes) | ✅ | `ui/onboarding/OnboardingScreen.kt`; se muestra una vez |
| Última página: descargar Whisper y el modelo de hablantes con un botón | ✅ | La descarga sigue al tocar Empezar; si se omite, queda en Ajustes |
| Aviso si se va a descargar con datos móviles | ✅ | |
| "Ver el tutorial de nuevo" en Ajustes → Ayuda | ✅ | |

### Grabador

| Función | Estado | Notas |
|---|---|---|
| Grabar en M4A (AAC) con permiso de micrófono | ✅ | `audio/AudioRecorder.kt` |
| Calidad baja / estándar / alta | ✅ | 16 / 44,1 / 48 kHz |
| Pausar y reanudar | ✅ | |
| Cronómetro y onda en vivo | ✅ | |
| Al detener: guardar en la biblioteca y transcribir | ✅ | Según el ajuste "Transcribir al terminar de grabar" |
| Marcas durante la grabación | ⬜ | Estaba en la maqueta |
| Aviso "voz detectada / sonido sin voz" | ⬜ | |
| Transcripción en vivo mientras se graba | ⬜ | Baja prioridad: el usuario no la considera necesaria |
| Formato de grabación elegible (WAV, etc.) | ⬜ | Estaba en la maqueta |

### Biblioteca

| Función | Estado | Notas |
|---|---|---|
| Lista compacta: título, fecha y duración | ✅ | Sin etiquetas de colores (decisión del usuario) |
| Flechita que despliega el resumen | ✅ | |
| Búsqueda por título y resumen | ✅ | |
| Favoritas (marcar y filtrar) | ✅ | |
| Estado "procesando X%", "sin transcribir", "error" como texto | ✅ | |
| Búsqueda dentro de las transcripciones | ⬜ | Tabla FTS de Room |
| Filtros "con voz" / "con sonidos" | ⬜ | Estaban en la maqueta |
| Barra de voz y sonidos al desplegar una fila | ⬜ | Estaba en la maqueta |
| Borrar y renombrar grabaciones | ✅ | En la fila desplegada de la biblioteca y en el menú ⋮ del reproductor; borrar pide confirmación |

### Reproductor

| Función | Estado | Notas |
|---|---|---|
| Play/pausa, barra de avance, ±10 s | ✅ | |
| Velocidad 0,75× a 2× | ✅ | |
| Frase actual resaltada; tocar una frase salta a ese momento | ✅ | |
| Pestañas Transcripción y Sonidos | ✅ | Sonidos queda vacía hasta integrar el clasificador |
| "Solo voz": saltar los tramos sin voz | ✅ | |
| Transcripción como chat: burbujas por hablante (izquierda/derecha, con color) | ✅ | Como en la maqueta; los sonidos van como aviso centrado |
| Corregir el número de hablantes ("1 hablante… 6", o automático) | ✅ | Reagrupa sin volver a transcribir; los vectores de voz se guardan por frase |
| "Transcribir ahora" y ⟳ "Volver a transcribir" | ✅ | |
| Menú ⋮ con Renombrar y Borrar | ✅ | |
| "Reducir ruido" (apagado → suave → fuerte) | 🟡 | Guarda el nivel, pero no procesa el audio todavía |
| Pestaña Resumen | ⬜ | Estaba en la maqueta; necesita un modelo de lenguaje |

### Transcripción y análisis

| Función | Estado | Notas |
|---|---|---|
| Whisper-small int8 en el teléfono (sherpa-onnx) | ✅ | 375 MB, se descarga desde Ajustes con avance y reanudación |
| Silero VAD: cortar en cada pausa (0,4 s, máx. 12 s) | ✅ | En assets, 630 KB |
| División en frases por oraciones, comas o pausas | ✅ | `ml/PhraseSplitter.kt`; tiempos estimados dentro de cada tramo (~0,4 s de error) |
| Idioma: español, inglés o automático | ✅ | |
| Identificación de hablantes (CAM++ + clustering propio) | ✅ | Modelo opcional de 30 MB; `ml/SpeakerClustering.kt`. Umbral 0,45 y grupos con menos del 12 % de la voz se unen al más parecido (contra el exceso de hablantes); probado en PC con 5 grabaciones |
| Medir velocidad y calidad en teléfonos reales | ⬜ | En el PC: 0,45× la duración del audio |
| Tiempos exactos por palabra | ⬜ | Necesita exportar Whisper con atención cruzada (`export-onnx-with-attention.py` de sherpa-onnx) |
| Modelos alternativos (Whisper turbo, Parakeet) | ⬜ | Si Whisper-small resulta lento o impreciso |
| Análisis en segundo plano con WorkManager | ⬜ | Hoy se pierde si el sistema cierra la app |
| Transcripción en la nube (opcional) | ⬜ | Solo si el usuario la activa |

### Sonidos sin voz

| Función | Estado | Notas |
|---|---|---|
| Etiquetas de sonido (YAMNet o CED-tiny) | 🟡 | Interruptor y pestaña listos; el clasificador es un stub que no devuelve nada |
| Descripción en lenguaje natural ("lluvia y una puerta que se cierra") | ⬜ | Investigación: CLAP, Gemma 3n |
| Entrenar un detector propio de sonidos sin voz | ⬜ | Plan de 6 pasos en el documento de estado del arte |

### Supresión de ruido

| Función | Estado | Notas |
|---|---|---|
| Ajustes: modelo, intensidad, aplicar al grabar, usar para transcribir | 🟡 | Se guardan, pero no hacen nada todavía |
| RNNoise al reproducir, sin modificar el archivo | ⬜ | Requiere pasar de MediaPlayer a PCM + AudioTrack o Media3 |
| DeepFilterNet3 como modo de alta calidad | ⬜ | |
| Aplicar al grabar (opcional, modifica el archivo) | ⬜ | |
| Usar audio limpio para transcribir | ⬜ | Solo después de medir que no empeora el WER |

Regla: la supresión de ruido nunca se aplica antes del clasificador de sonidos, porque borraría justo lo que se quiere describir.

### Ajustes

| Función | Estado | Notas |
|---|---|---|
| Fuente, tamaño de letra y vista previa | ✅ | |
| Tema sistema / claro / oscuro | ✅ | |
| Descarga y borrado de modelos | ✅ | |
| Privacidad y espacio usado | ⬜ | Estaba en la maqueta |

### Distribución

| Función | Estado | Notas |
|---|---|---|
| APK por arquitectura, publicado como Release en GitHub | ✅ | Firmado con la llave de debug |
| Firma propia y publicación en Play | ⬜ | |

## Desarrollo

- Kotlin, Jetpack Compose, Material 3, Room, DataStore. minSdk 26, targetSdk 34, AGP 8.5, Kotlin 2.0, Gradle 8.7.
- JDK: el de Android Studio (`C:\Program Files\Android\Android Studio\jbr`). No hay NDK instalado, por eso se usa sherpa-onnx ya compilado.
- sherpa-onnx 2.0.4: `app/build.gradle.kts` descarga el AAR y verifica su SHA-256. No se versiona.
- Compilar: `./gradlew assembleRelease` genera `app/build/outputs/apk/release/app-arm64-v8a-release.apk`.
- Pruebas: `./gradlew testDebugUnitTest` (división en frases y clustering de hablantes).
- Los modelos se cambian en `AppContainer.kt`; sus contratos están en `ml/Models.kt`.
- Al publicar una versión: subir `versionCode` y `versionName`, compilar, crear la Release con `gh release create` y adjuntar el APK de arm64.
- Textos de la app, comentarios y commits en español.
