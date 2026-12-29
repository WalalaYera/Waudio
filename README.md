<div align="center">

<img src="docs/logo.svg" width="112" alt="Logo de Waudio">

# Waudio

**Graba, transcribe y exporta. Todo dentro de tu teléfono.**

[Descargar para Android](https://github.com/WalalaYera/Waudio/releases) · [Por qué Waudio](#por-qué-waudio) · [Capturas](#capturas) · [Cómo funciona](#funciones-y-cómo-funcionan)

</div>

Waudio es una grabadora de voz para Android que convierte tus audios en texto sin enviarlos a ninguna parte. La transcripción aparece como un chat, con una burbuja por frase: tocas una y el audio salta a ese momento. Sirve para clases, reuniones, entrevistas, ideas sueltas y también para los audios que ya tienes en otras apps.

> [!NOTE]
> Waudio está en fase de pruebas. Funciona en teléfonos Android 8 o superior de 64 bits (arm64).

## Por qué Waudio

- **Sin nube.** La transcripción y la reducción de ruido ocurren en el teléfono. El audio y el texto no se suben a ningún servidor.
- **Sin pagos ni límites de minutos.** No hay suscripción, cuenta, publicidad ni cuota mensual de transcripción.
- **Funciona sin conexión.** Internet solo se usa para descargar el modelo de transcripción y para las actualizaciones: la app revisa una vez al día, al abrirla, si hay una versión nueva, y la descarga solo si tú lo pides.
- **Tu texto es tuyo.** Se puede corregir, copiar, compartir o exportar como TXT, Markdown o subtítulos SRT, para seguir trabajando en la app que prefieras.
- **Escuchar es más cómodo.** Busca una palabra y salta a la frase, omite los silencios, cambia la velocidad o reduce el ruido sin tocar el archivo original.
- **Se ve como tú quieras.** Paletas de uno o dos colores, colores propios, fondos ilustrados o con tu foto, y nueve íconos para elegir.

## Capturas

<p align="center">
  <img src="docs/capturas/biblioteca.png" width="24%" alt="Biblioteca con la lista de grabaciones">
  <img src="docs/capturas/grabar.png" width="24%" alt="Grabación en curso, con ondas alrededor del botón y una tabla de marcas">
  <img src="docs/capturas/reproductor.png" width="24%" alt="Reproductor con la transcripción en burbujas y la línea de tiempo">
  <img src="docs/capturas/paletas.png" width="24%" alt="Ajustes de apariencia con las paletas de color">
</p>

La misma app con otras paletas y fondos:

<p align="center">
  <img src="docs/capturas/oceano-gatitos.png" width="24%" alt="Paleta Océano y coral con fondo de gatitos">
  <img src="docs/capturas/indigo-perritos.png" width="24%" alt="Paleta Índigo y ámbar con fondo de perritos">
  <img src="docs/capturas/ciruela-jaguar.png" width="24%" alt="Paleta Ciruela y menta con fondo de jaguar">
  <img src="docs/capturas/negro-fiestas.png" width="24%" alt="Paleta Vino y dorado en negro AMOLED con fondo de fiestas">
</p>

<sub>Pantallas de la app con grabaciones de ejemplo.</sub>

## Instalar

1. Descarga el archivo `Waudio-…-arm64.apk` más reciente desde [Releases](https://github.com/WalalaYera/Waudio/releases).
2. Ábrelo en el teléfono y permite la instalación cuando Android lo pida.
3. En el tutorial de inicio, descarga el modelo de transcripción (207 MB). Conviene usar Wi-Fi.

Las versiones siguientes se instalan desde la app, en **Ajustes → Actualizaciones**, sin perder las grabaciones.

## Funciones y cómo funcionan

### De audio a texto

```mermaid
flowchart LR
    A[Audio] --> B[Mono a 16 kHz]
    B --> C[Silero VAD<br>corta en las pausas]
    C --> D[Modelo de voz<br>a texto]
    D --> E[División<br>en frases]
    E --> F[Transcripción<br>navegable]
```

1. **Preparación.** El audio se convierte a mono de 16 kHz en un archivo temporal, no en memoria, para que una grabación de horas no la agote.
2. **Detección de voz.** [Silero VAD](https://github.com/snakers4/silero-vad) ubica los tramos con voz y corta en cada pausa de 0,4 s, con un máximo de 12 s por tramo.
3. **Reconocimiento.** Cada tramo pasa por el modelo elegido, que se ejecuta con [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) y ONNX Runtime.
4. **Frases.** El texto se divide por oraciones, comas o pausas. Parakeet entrega el tiempo de cada palabra; con Canary se estima, con un error cercano a 0,4 s.

Hay dos modelos para elegir. Se usan en su versión comprimida (int8):

| Modelo | Descarga | Palabras erradas | Con murmullo de fondo | Para quién |
|---|---|---|---|---|
| [Canary-180m](https://huggingface.co/nvidia/canary-180m-flash) (por defecto) | 207 MB | 4,4 % | 13,7 % | La mayoría: liviano y rápido. Español e inglés |
| [Parakeet v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) | 672 MB | 2,9 % | 11,8 % | Más precisión, en teléfonos con memoria de sobra (usa ~1,6 GB). Detecta el idioma |

<sub>Medido en un computador con 100 frases en español del conjunto FLEURS. Falta medir velocidad y calidad en teléfonos.</sub>

### Grabar

| Función | Mecanismo |
|---|---|
| M4A o WAV, en tres calidades (16, 44,1 y 48 kHz) | `AudioRecord` lee el micrófono y `MediaCodec` lo comprime a AAC para M4A |
| Recuperación si la app se cierra de golpe | El audio se escribe en trozos que se entienden por sí solos; al abrir la app se rehace el índice del archivo, con sus marcas |
| Avisos de poco espacio y de micrófono en silencio | Si el espacio se agota, detiene y guarda. Si otra app toma el micrófono, lo muestra sin hacer ruido |
| Seguir con la pantalla apagada o en otra app | Servicio en primer plano, con una notificación para pausar, marcar y detener que usa los colores de tu paleta |
| Burbuja sobre otras apps | Una píldora que se arrastra, con grabar, pausar, marcar y detener. Es opcional y pide el permiso Mostrar sobre otras apps |
| Marcas | Guardan el momento exacto. Al reproducir, tocarlas salta a ese punto |
| Ondas que reaccionan al sonido | Siguen el volumen del micrófono. Con voz forman una flor; con otros sonidos, una estrella (desde Android 10, con Silero VAD en vivo) |
| Importar audio y video | Botón **+** o menú Compartir de otras apps |

### Escuchar y trabajar con el texto

| Función | Mecanismo |
|---|---|
| Transcripción en burbujas | Cada frase se guarda con su inicio y su fin; la que suena se resalta y al tocar otra se salta a ella |
| Línea de tiempo | Muestra en color los tramos con voz y en gris los silencios |
| Solo voz | Salta los tramos en los que no se detectó voz |
| Reducir ruido (suave o fuerte) | [GTCRN](https://github.com/Xiaobin-Rong/gtcrn) (rápido) o [DPDFNet2](https://github.com/ceva-ip/DPDFNet) (mayor calidad) estiman el ruido y lo restan mientras suena. El archivo no se modifica |
| Buscar palabras en la transcripción abierta | Resalta las coincidencias y salta entre ellas, sin distinguir tildes |
| Velocidad de 0,75× a 2× | Reproductor Media3 |
| Seguir con la pantalla apagada | Servicio en primer plano, con controles en las notificaciones y la pantalla de bloqueo: pausar y saltar 5 s |
| Orden de la biblioteca | Por fecha, nombre o duración |
| Seguir donde quedó | Al reabrir un audio, continúa en el momento donde lo dejaste |
| Papelera | Lo borrado se puede recuperar durante 30 días |
| Búsqueda | Revisa títulos y transcripciones sin distinguir tildes, y abre el audio en la frase encontrada |
| Corregir el texto | Mantén presionada una burbuja. Si vuelves a transcribir, avisa antes de perder los cambios |
| Exportar | TXT y Markdown, con o sin tiempos, y SRT para subtítulos. Se puede compartir o guardar como archivo |

### Personalizar

| Función | Mecanismo |
|---|---|
| Paletas de uno y dos colores, y colores propios | Se generan en el espacio de color OKLCH con la claridad fija de cada elemento, para que el texto se lea con cualquier color. Las pruebas exigen un contraste mínimo de 4,5:1 |
| Tema claro, oscuro y negro AMOLED | Material 3. En Android 12 o superior también puede usar los colores del fondo de pantalla |
| Fondos: fiestas, jaguar, gatitos, perritos o tu foto | Con intensidad regulable. La foto es una copia que queda dentro de la app |
| Ícono de la app | Nueve combinaciones, más un acceso en la pantalla de inicio con los colores que quieras |
| Lectura | Fuente y tamaño de letra de la transcripción |

### Privacidad y seguridad

- **Permisos.** Micrófono para grabar, notificaciones para controlar la grabación, mostrar sobre otras apps solo si usas la burbuja, internet para descargar modelos y actualizaciones, e instalación de apps para actualizarse.
- **Copia de seguridad.** Los audios y las transcripciones quedan fuera de la copia en la nube de Android; solo se respaldan los ajustes. En Ajustes → Copia de seguridad puedes guardar todo en un archivo ZIP y restaurarlo después, también en otro teléfono. Hazlo antes de desinstalar la app, porque ahí se borran las grabaciones. El ZIP no va cifrado.
- **Actualizaciones.** La búsqueda diaria consulta GitHub, que ve la dirección IP como cualquier sitio web; no se envía nada tuyo ni de tus grabaciones. Antes de instalar, la app verifica la huella SHA-256 del archivo, y que sea la misma app con la misma firma.

## Para desarrollar

Kotlin, Jetpack Compose, Material 3, Room, DataStore y Media3. Requiere JDK 17 o superior y el SDK de Android 34. Gradle descarga sherpa-onnx y verifica su huella.

```
./gradlew assembleRelease       # APK por arquitectura en app/build/outputs/apk/release/
./gradlew testDebugUnitTest     # pruebas
```

| Carpeta en `app/src/main/java/com/woicerec/app/` | Contenido |
|---|---|
| `audio/` | Grabación, importación, reproducción y reducción de ruido |
| `ml/` | Detección de voz, transcripción, división en frases y descarga de modelos |
| `data/` | Base de datos, ajustes y búsqueda |
| `export/` | Exportación a TXT, Markdown y SRT |
| `ui/` | Pantallas, paletas y fondos |
| `logo/`, `update/` | Íconos de la app y actualizaciones |

El paquete se llama `com.woicerec.app` por el nombre anterior del proyecto. El estado de cada función está en [CLAUDE.md](CLAUDE.md).

## Créditos

- Transcripción: [Canary 180M Flash](https://huggingface.co/nvidia/canary-180m-flash) y [Parakeet TDT 0.6B v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3), de NVIDIA, con licencia [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Se usan versiones convertidas a ONNX y comprimidas a int8 por el proyecto sherpa-onnx.
- Voz y ruido: Silero VAD, GTCRN y DPDFNet.
- Ejecución de los modelos: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx).
- Letra de los títulos: [Archivo](https://github.com/Omnibus-Type/Archivo), con licencia SIL OFL 1.1.
- Inspiración visual: [KODA](https://github.com/Ivorisnoob/Koda).

Licencias y textos completos: [avisos de terceros](AVISOS-DE-TERCEROS.md).
