# JARVIS

Asistente personal para Android, de uso propio (no se publica en Play Store).
La app está **en inglés**, con tema negro AMOLED y acento cian.

- **Identificador:** `com.jarvis.app` (versión de pruebas: `com.jarvis.app.debug`, "JARVIS Dev")
- **Android mínimo:** 8.0 (API 26)
- **Stack:** Kotlin + Jetpack Compose + Material 3 + Room (igual que FocusZone)
- **Internet:** para el clima (Open-Meteo, sin clave y sin GPS), para descargar un
  modelo de IA si lo pides, y para la IA en la nube **solo si la activas**. Todo lo
  demás vive en el celular.
- **Versión actual:** 0.7.1

## Qué hace

| Pestaña | Qué incluye |
|---|---|
| **Today** | Saludo, % de avance del día, clima de tu ciudad, botón para oír el resumen, rutina de la mañana, tareas de hoy (y atrasadas), hábitos de hoy, y **+** para captura rápida |
| **Tasks** | Tareas con *intención de implementación* (James Clear): qué, **cuándo** y **dónde**; primer paso de dos minutos, prioridad, proyecto, repetición, recordatorio y pasos |
| **Habits** | La cuadrícula mensual de tu hoja de cálculo (hábitos × días, con `Count`, `%` y `% del día`), rachas, aviso *"never miss twice"*, meta diaria (agua: 8 vasos) y recordatorios |
| **Brain** | Notas del "segundo cerebro": bandeja de entrada + categorías PARA (Projects, Areas, Resources, Archive), búsqueda, fijar, convertir una nota en tarea, y la lista de **Projects** |
| **Settings** | Nombre, IA, ciudad, alarma, voz, check-ins, captura rápida, "Hey Jarvis", rutina, permisos del celular y copia de seguridad |

Y además: **Ask JARVIS** (chat con IA gratis sobre tu día, v0.6), captura rápida
sin abrir la app (v0.4) y la palabra de activación **"Hey Jarvis"** (v0.5).

**La alarma (5:15 AM por defecto, editable):** suena un tono que sube de volumen,
y a los 20 s JARVIS dice con voz grave algo como:

> *"Good morning, Julian. It's 5:15 AM on Monday, November 16. Right now it's 14
> degrees and overcast in Bogotá. Today's high is 21 and the low is 10, with a 35
> percent chance of rain. First things first: make your bed, do your push-ups,
> organize your space, and drink a big glass of water. You have 2 tasks today.
> First, study calculus at 8:00 AM in the library…"*

Luego el tono vuelve, hasta que toques **I'm up** (repite el resumen una vez, ya
despierto, y muestra la rutina para ir marcándola) o **Snooze**. Si nadie la
apaga en 10 minutos se detiene sola y deja una notificación.

Los hábitos del resumen se dicen solo como cantidad ("10 habits"), no por nombre.

**Check-ins de hábitos (v0.2):** a las **12:00 PM, 5:00 PM y 9:00 PM** (editables)
llega una notificación que pregunta, uno por uno, por los hábitos que aún no
marcaste hoy. Respondes ahí mismo, sin abrir la app, y se llena la cuadrícula:

| Botón | Qué hace |
|---|---|
| **Yes** | Lo marca como hecho y pasa al siguiente |
| **Not today** | No lo vuelve a preguntar hoy (queda sin marcar) |
| **Later** | Lo pregunta en la próxima ronda |
| **+1** / **All 8** | Para hábitos con contador (agua): suma uno o lo completa |

- Un hábito con hora en su plan (p. ej. *read 10 pages at 9:00 PM*) no se pregunta
  antes de esa hora. La última ronda del día pregunta por todo lo pendiente.
- Al terminar sale un resumen corto (*"All caught up · 10 of 10"*) que se va solo.
- Si marcas algo desde la app, la pregunta abierta se actualiza sola.
- **Settings › Habit check-ins:** encender/apagar, cambiar, añadir o quitar horas,
  y **Check in now** para probarlo al momento.
