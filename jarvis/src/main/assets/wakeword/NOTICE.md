# Modelos de "Hey Jarvis"

Estos tres modelos vienen de **openWakeWord** (https://github.com/dscripka/openWakeWord),
version 0.5.1:

| Archivo | Que hace | Licencia |
|---|---|---|
| `melspectrogram.onnx` | Convierte el audio en un espectrograma | CC BY-NC-SA 4.0 |
| `embedding_model.onnx` | Extrae rasgos de voz (modelo `speech_embedding` de Google) | CC BY-NC-SA 4.0 (original de Google: Apache 2.0) |
| `hey_jarvis_v0.1.onnx` | Reconoce la frase "Hey Jarvis" | CC BY-NC-SA 4.0 |

Los modelos preentrenados de openWakeWord tienen licencia Creative Commons
Atribucion-NoComercial-CompartirIgual 4.0: se pueden usar en una app personal
como esta, **no** en una app comercial. Atribucion: David Scripka, openWakeWord.
