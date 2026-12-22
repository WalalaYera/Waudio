# WoiceRec

Grabadora de voz para Android que transcribe en el teléfono dividiendo en frases y permite reducir el ruido al reproducir.

- Estado del arte y matrices de selección: https://claude.ai/artifact/THVN1XBsJNzgEr66WxWtPn
- Maqueta del diseño actual: https://claude.ai/artifact/1anQ8TiwfLUKnXSQoPbP1S

## Estado

Graba (también con la pantalla apagada), importa audios de otras apps, guarda en la biblioteca, reproduce y transcribe en el teléfono con Canary-180m (int8, vía sherpa-onnx). Silero VAD corta en cada pausa, así que la transcripción queda dividida en frases navegables; las oraciones largas se dividen por puntuación o por largo. El modelo Canary (207 MB) se descarga en el tutorial de inicio o desde Ajustes, donde también se pueden elegir Parakeet v3 (672 MB), más preciso, o Whisper-small (375 MB). Se graba en M4A o WAV. La transcripción se puede copiar, compartir o exportar como TXT, Markdown o SRT. Al reproducir se puede reducir el ruido con GTCRN o DPDFNet2, sin modificar el archivo. Al grabar, las ondas del botón muestran si se oye voz (flor) u otro sonido (estrella, desde Android 10). Hay seis paletas de color, tema oscuro y negro AMOLED.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Room (grabaciones y tramos de la transcripción), DataStore (ajustes)
- MediaRecorder (AAC/M4A) y AudioRecord (WAV) para grabar; Media3 para reproducir
- Letra de los títulos: [Archivo](https://github.com/Omnibus-Type/Archivo), licencia SIL OFL 1.1
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 2.0.4 (ONNX Runtime): Canary, Parakeet v3, Whisper-small y Silero VAD. El AAR lo descarga Gradle al configurar el proyecto (no va en el repo)
- minSdk 26, targetSdk 34, AGP 8.5, Kotlin 2.0, Gradle 8.7, JDK 17+

## Estructura

```
app/src/main/java/com/woicerec/app/
├── AppContainer.kt          Dependencias. Aquí se cambian los modelos de prueba por los reales.
├── audio/                   RecordingSession y RecordingService (grabación), AudioImporter, AudioPlayer (Media3), NoiseReducer, VoiceMonitor (voz en vivo)
├── data/                    Room (Recording, Segment), SettingsRepository
├── export/                  Transcripción a TXT, Markdown y SRT; copiar, compartir y guardar
├── ml/
│   ├── Models.kt            Contratos: VoiceActivityDetector, Transcriber, SoundTagger, NoiseSuppressor
│   ├── SherpaModels.kt      SileroVad y SherpaTranscriber (sherpa-onnx)
│   ├── PhraseSplitter.kt    División en frases y estimación de tiempos por palabra
│   ├── ModelManager.kt      Descarga y verificación de modelos grandes
│   ├── StubModels.kt        Implementaciones de prueba (etiquetas de sonido)
│   ├── AudioDecoder.kt      Archivo a PCM float mono 16 kHz
│   └── AnalysisPipeline.kt  VAD, luego voz a ASR y resto a etiquetas de sonido; une en una línea de tiempo
└── ui/                      library, recorder, player, settings, onboarding, theme; Components.kt reúne las piezas comunes
```

## Compilar

Abrir la carpeta en Android Studio, o desde la terminal:

```
./gradlew assembleRelease
```

Genera un APK por arquitectura en `app/build/outputs/apk/release/`. En el teléfono se instala `app-arm64-v8a-release.apk`. Las versiones de prueba van firmadas con la llave de debug.

## Próximos pasos

1. Medir velocidad y calidad de Canary en teléfonos reales.
2. Medir la reducción de ruido en teléfonos reales.