- En cada hábito (pestaña Habits › tocar el hábito) puedes apagar **Ask me in check-ins**.
- Con el celular bloqueado, si ocultas el contenido sensible en Ajustes, solo se ve
  *"Habit check-in"*, nunca el nombre del hábito.
- **Xiaomi:** para que la pregunta aparezca flotando arriba de la pantalla, en
  *Ajustes › Notificaciones › JARVIS Dev* activa **Notificaciones flotantes**
  (en el canal *Habit check-ins*).

## Proyectos (v0.3)

**Brain › Projects** (o *Today › Projects due soon*). Un proyecto es algo con final:
*"Tesis"*, *"Mudanza"*. Cada uno tiene ícono, nombre, **Done when** (cómo sabrás que
terminó), fecha límite y estado (activo, en pausa, terminado).

- Dentro del proyecto ves sus tareas con el % de avance, la **Next action** (la
  siguiente tarea pendiente) y sus notas.
- Las tareas se asignan a un proyecto desde el editor de la tarea (*Project*); las
  notas, desde la nota (o creándolas dentro del proyecto).
- En **Today** aparecen los proyectos que vencen en los próximos días.

## Captura rápida (v0.4)

Para guardar una tarea o una idea en segundos, sin abrir la app:

| Desde | Cómo |
|---|---|
| **Widget** | *Settings › Quick capture › Add widget* (o mantener pulsado el escritorio › Widgets › JARVIS) |
| **Panel rápido** | *Add to quick panel*: botones "JARVIS capture" y "Talk to JARVIS" al bajar la barra de notificaciones |
| **Ícono de la app** | Mantener pulsado el ícono de JARVIS › *New task*, *New note* o *Talk to JARVIS* |
| **Compartir** | Desde cualquier app: *Compartir › JARVIS* abre una nota con el texto o el enlace, lista para guardar |

**Por voz** (*Talk to JARVIS*), en español o inglés (*Settings › Quick capture ›
I speak to JARVIS in*):

| Dices | JARVIS hace |
|---|---|
| *"Agrega a tareas buscar información sobre redes neuronales mañana a las 3"* | Crea la tarea con fecha, hora y recordatorio |
| *"Anota que el libro de Cal Newport es muy bueno"* | Nota en la bandeja de entrada |
| *"Marca lectura"*, *"tomé un vaso de agua"* | Marca el hábito (o suma un vaso) |
| *"¿Qué tengo hoy?"*, *"¿cómo voy con mis hábitos?"* | Te lo dice en voz alta |
| Cualquier otra cosa | Si la IA está encendida, **la IA responde** (v0.6); si no, la guarda como nota |

### Pantalla de voz (v0.7)

Al hablarle a JARVIS (widget, atajo, panel rápido o "Hey Jarvis") se abre una pantalla
completa negra con un **orbe animado** (diseño propio):

| Estado | Cómo se ve |
|---|---|
| **Listening** | Las ondas y la corona de marcas se mueven con el volumen de tu voz |
| **Thinking** | Los anillos giran rápido y un barrido da vueltas |
| **Speaking** | El orbe late con cada palabra que dice JARVIS |

- Ves en vivo lo que vas diciendo y, al final, la respuesta y lo que hizo.
- **Toca el orbe** para dejar de escuchar, callar a JARVIS o volver a hablar.
- Si JARVIS te hace una pregunta, **vuelve a escuchar solo** y recuerda la conversación.
  Si no respondes, se cierra.
- Las respuestas habladas son cortas (1 a 3 frases) y se dicen **en un solo bloque**
  (v0.7.1): el motor de voz de Android deja un silencio entre cada texto que recibe,
  así que JARVIS le pasa todo junto y solo quedan las pausas naturales de puntos y
  comas. Mientras piensa, deja la voz preparada para empezar sin demora.
- La pantalla no se apaga mientras hablas.

## "Hey Jarvis" (v0.5)

*Settings › Hey Jarvis › Listen for "Hey Jarvis"*. Dices **"Hey Jarvis"** (en inglés),
esperas el pitido y das la orden: *"agrega a tareas…"*, *"anota que…"*.

