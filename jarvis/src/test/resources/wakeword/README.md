# Clips de prueba de "Hey Jarvis"

Audio sintetizado con Piper TTS (https://github.com/rhasspy/piper), 16 kHz, 16 bits,
mono, con 1 s de silencio antes y despues. Puntuacion maxima de la implementacion de
referencia (openWakeWord en Python, ONNX) al generarlos:

| Clip | Voz | Frase | Referencia |
|---|---|---|---|
| hey_jarvis_lessac | en_US lessac | "Hey Jarvis" | 0.997 |
| hey_jarvis_ryan | en_US ryan | "Hey Jarvis!" | 0.999 |
| hey_jarvis_alan | en_GB alan | "Hey Jarvis." | 0.996 |
| hey_jarvis_es | es_MX claude | "Hey Yarvis" (acento espanol) | 0.907 |
| oye_jarvis_es | es_MX claude | "Oye Yarvis" | 0.003 |
| neg_morning | en_US lessac | "Good morning, how are you doing today?" | 0.000 |
| neg_tareas | es_MX claude | "Agrega a tareas comprar pan y leche." | 0.000 |
| neg_noise | — | ruido blanco | 0.181 |
| neg_silence | — | silencio | 0.000 |
