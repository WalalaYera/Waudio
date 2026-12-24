# Licencias: qué exige publicar Waudio en GitHub

Revisado el 24-12-2026. Resume los textos oficiales; no es asesoría legal.

**Estado:** los avisos de terceros están en el repo y en el APK desde la 0.17.1. El código propio queda sin licencia por ahora (decisión del usuario).

## Qué exige GitHub

- **No obliga a elegir una licencia.** Sin ella se conservan todos los derechos: nadie más puede copiar, distribuir ni modificar el código ([documentación](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository)).
- **Un repo público sí permite verlo y bifurcarlo** (*fork*) dentro de GitHub ([términos, D.5](https://docs.github.com/en/site-policy/github-terms/github-terms-of-service)).
- **Lo ajeno debe poder publicarse.** Quien sube contenido que no creó responde por cumplir su licencia (términos, D.3). De aquí salen las obligaciones de abajo.

## Qué incluye Waudio

| Componente | Dónde va | Licencia | Qué pide | ¿Cumplido? |
|---|---|---|---|---|
| Letra Archivo | Repo y APK | SIL OFL 1.1 | Incluir copyright y licencia; no venderla sola | ✅ `assets/licencias/Archivo-OFL.txt` |
| Silero VAD | Repo y APK | MIT, © 2020-present Silero Team | Incluir copyright y licencia | ✅ |
| GTCRN | Repo y APK | MIT, © 2024 Rong Xiaobin | Incluir copyright y licencia | ✅ |
| DPDFNet2 | Repo y APK | Apache 2.0, Ceva | Incluir la licencia y conservar los avisos | ✅ |
| Gradle Wrapper | Repo | Apache 2.0 | Incluir la licencia y conservar los avisos | ✅ |
| sherpa-onnx 2.0.4 | APK | Apache 2.0 | Incluir la licencia | ✅ |
| ONNX Runtime | APK | MIT, © Microsoft Corporation | Incluir copyright y licencia. Trae además `ThirdPartyNotices.txt` | ✅ |
| AndroidX, Compose, Media3, Room, Kotlin | APK | Apache 2.0 | Incluir la licencia | ✅ |
| Canary-180m flash | Lo descarga el teléfono | CC-BY-4.0, NVIDIA | Atribución, ver abajo | ✅ |
| Parakeet TDT 0.6b v3 | Lo descarga el teléfono | CC-BY-4.0, NVIDIA | Atribución, ver abajo | ✅ |

Ninguna impide cobrar por la app ni obliga a publicar su código.

### Atribución de los modelos (CC-BY-4.0)

La exige la [sección 3(a)](https://creativecommons.org/licenses/by/4.0/legalcode.en) a quien comparte el material: autor, enlace al original, enlace a la licencia e indicar si se modificó. La app no los redistribuye, porque el teléfono los baja de Hugging Face, pero conviene atribuirlos igual. Será obligatorio si algún día se alojan en otro lado o van dentro del APK.

> Canary 180M Flash y Parakeet TDT 0.6B v3, de NVIDIA, con licencia CC BY 4.0. Se usan versiones convertidas a ONNX y comprimidas a int8 por el proyecto sherpa-onnx.

La página de la conversión de Canary no declara licencia; se aplica la del modelo original.

### GPL

- **sherpa-onnx:** hasta la 1.x incluía eSpeak NG, que es GPL-3.0. Se quitó en la 2.0.0 y su autor confirma que [ya no hay dependencias GPL](https://github.com/k2-fsa/sherpa-onnx/issues/4257). En la biblioteca 2.0.4 que usa Waudio no aparecen los datos ni las funciones de eSpeak. **No volver a una versión 1.x.**
- **KODA** es GPL-3.0. Se tomaron ideas y medidas, nunca código, así que no impone nada. Copiar su código obligaría a publicar Waudio bajo GPL-3.0.

### Dentro de sherpa-onnx

Su biblioteca compilada incluye otros proyectos: OpenFst, kaldifst, kaldi-decoder, kaldi-native-fbank y simple-sentencepiece (Apache 2.0), KISS FFT (BSD de 3 cláusulas), hclust-cpp (estilo BSD), utf8proc y JSON for Modern C++ (MIT) y Eigen (MPL 2.0, que pide indicar dónde está su código fuente). También entran kaldi-native-io y kaldi-hmm-gmm (Apache 2.0). La lista sale de su código y de las rutas que quedan en la biblioteca compilada; ante la duda se incluyó el aviso.

## Dónde están los avisos

- Los textos completos, en `app/src/main/assets/licencias/`: `avisos.txt`, `Archivo-OFL.txt` y `onnxruntime-terceros.txt`. Así van en el repo y en el APK.
- En la app: Ajustes → Ayuda → Licencias (`ui/settings/LicensesCard.kt`).
- En el repo: `AVISOS-DE-TERCEROS.md` y los créditos del README.

Al sumar o actualizar un modelo o una biblioteca, actualizar `avisos.txt`. Si cambia la versión de ONNX Runtime que trae sherpa-onnx, reemplazar también `onnxruntime-terceros.txt` por el de esa versión.

## Licencia del código propio

Decisión del usuario (24-12-2026): sin licencia por ahora, con todos los derechos reservados.

Todas son compatibles con lo que incluye la app.

| Opción | Efecto |
|---|---|
| Sin licencia | Se puede ver y bifurcar en GitHub, pero no reutilizar. Es lo que hay hoy |
| MIT o Apache 2.0 | Cualquiera puede reutilizarlo, también en apps cerradas y de pago. Apache agrega una cesión de patentes |
| GPL-3.0 | Cualquiera puede reutilizarlo, pero quien distribuya una versión debe publicar su código con la misma licencia |

Una licencia abierta no se puede retirar a quien ya recibió esa versión.