- El reconocimiento de "Hey Jarvis" funciona **sin internet**, en el celular
  (modelos de [openWakeWord](https://github.com/dscripka/openWakeWord)).
  **"Oye Jarvis" todavía no se reconoce**: hay que decir "Hey Jarvis".
- Lo que dices **después** del pitido lo transcribe el reconocimiento de voz de Google.
- **Sensitivity:** *High* te oye desde más lejos pero se activa más por error; *Low* al revés.
- **Que se abra la pantalla de voz (v0.7.1).** En *Settings › Hey Jarvis* hay una
  lista con ✓ / ✗ de lo que necesita:
  - **Appear over other apps** (Android): botón *Allow over other apps*.
  - **Xiaomi: pop-up windows while in the background** y **Xiaomi: show on Lock screen**:
    botón *Open Xiaomi permissions* › *Other permissions* › permitir
    *"Display pop-up windows while running in the background"* y *"Show on Lock screen"*.
    **Sin ellos HyperOS bloquea la ventana en silencio: suena el bip y no se abre nada.**
  - **Open over the lock screen** (Android 14+): botón *Allow over the lock screen*.
- **Con el celular bloqueado**, la pantalla de voz se abre encima del bloqueo (como la
  alarma) y enciende la pantalla.
- **Si la ventana no aparece** en 1,5 segundos (o se sabe que Xiaomi la bloquea),
  suena un **segundo bip** y JARVIS te escucha igual, solo con la voz: responde
  hablando y en una notificación. Te avisa una vez cómo arreglarlo. Tras 2 fallos
  seguidos ya no intenta abrirla hasta que abras la app.
- Mientras está encendido, el micrófono queda abierto (verás una notificación y el
  indicador del micrófono) y gasta algo de batería. **Tras reiniciar el celular,
  abre JARVIS una vez** para que vuelva a escuchar (Android no deja abrir el
  micrófono solo al encender).

## IA gratis: Ask JARVIS (v0.6)

**Today › Ask JARVIS** (o *Settings › AI › Ask JARVIS*) es un chat que responde con
tus tareas, hábitos, proyectos y notas: *"Plan my day"*, *"What's overdue?"*,
*"¿Cómo voy con mis hábitos esta semana?"*. Responde en el idioma en que preguntes.
Cada respuesta se puede **leer en voz alta**, **guardar como nota** o **copiar**.

En *Settings › AI › JARVIS thinks* eliges el motor:

| Motor | Ventajas | Lo malo |
|---|---|---|
| **On this phone** | Privado: nada sale del celular. Gratis y sin internet una vez descargado el modelo | Descarga grande, respuestas más lentas (de unos segundos a un minuto), gasta batería |
| **Cloud (free key)** | Rápido y más listo | Lo que JARVIS comparte viaja por internet; los planes gratis tienen límite diario |
| **Off** | — | Sin chat; las órdenes de voz desconocidas se guardan como nota |

### En el celular (sin internet)

Elige un modelo y pulsa **Download** (mejor con Wi‑Fi). Se guarda en la carpeta de
la app; **Delete** lo borra. Fuente: [Hugging Face · litert-community](https://huggingface.co/litert-community)
(licencia Apache 2.0), con el motor LiteRT-LM de Google.

| Modelo | Tamaño | Cómo responde |
|---|---|---|
| **Gemma 4 E2B** (recomendado) | 2.5 GB | Las mejores respuestas en español e inglés. Necesita unos 3 GB de memoria libre |
| Qwen2.5 1.5B | 1.6 GB | Bien para preguntas sencillas, pero a veces inventa |
| Qwen3 0.6B | 343 MB | Rápido pero se equivoca a menudo: solo para probar |

También puedes **importar** cualquier archivo `.litertlm` que tengas en el celular.
El modelo se carga al preguntar y se libera tras 3 minutos sin uso.

### En la nube (con tu clave gratis)

1. *Settings › AI › Service*: **Groq** (recomendado, muy rápido), **Gemini** u **OpenRouter**.
2. *API key* › **Get a free key** abre la página para crearla
   ([Groq](https://console.groq.com/keys), [Google AI Studio](https://aistudio.google.com/apikey),
   [OpenRouter](https://openrouter.ai/keys)). Cópiala y pégala.
3. *Model: Automatic* elige el mejor modelo gratis que ofrezca el servicio; puedes
   cambiarlo. **Test the connection** lo comprueba.

- **Gemini gratis:** Google puede usar lo que envíes para mejorar sus productos.
  JARVIS lo advierte en amarillo.
- **OpenRouter:** solo se ofrecen los modelos `:free`.
- **Custom:** cualquier servidor compatible con OpenAI (por ejemplo Ollama en tu PC).
- La clave se guarda aparte en el celular y **no entra en la copia de seguridad**
  ni en las copias de Android.

### Send to Claude (gratis con tu cuenta de Claude)

**Send to Claude** copia un resumen de tus datos al portapapeles y lo comparte con la
app de Claude (si no está instalada, eliges la app). Allí puedes preguntar lo que
quieras. No necesita clave.

### La IA hace cosas por ti (v0.7)

Además de responder, la IA puede **crear tareas** (con fecha, hora y recordatorio),
**guardar notas**, **marcar hábitos** y **completar tareas**. Funciona hablando o en
el chat: *"necesito que me agendes subir el proceso de SAP hoy a las 6 de la tarde"*,
*"ya llamé al banco"*, *"anota el libro Deep Work"*.

- Lo que hizo aparece debajo de la respuesta en cian: *✓ Task added: … · Today, 6:00 PM*.
- **Undo** lo deshace todo de una vez.
- Como mucho 5 cosas por respuesta. Nunca borra nada.
- Por dentro: la IA escribe al final una línea `ACTIONS: [...]` (que no ves ni oyes) y
  JARVIS la ejecuta (`ai/AiActions.kt` y `ai/ActionRunner.kt`).

### Si un servicio falla, prueba otro (v0.7)

Los planes gratis a veces dicen *"límite alcanzado"* o *"servicio saturado"*. Con
*Settings › AI › If it fails, try other models and keys* (activado por defecto), JARVIS:

1. prueba otros 2 modelos del mismo servicio (en OpenRouter, al final, `openrouter/free`,
   que busca solo uno libre);
2. si sigue fallando o la clave no sirve, usa **tus otras claves guardadas**, en este
   orden: Groq, OpenRouter y Gemini (Gemini al final por privacidad).

Como mucho 4 intentos y 45 segundos. Debajo de la respuesta ves quién respondió, con
*(backup)* si no fue tu modelo elegido. Consejo: guarda una clave de Groq **y** una de
OpenRouter para que casi nunca falle.

### Privacidad

- *What the AI can see:* apaga Tasks, Projects, Habits o Notes si no quieres compartirlos.
- En cada hábito: **Privacy › Private from AI** lo oculta siempre.
- *About me* (hasta 1200 caracteres): lo que quieras que la IA sepa de ti.
- La rutina de la mañana y la alarma no se comparten.

## Instalarla

1. En Android Studio: **Git › Pull…** y luego **File › Sync Project with Gradle Files**.
   Espera a que termine (la primera vez descarga librerías nuevas). Si aparece
   *"AGP Upgrade Assistant"*, **no lo ejecutes**: el proyecto ya usa Gradle 8.14.3 y AGP 8.13.
2. En el desplegable junto a **Run ▶** elige **jarvis** y pulsa **Run ▶**.
   Se instala como **JARVIS Dev**.
3. En la bienvenida: tu nombre, tu **ciudad** (se busca por nombre, sin GPS) y la
   hora de la alarma. Acepta el permiso de notificaciones.

El APK de pruebas pesa unos **81 MB** desde la v0.6 (incluye el motor de IA del
celular). Los modelos de IA no van dentro: se descargan aparte si los pides.

Para la versión final firmada (**JARVIS**), los mismos pasos que en FocusZone
(*Build › Generate Signed App Bundle or APK…*), eligiendo el módulo **jarvis**;
puedes usar la misma llave `.jks`. Para pasar tus datos de "JARVIS Dev" a
"JARVIS": **Settings › Backup › Export** en una, **Import** en la otra.

## Ajustes del Xiaomi (imprescindibles para que la alarma suene)

Dentro de la app, **Settings › Make the alarm reliable** muestra qué falta y te
lleva a cada ajuste. En HyperOS/MIUI hay que hacer además, en
**Ajustes › Aplicaciones › JARVIS Dev**:

1. **Inicio automático:** activado (sin esto, tras reiniciar el celular no hay alarma
   hasta que abras la app).
2. **Ahorro de batería:** *Sin restricciones*.
3. **Otros permisos:** permitir **Mostrar en la pantalla de bloqueo** y
   **Mostrar ventanas emergentes mientras se ejecuta en segundo plano**
   (para que la pantalla de la alarma aparezca con el celular bloqueado).
4. **Candado en recientes** (mantén pulsada la tarjeta de la app › 🔒), como en FocusZone.
5. Sube el **volumen de alarma** del celular: el tono y la voz suenan por ese volumen.

**Prueba antes de fiarte:** *Settings › Test alarm* la hace sonar al momento.
Pruébala también con la pantalla apagada y bloqueada, y programa una alarma real
para dentro de unos minutos. Mientras no compruebes que te despierta, deja tu
alarma de siempre como respaldo.

## La voz (grave, masculina, en inglés)

JARVIS usa el motor de texto a voz del celular. Para que suene bien:

1. Instala **"Servicios de voz de Google"** (*Speech Recognition & Synthesis*)
   desde Play Store si no lo tienes. JARVIS lo usa automáticamente si está instalado.
2. *Settings › Voice settings* › motor de Google › ⚙ › **Instalar datos de voz** ›
   descarga **English (United Kingdom)** e **English (United States)**.
3. En JARVIS: **Settings › Voice**. *Automatic* elige la voz masculina que encuentre
   (prefiere la británica). Android no dice si una voz es de hombre o de mujer, así
   que la elección automática es una deducción por el nombre de la voz: **toca cada
   voz de la lista para oírla y quédate con la que más te guste.**
4. **Voice tone:** *Deep* (por defecto) o *Very deep* bajan el tono de cualquier voz.
   **Voice speed** cambia la velocidad. **Test voice** dice una frase de prueba.

## Copia de seguridad

**Settings › Backup › Export** guarda un archivo `jarvis-backup-FECHA.json` donde
elijas (Drive, Descargas…). **Import** reemplaza TODO lo que haya por el contenido
del archivo. No hay sincronización en la nube: haz una copia de vez en cuando.

## Pruebas automáticas (262)

Corren en el PC, sin celular. En Android Studio: panel izquierdo ›
`jarvis/kotlin+java/com.jarvis.app (test)` › clic derecho › **Run 'Tests in…'**.

| Carpeta | Qué prueba |
|---|---|
| `logic/` (156) | Próxima alarma, repeticiones, intenciones, rachas y porcentajes, listas de tareas, proyectos, el texto del resumen, lectura del clima, elección de voz, voz sin silencios entre frases, check-ins, órdenes de voz (español e inglés, frases naturales y repetidas), lo que se le pasa a la IA, copia de seguridad |
| `android/` (75) | Con un Android simulado (Robolectric): base de datos y acciones, lo que queda programado en AlarmManager, la alarma de principio a fin, los check-ins, la captura rápida y la pantalla de voz, "Hey Jarvis" (ventana, bloqueo, Xiaomi y respaldo por voz), el chat con la IA (con servidores falsos): acciones con Undo y respaldo entre modelos y servicios, la actualización de la base de datos sin perder datos, y un recorrido por las pantallas |
| `ai/` (18) | Elegir modelo y respaldos, leer las acciones de la IA, limpiar las respuestas, errores de la nube (clave mala, límite gratis, sin internet) |
| `capture/` (6) | Las cuentas del orbe animado (volumen, pulsos de cada palabra, ondas) |
| `voice/` (7) | El detector de "Hey Jarvis" con audio real, y cómo se muestra JARVIS según los permisos |

La prueba de la IA del celular con un modelo de verdad se salta salvo que la pidas
(necesita Java 25 y un archivo `.litertlm`):
`./gradlew :jarvis:testDebugUnitTest --tests '*LocalAiTest*' -PaiModel=/ruta/modelo.litertlm -PaiJava=/ruta/jdk-25`

Para guardar además una imagen de cada pantalla en `jarvis/build/screenshots/`,
en la pestaña **Terminal**: `./gradlew :jarvis:testDebugUnitTest -Pscreenshots`

> Lo que estas pruebas **no** pueden comprobar (hace falta el celular): que el tono
> y la voz se oigan, cómo suena cada voz, que HyperOS deje abrir la pantalla sobre
> el bloqueo, que "Hey Jarvis" te oiga en tu cuarto, y la velocidad de la IA en tu
> celular. Por eso existen *Test alarm* y *Test the connection*.

## Mapa del código

```
jarvis/src/main/java/com/jarvis/app/
  JarvisApp.kt, MainActivity.kt   Arranque de la app
  logic/                          Reglas puras, sin Android (con tests)
    AlarmTime.kt                    Cuándo suena la próxima alarma
    Recurrence.kt                   Siguiente fecha de una tarea que se repite
    Intention.kt                    "I will [what] at [time] in [place]." / "After…, I will…"
    HabitStats.kt                   Rachas, never miss twice, % del mes y del día
    TaskLists.kt                    Secciones, orden, búsqueda, hora del recordatorio
    Briefing.kt                     El texto que JARVIS dice por la mañana
    Weather.kt                      Direcciones y lectura de Open-Meteo
    Voices.kt                       Elegir la voz grave y masculina
    CheckIns.kt                     Qué hábitos preguntar en cada check-in y cómo
    Projects.kt                     Avance, siguiente acción y fechas de los proyectos
    VoiceCommands.kt, DateParser.kt Entender "agrega a tareas… mañana a las 3"
    AiContext.kt                    El resumen de tus datos que lee la IA (y reglas de idioma)
    Days.kt, Formats.kt, Notes.kt, DayProgress.kt, DaySummary.kt
  data/                           Base de datos Room, ajustes, clima, copia
    Entities.kt, Daos.kt            Tablas y consultas
    AppDatabase.kt                  jarvis.db + datos iniciales (tus 10 hábitos y la rutina)
    Repo.kt                         TODAS las acciones (crear, marcar, borrar…)
    Settings.kt, WeatherRepo.kt, Backup.kt, AppGraph.kt
  alarm/                          Alarma de la mañana y voz
    AlarmScheduler.kt               Programa la alarma en AlarmManager
    AlarmService.kt                 La hace sonar y hablar (servicio en primer plano)
    AlarmActivity.kt                Pantalla sobre el bloqueo
    Speaker.kt                      Texto a voz (todo en un bloque: ver logic/SpeechChunks.kt)
    BriefingLoader.kt               Junta clima + rutina + tareas + hábitos de hoy
    AlarmReceiver.kt, BootReceiver.kt, AlarmState.kt
  reminders/                      Recordatorios de tareas y hábitos (notificaciones)
    CheckIns.kt                     Las preguntas del día y sus botones (Yes / Not today / Later)
  capture/                        Captura rápida
    CaptureActivity.kt              La ventanita para escribir, y la pantalla de voz
    VoiceOrb.kt                     El orbe animado (ondas y anillos) de la pantalla de voz
    VoiceActions.kt                 Ejecuta lo que dijiste (tarea, nota, hábito, IA)
    CaptureWidget.kt, CaptureTiles.kt, Shortcuts.kt, Dictation.kt
  voice/                          "Hey Jarvis"
    WakeWordDetector.kt             Los 3 modelos ONNX que reconocen la frase
    WakeWordService.kt              Escucha en segundo plano y abre la pantalla de voz
    WakeRoute.kt                    Ventana, encima del bloqueo o solo voz; permisos de Xiaomi
  ai/                             IA gratis
    Assistant.kt                    Decide celular o nube y arma la pregunta
    LocalAi.kt, ModelFiles.kt       Modelo en el celular (LiteRT-LM): cargar, descargar, importar
    CloudAi.kt, AiModels.kt         Groq / Gemini / OpenRouter / propio, y elegir modelo
    AskSession.kt, AiText.kt        El chat y limpiar las respuestas para pantalla y voz
    AiActions.kt, ActionRunner.kt   Lo que la IA pide hacer (tareas, notas, hábitos) y deshacerlo
    ClaudeShare.kt                  Send to Claude
  ui/                             Pantallas (Compose)
    JarvisRoot.kt                   Navegación: pestañas y editores
    TodayScreen.kt, TasksScreen.kt, TaskEditor.kt, HabitsScreen.kt, HabitEditor.kt,
    BrainScreen.kt, ProjectsScreen.kt, SettingsScreen.kt, SetupScreen.kt, RoutineEditor.kt,
    AskScreen.kt, AiSettings.kt
    components/, theme/             Piezas comunes, colores y tipografía
```

**Para cambiar…**
- los hábitos o la rutina iniciales: `data/AppDatabase.kt` › `Seed` (solo afecta a
  instalaciones nuevas; en la app se editan desde Habits y Today › ✎).
- lo que dice JARVIS: `logic/Briefing.kt`.
- las frases de voz que entiende: `logic/VoiceCommands.kt`.
- las instrucciones de la IA: `logic/AiContext.kt` › `systemPrompt`.
- los colores: `ui/theme/Color.kt`.

## Permisos declarados y para qué

| Permiso | Para qué |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Clima y buscador de ciudades (Open-Meteo), descargar modelos de IA, IA en la nube |
| `POST_NOTIFICATIONS` | Recordatorios y notificación de la alarma |
| `USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM` | Sonar al minuto exacto |
| `USE_FULL_SCREEN_INTENT` | Pantalla de alarma sobre el bloqueo |
| `FOREGROUND_SERVICE` (+`MEDIA_PLAYBACK`) | Servicio que hace sonar la alarma y habla |
| `RECEIVE_BOOT_COMPLETED` | Reprogramar alarma y recordatorios al encender |
| `WAKE_LOCK`, `VIBRATE` | Mantener el celular despierto mientras suena, y vibrar |
| `RECORD_AUDIO`, `FOREGROUND_SERVICE_MICROPHONE` | "Hey Jarvis" (solo si lo enciendes; se pide al activarlo) |
| `SYSTEM_ALERT_WINDOW` | Abrir la ventana de JARVIS sobre otras apps al llamarlo |

No pide ubicación, cámara ni contactos. El micrófono solo se usa si enciendes
"Hey Jarvis" o pulsas *Talk to JARVIS*.

## Hoja de ruta

| Fase | Qué incluye | Estado |
|---|---|---|
| 1 | Tareas, hábitos, rutina, alarma con voz y clima, recordatorios, copia de seguridad | ✅ Hecho (falta probar en el celular) |
| 1.1 | Check-ins: JARVIS pregunta por tus hábitos durante el día y respondes desde la notificación | ✅ Hecho (v0.2) |
| 2 | Notas tipo segundo cerebro (bandeja + PARA + búsqueda) | ✅ Básico hecho |
| 2.1 | Proyectos con avance, fecha límite y siguiente acción | ✅ Hecho (v0.3) |
| 2.2 | Captura rápida: widget, panel rápido, atajos, compartir y voz | ✅ Hecho (v0.4) |
| 2.3 | "Hey Jarvis" sin internet | ✅ Hecho (v0.5) |
| 3 | IA gratis: en el celular, en la nube con clave gratis, o en la app de Claude | ✅ Hecho (v0.6) |
| 3.1 | La IA crea tareas, notas y marca hábitos; respaldo entre servicios; pantalla de voz con orbe | ✅ Hecho (v0.7) |
| — | Ideas: respuestas que se oyen mientras llegan (streaming), "Oye Jarvis" en español, Google Calendar en el resumen | Pendiente |

Datos del clima: [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).
Modelos de "Hey Jarvis": openWakeWord, CC BY-NC-SA 4.0 (uso personal, no comercial;
ver `src/main/assets/wakeword/NOTICE.md`). Modelos de IA del celular: Apache 2.0.
