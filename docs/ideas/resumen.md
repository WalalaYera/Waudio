# Idea archivada: pestaña Resumen

**Estado:** descartada por ahora (22-12-2026), porque no se ve necesaria. No hay código escrito; esto guarda la investigación por si se retoma.

## Qué sería

Una pestaña más en el reproductor, con un botón "Resumir". Mostraría un resumen corto, puntos clave y tareas. Cada punto llevaría a su frase en el audio. Todo en el teléfono, con un modelo opcional que se descarga desde Ajustes, como Parakeet.

## Modelos revisados

Datos de la documentación de cada proyecto, sin pruebas propias.

| Opción | Descarga | Evaluación |
|---|---|---|
| Gemma 4 E2B con LiteRT-LM | [2,58 GB](https://developers.google.com/edge/litert-lm/models/gemma-4) | Candidata principal. Licencia Apache 2.0. En un Galaxy S26 Ultra, 676 MB de RAM con GPU y 1.733 MB con CPU (otra fila de la tabla indica 3.283 MB), y unos 50 tokens por segundo. Quizá no sirva en teléfonos modestos |
| Qwen3-0.6B con LiteRT-LM | [586 MB](https://developers.google.com/edge/litert-lm/overview) | Liviana. Riesgo por comprobar: que invente datos en español |
| Gemini Nano con ML Kit | La gestiona Android | Descartada: su API de resumen documenta [inglés, japonés y coreano](https://developers.google.com/ml-kit/genai/summarization/android?hl=de), y funciona en pocos teléfonos |

LiteRT-LM tiene API de Kotlin estable, así que no haría falta el NDK.

## Cómo se haría

1. Comparar Gemma y Qwen en el PC con transcripciones en español, mirando sobre todo si inventan cosas.
2. Agregar el modelo elegido a `ModelManager`, como descarga opcional.
3. Resumir las grabaciones largas por partes y después unir los resúmenes.
4. Pedir al modelo que cite el número de cada frase, para enlazar los puntos con el audio.
5. Liberar el modelo de transcripción antes de cargar este: los dos juntos no caben en memoria.

## Qué hay hoy en la app

La flecha de la biblioteca muestra las primeras 140 letras de la transcripción (`Recording.summary`, calculado en `RecordingRepository.summarize`). No usa ningún modelo y se mantiene.
