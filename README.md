# WoiceRec

Grabadora de voz para Android que transcribe en el teléfono, describe los sonidos sin voz y permite reducir el ruido al reproducir.

- Estado del arte y matrices de selección: https://claude.ai/artifact/THVN1XBsJNzgEr66WxWtPn
- Maqueta interactiva: https://claude.ai/artifact/JjPD3bedpmXYepFHVJw4q7

## Estado

Graba (también con la pantalla apagada), importa audios de otras apps, guarda en la biblioteca, reproduce y transcribe en el teléfono con Whisper-small (int8, vía sherpa-onnx). Silero VAD corta en cada pausa, así que la transcripción queda dividida en frases navegables; las oraciones largas se dividen por puntuación o por largo. El modelo de Whisper (375 MB) se descarga en el tutorial de inicio o desde Ajustes, donde también se puede elegir Parakeet v3 (672 MB), más preciso en español. La transcripción se puede copiar, compartir o exportar como TXT, Markdown o SRT. Al reproducir se puede reducir el ruido con GTCRN o DPDFNet2, sin modificar el archivo. Las etiquetas de sonido todavía no están integradas.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Room (grabaciones y tramos de la transcripción), DataStore (ajustes)
- MediaRecorder (AAC/M4A) y MediaPlayer
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 2.0.4 (ONNX Runtime): Whisper-small int8 y Silero VAD. El AAR lo descarga Gradle al configurar el proyecto (no va en el repo)
- minSdk 26, targetSdk 34, AGP 8.5, Kotlin 2.0, Gradle 8.7, JDK 17+

## Estructura

```
app/src/main/java/com/woicerec/app/
├── AppContainer.kt          Dependencias. Aquí se cambian los modelos de prueba por los reales.
├── audio/                   RecordingSession y RecordingService (grabación), AudioImporter, AudioPlayer (Media3), NoiseReducer
├── data/                    Room (Recording, Segment), SettingsRepository
├── export/                  Transcripción a TXT, Markdown y SRT; copiar, compartir y guardar
├── ml/
│   ├── Models.kt            Contratos: VoiceActivityDetector, Transcriber, SoundTagger, NoiseSuppressor
│   ├── SherpaModels.kt      SileroVad, WhisperTranscriber y CamPlusSpeakerEmbedder (sherpa-onnx)
│   ├── PhraseSplitter.kt    División en frases y estimación de tiempos por palabra
│   ├── ModelManager.kt      Descarga y verificación de modelos grandes
│   ├── StubModels.kt        Implementaciones de prueba (etiquetas de sonido)
│   ├── AudioDecoder.kt      Archivo a PCM float mono 16 kHz
│   └── AnalysisPipeline.kt  VAD, luego voz a ASR y resto a etiquetas de sonido; une en una línea de tiempo
└── ui/                      library, recorder, player, settings, theme
```

## Compilar

Abrir la carpeta en Android Studio, o desde la terminal:

```
./gradlew assembleRelease
```

Genera un APK por arquitectura en `app/build/outputs/apk/release/`. En el teléfono se instala `app-arm64-v8a-release.apk`. Las versiones de prueba van firmadas con la llave de debug.

## Próximos pasos

1. Medir velocidad y calidad de Whisper-small en teléfonos reales; si es lento, probar Whisper-base o Parakeet.
2. Integrar CED-tiny o YAMNet para etiquetar sonidos.
3. Medir la reducción de ruido en teléfonos reales.
4. Descargar los modelos bajo demanda (no van en el APK).
5. Mover el análisis a WorkManager.
6. Transcripción en vivo mientras se graba (AudioRecord a 16 kHz y ASR en streaming).
