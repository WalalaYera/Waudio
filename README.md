# WoiceRec

Grabadora de voz para Android que transcribe en el teléfono, describe los sonidos sin voz y permite reducir el ruido al reproducir.

- Estado del arte y matrices de selección: https://claude.ai/artifact/THVN1XBsJNzgEr66WxWtPn
- Maqueta interactiva: https://claude.ai/artifact/JjPD3bedpmXYepFHVJw4q7

## Estado

Esqueleto funcional. Ya graba, guarda en la biblioteca, reproduce y guarda los ajustes. Los modelos de IA todavía son de prueba (`StubModels`): devuelven texto de ejemplo.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Room (grabaciones y tramos de la transcripción), DataStore (ajustes)
- MediaRecorder (AAC/M4A) y MediaPlayer
- minSdk 26, targetSdk 34, AGP 8.5, Kotlin 2.0, Gradle 8.7, JDK 17+

## Estructura

```
app/src/main/java/com/woicerec/app/
├── AppContainer.kt          Dependencias. Aquí se cambian los modelos de prueba por los reales.
├── audio/                   AudioRecorder, AudioPlayer
├── data/                    Room (Recording, Segment), SettingsRepository
├── ml/
│   ├── Models.kt            Contratos: VoiceActivityDetector, Transcriber, SoundTagger, NoiseSuppressor
│   ├── StubModels.kt        Implementaciones de prueba
│   ├── AudioDecoder.kt      Archivo a PCM float mono 16 kHz
│   └── AnalysisPipeline.kt  VAD, luego voz a ASR y resto a etiquetas de sonido; une en una línea de tiempo
└── ui/                      library, recorder, player, settings, theme
```

## Compilar

Abrir la carpeta en Android Studio, o desde la terminal:

```
./gradlew assembleDebug
```

## Próximos pasos

1. Integrar Silero VAD y Whisper-small (sherpa-onnx o whisper.cpp) en lugar de los stubs.
2. Integrar CED-tiny o YAMNet para etiquetar sonidos.
3. Supresión de ruido al reproducir con RNNoise: pasar de MediaPlayer a decodificar a PCM y reproducir con AudioTrack o Media3.
4. Descargar los modelos bajo demanda (no van en el APK).
5. Mover el análisis a WorkManager.
6. Búsqueda dentro de las transcripciones (tabla FTS de Room).
7. Transcripción en vivo mientras se graba (AudioRecord a 16 kHz y ASR en streaming).
