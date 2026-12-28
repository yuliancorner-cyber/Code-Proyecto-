# FocusZone

App Android de **enfoque para estudiar**, de uso personal (no se publica en Play Store).

La idea: dejas el celular boca abajo dentro de una "zona de enfoque" marcada sobre tu
escritorio, arranca un cronómetro, y si lo levantas antes de tiempo la app te avisa y
pierdes la recompensa. Al completar la sesión ganas créditos de "tiempo de pantalla".

- **Package / identificador:** `com.focuszone.app`
- **Android mínimo:** 8.0 (API 26)
- **Stack:** Kotlin + Jetpack Compose + Material 3

---

## Estado actual: versión 1.8.0 (el bloqueo se reactiva solo)

Se puede usar a diario: eliges una meta, dejas el celular boca abajo, corre el
cronómetro, y si lo levantas antes de tiempo te avisa y pierdes la recompensa.
Durante la sesión el celular entra en No molestar. Las apps que marques como
distractoras quedan bloqueadas **siempre**: fuera de las sesiones puedes abrirlas
un rato gastando el saldo que ganaste ese día.

Desde la v1.1 también se pueden bloquear **secciones** sin bloquear la app
entera: la pestaña **Novedades de WhatsApp** (estados y canales) y las
**Historias** y **Reels de Instagram**. Desde la v1.2, además, **Instagram: solo
chats**, y desde la v1.6 el **Inicio de Instagram** (el feed). Ver *"Bloqueo
de secciones"* más abajo.

Desde la v1.4 el bloqueo de apps y secciones puede depender de un **horario**
y/o un **lugar** (p. ej. "lunes a viernes de 8 a 12 en la biblioteca"). Ver
*"Cuándo bloquear"* más abajo.

Desde la v1.5 hay **modo dormir**: de la hora de dormir a la de despertar el
teléfono queda bloqueado (salvo alarmas, llamadas y las apps que permitas). Ver
*"Modo dormir"* más abajo.

### Hoja de ruta

| Fase | Qué incluye | Estado |
|---|---|---|
| 0 | Proyecto Kotlin + Compose que compila e instala | ✅ Hecho |
| 1 | MVP: zona simple sobre la cámara, detección boca-abajo por sensores, cronómetro, pantalla de bloqueo, créditos en Room | ✅ Hecho |
| 2 | Zona AR real con ARCore (colocar, arrastrar, redimensionar, rotar) | Pendiente (opcional) |
| 3a | No molestar automático + bloqueo de apps distractoras **durante la sesión** | ✅ Hecho |
| 3b | Apps distractoras bloqueadas **siempre**; se desbloquean gastando los minutos ganados | ✅ Hecho |
| 4 | Historial de sesiones y estadísticas de créditos | ✅ Hecho |
| 5 | Ícono, splash, modo oscuro, APK final firmado, PIN de configuración | ✅ Hecho |

### Reglas de una sesión

| Regla | Valor |
|---|---|
| Metas disponibles | 15, 25, 45 o 60 min |
| Recompensa | 1 min de pantalla por cada 5 de estudio (25 min → +5 min) |
| Para arrancar | Boca abajo y quieto durante 2 s |
| Para dar la alerta | Fuera de posición durante 0,7 s (un golpe a la mesa no cuenta) |
| Tolerancia | 5 s para volver a dejarlo; si no, se cancela sin créditos |
| Durante la alerta | El cronómetro se pausa |

### Reglas del saldo

| Regla | Valor |
|---|---|
| Saldo de hoy | Minutos ganados hoy − minutos gastados hoy |
| Reinicio | A medianoche: lo no gastado se pierde |
| Cómo se gasta | Al abrir una app bloqueada eliges 5, 10 o 15 min (o lo que te quede), se descuentan al momento |
| Durante el desbloqueo | **Todas** tus apps distractoras quedan libres; al acabarse te saca de la app |
| Durante una sesión | Bloqueadas siempre, tengas saldo o no |
| Sin saldo | No hay desbloqueo de emergencia |

**Limitación honesta:** con el celular boca abajo la cámara no ve nada (la trasera
apunta al techo), así que la zona sirve para *colocarlo*, y lo que vigila la sesión
son los sensores. En la Fase 1 la zona es una guía fija en pantalla; en la Fase 2
quedará anclada al escritorio con ARCore.

---

## Cómo actualizar tu copia (cada vez que haya una fase nueva)

En Android Studio: menú **Git › Pull…** (o el botón ↙ azul de arriba) y acepta.
Descarga los cambios de GitHub. Luego **Run ▶**.

## Fase 5: APK final

### Dos apps: FocusZone y FocusZone Dev

| | **FocusZone** | **FocusZone Dev** |
|---|---|---|
| Qué es | La versión final, para usar a diario | La versión de pruebas |
| Cómo se instala | APK firmado (ver abajo) | Botón **Run ▶** de Android Studio |
| Identificador | `com.focuszone.app` | `com.focuszone.app.debug` |
| Datos | Los suyos | Los suyos (separados) |

Pueden estar instaladas a la vez. **Activa el servicio de accesibilidad solo en
una de las dos**, o ambas bloquearán a la vez.

### Generar el APK firmado (Android Studio)

1. **Build › Generate Signed App Bundle or APK…** › elige **APK** › Next.
2. *Key store path* › **Create new…**
   - **Key store path:** fuera del proyecto, p. ej.
     `C:\Users\hpp\Documents\FocusZone-llave\focuszone.jks`
   - **Password** (dos veces) y, en *Key*: **Alias** `focuszone`, su **Password**,
     *Validity* 25 años, y en *Certificate* al menos tu nombre. OK.
3. Next › variante **release** › **Create**.
4. Al terminar, aviso abajo a la derecha › **locate**: el archivo es
   `app\release\app-release.apk`.

> ⚠️ **Guarda el archivo `.jks` y sus contraseñas para siempre** (copia en la nube
> o en un USB, y las contraseñas en un gestor). Sin esa llave no podrás instalar
> futuras versiones encima: tocaría desinstalar y perder los datos otra vez.
> Nunca lo subas a GitHub (ya está excluido en `.gitignore`).

### Instalarlo en el celular

> ⚠️ **Se pierden las sesiones, el saldo y el historial actuales.** La app que
> tienes ahora está firmada con la llave de desarrollo; Android no deja instalar
> encima una con otra firma.

1. **Desinstala FocusZone** (mantén pulsado el ícono › Desinstalar).
2. Conecta el celular por USB en modo **Transferencia de archivos** y copia
   `app-release.apk` a la carpeta **Download** del celular.
3. En el celular abre la app **Archivos** › Download › toca el APK › **Instalar**.
   Si pide permiso para "instalar apps desconocidas", concédelo a Archivos.
   Si Xiaomi muestra un análisis de seguridad, **Continuar / Instalar de todos modos**.
4. Abre FocusZone y vuelve a dar los permisos: cámara, notificaciones, y en ⚙
   accesibilidad, No molestar y ventanas en segundo plano. Revisa también
   **Ahorro de batería › Sin restricciones** e **Inicio automático**.

### Futuras versiones

Mismos pasos, **con la misma llave `.jks`** (Choose existing…), y se instala
encima conservando los datos. El `versionCode` de `app/build.gradle.kts` debe
subir en cada versión (lo subiré yo con cada cambio).

## Cómo probar la Fase 4

En el panel superior de inicio, toca **📊** (encima del ⚙). Verás:

| Sección | Qué muestra |
|---|---|
| **Racha** | Días seguidos con al menos una sesión completada (si hoy aún no estudiaste, cuenta hasta ayer) |
| **Éxito** | % de sesiones completadas frente a canceladas |
| **Tiempo total de enfoque** | Minutos con el celular boca abajo desde el principio (incluye lo estudiado en sesiones canceladas) |
| **Gráfica de la semana** | Minutos de enfoque de los últimos 7 días; toca una barra para ver su valor |
| **Saldo de pantalla** | Ganado y gastado hoy, y desde el principio |
| **Historial** | Últimas 30 sesiones y desbloqueos, con fecha y minutos |

Sin celular: abre `ui/PantallaEstadisticas.kt` y pulsa **Split** para ver la
pantalla con datos de ejemplo en tema claro y oscuro.

## Cómo probar la Fase 3b

Requiere los permisos de la Fase 3a (accesibilidad y No molestar, en ⚙) y al
menos una app marcada como distractora.

1. **Sin saldo:** si hoy no has completado ninguna sesión, abre una app bloqueada
   desde el menú de apps. Te devuelve al inicio y FocusZone muestra
   *"X está bloqueada · Hoy no te queda saldo"*.
2. **Ganar saldo:** completa una sesión de 15 min → *Saldo de hoy: 3 min* en el
   panel superior.
3. **Gastar:** abre la app bloqueada → elige **3 min** → se abre sola. En FocusZone
   el panel muestra *"🔓 Apps libres · quedan 02:59"* con el botón **Bloquear ya**.
4. **Que te saque:** quédate dentro de la app hasta que pasen los 3 min → te
   devuelve al inicio y FocusZone vuelve a preguntar.
5. **Bloquear ya:** desbloquea, vuelve a FocusZone y pulsa **Bloquear ya** → la
   app vuelve a estar bloqueada (los minutos no se devuelven).
6. **Durante una sesión** las apps siguen bloqueadas aunque tengas saldo.

> **Sobre la disciplina:** siempre puedes desmarcar apps en ⚙ o desactivar el
> servicio en Ajustes (Ajustes nunca se bloquea, por seguridad). La app pone
> fricción, no cerrojos.

### Activar los permisos (Fase 3a, una sola vez)

En la app, toca **⚙**:

- **Servicio de accesibilidad** → **Activar** → *Apps descargadas* /
  *Servicios instalados* › **FocusZone: bloqueo de apps** › actívalo. Si sale gris
  o *"Ajuste restringido"*: Ajustes › Aplicaciones › FocusZone › **⋮** ›
  **Permitir ajustes restringidos**, y repite.
- **Acceso a No molestar** → **Activar** → permite FocusZone.

- **Ventanas en segundo plano (Xiaomi)** → **Abrir ajustes de FocusZone** →
  **Otros permisos** › *Mostrar ventanas emergentes mientras se ejecuta en segundo
  plano* › **Permitir**. Sin esto, al abrir una app bloqueada solo vuelves al
  escritorio y FocusZone no aparece.

Luego marca tus apps distractoras en la lista de abajo.

### Clave de la configuración

La pantalla **⚙** está protegida con un **PIN de 4 a 8 números**:

- **La primera vez** que tocas ⚙ creas la clave (escribirla y repetirla).
- **Después**, ⚙ siempre la pide. Al salir de ⚙, o si la app pasa más de
  2 minutos en segundo plano, se vuelve a pedir.
- **Para cambiarla:** dentro de ⚙ › *Clave de acceso* › **Cambiar clave**: pide la
  clave **actual** y luego la nueva dos veces.
- **Tras 5 fallos seguidos** hay que esperar 30 s (luego 60 s, 90 s… hasta 5 min).
- Se guarda solo un *hash* (PBKDF2 con sal), nunca el número.

> ⚠️ **Si la olvidas no se puede recuperar.** La única salida es Ajustes ›
> Aplicaciones › FocusZone › Almacenamiento › **Borrar datos**, que borra también
> sesiones, saldo e historial.
>
> La clave protege la configuración *dentro* de FocusZone. Android siempre deja
> desactivar el servicio de accesibilidad desde sus propios Ajustes.

### Si deja de bloquear

HyperOS "limpia" las apps en segundo plano y con ello detiene el servicio de
accesibilidad (a veces sigue "activado" en Ajustes pero no funciona, a veces el
sistema lo apaga). FocusZone se defiende así (desde la v1.0.1):

- **Guardián:** mientras haya apps marcadas, un servicio permanente con la
  notificación discreta *"FocusZone protege tus apps"* hace que el sistema
  la mate mucho menos. Arranca solo al abrir la app y al encender el celular.
- **Se reactiva sola (v1.8):** si el sistema apaga o detiene el servicio de
  accesibilidad, FocusZone lo vuelve a encender en un minuto o menos. Necesita
  un permiso que se da **una sola vez** desde el PC (el mismo que restaura el
  DNS: si ya lo diste, no hay que repetirlo). Pasos en *Protección del
  teléfono › Restauración automática*.
- **Vigilante:** si no puede reactivarse, llega la notificación *"El bloqueo de
  apps se detuvo"*: tócala, desactiva y vuelve a activar FocusZone en
  Accesibilidad.

**Límite honesto:** si algo **fuerza el cierre** de FocusZone (limpiar recientes,
la app Seguridad, «Forzar detención»), Android no la deja hacer nada hasta que
vuelva a abrirse. En cuanto se abre, lo primero que hace es reactivar el bloqueo.
Por eso el candado 🔒 de abajo sigue siendo importante.

**¿Por qué se cayó?** En ⚙ › **Últimas caídas del bloqueo** está cuándo se cayó,
por qué (según el registro de Android 11 o superior) y cuánto tardó en volver. La
línea gris es el texto técnico: si se repite mucho o dice *Error de FocusZone*,
comparte una captura. Todo queda en tu teléfono.

**Para apagar la accesibilidad a mano**, desactiva antes ⚙ › **Reactivar sola**;
si no, se vuelve a encender al momento.

Ajustes de Xiaomi que **más** ayudan (hazlos todos):

1. **Bloquear FocusZone en recientes:** abre la vista de apps recientes,
   mantén pulsada la tarjeta de FocusZone › **candado 🔒**. Así *"Limpiar todo"*
   no la cierra.
2. Ajustes › Aplicaciones › FocusZone › **Ahorro de batería › Sin
   restricciones** e **Inicio automático** activado.
3. App **Seguridad** › ⚙ (arriba a la derecha) › desactiva **"Limpiar memoria
   al bloquear la pantalla"** (o *"Liberar memoria"*), si existe en tu versión.
4. No ocultes la notificación del guardián: si la silencias da igual, pero no
   desactives su canal.

### Bloqueo de secciones (v1.1)

En ⚙ › **Secciones de apps** marca lo que quieras bloquear. Siguen las mismas
reglas que las apps: en sesión, siempre bloqueadas; fuera de ella, al entrar te
saca de la app (antes pulsa "atrás" para que, al volver, quedes en Chats o en el
Inicio) y FocusZone ofrece desbloquear con tu saldo.

**Una sola vez:** tras actualizar a la v1.1, en Ajustes › Accesibilidad
desactiva y vuelve a activar FocusZone. Ahora necesita ver la estructura de
la pantalla de WhatsApp e Instagram (qué pestaña está abierta), y Android
puede mostrar un aviso más serio al activarlo. Nunca lee tus mensajes.

Cómo probarlo:
1. Marca *Novedades de WhatsApp*. Abre WhatsApp: en Chats no pasa nada. Toca
   **Novedades** → te saca y aparece *"Bloqueado: Novedades de WhatsApp"*.
2. Marca *Reels de Instagram*. Toca la pestaña **Reels** → te saca. Prueba
   también abrir un reel desde un chat.
3. Marca *Historias de Instagram*. Toca una historia de la fila de arriba → te saca.
4. Desbloquea 5 min con saldo: todo queda libre ese rato.

**Instagram: solo chats (v1.2).** Con esta casilla solo puedes usar los mensajes
directos. Desde la v1.2.1, en cuanto sales de los chats (inicio, Reels, una
historia, un perfil, un reel que te mandaron) una **cortina** de FocusZone tapa
Instagram al instante y, detrás, FocusZone toca él mismo el botón de mensajes
para devolverte a los chats (si no puede, prueba el enlace a la bandeja y luego
"atrás"). Mientras estás en Instagram revisa la pantalla unas 3 veces por
segundo. La cortina tiene tres botones: *Ir a mis chats*, *Desbloquear con saldo*
y *Salir de Instagram*. Funciona también durante una sesión. Para usar Instagram
completo hace falta saldo, que solo se gana estudiando.

Si Instagram cambia y FocusZone ya no reconoce los chats, la cortina tapará
también los chats: revisa el diagnóstico y avísame.

Cómo probarlo: marca *Instagram: solo chats*, abre Instagram → debe abrir directo
en los mensajes. Entra a un chat y escribe: no pasa nada. Toca Inicio o Reels →
vuelves a los mensajes.

**Inicio de Instagram (v1.6).** Bloquea solo la pestaña de la casita (las
publicaciones del feed). Como Instagram siempre se abre ahí, no te saca de la
app: la misma cortina de "solo chats" tapa el inicio y te lleva a tus mensajes.
Buscar, perfiles y notificaciones siguen libres; Reels e Historias dependen de
sus propias casillas. Se desbloquea con saldo como las demás secciones.

Cómo probarlo: marca *Inicio de Instagram* y abre Instagram → la cortina
"Inicio de Instagram bloqueado" aparece y te lleva a los mensajes. Toca la
lupa o tu perfil → libre. Toca la casita → cortina otra vez.

**Si alguna sección no se bloquea:** WhatsApp e Instagram cambian por dentro con
sus actualizaciones. Abre esa sección, vuelve a FocusZone › ⚙ › **Diagnóstico de
secciones › Ver diagnóstico** y haz una captura: muestra lo que FocusZone vio
(pantalla interna, pestaña seleccionada y nombres internos), con eso se ajustan
las pistas en `logica/ReglasSubventanas.kt`. Truco: desbloquea unos minutos con
saldo antes de mirar, así puedes navegar sin que te saque.

### Modo dormir (v1.5)

En ⚙ › **Modo dormir** (con PIN). Eliges la hora de dormir y de despertar para
las noches de domingo a jueves y para las de viernes y sábado. Cada noche tiene
tres fases:

| Fase | Cuándo | Qué pasa |
|---|---|---|
| Transición | 30 min antes de dormir | Avisos a los 30, 10 y 1 min · pantalla en **gris** · redes, juegos y tus apps bloqueadas (sin saldo) |
| Noche | De dormir a despertar | **Cualquier app no permitida te lleva al inicio y bloquea la pantalla.** No molestar (modo prioridad) · gris |
| Mañana | 1 h después de despertar | Redes, juegos y tus apps siguen bloqueadas; el gris se quita |

- **Siempre permitidos de noche:** inicio, reloj/alarmas, teléfono, contactos,
  llamadas y emergencias. Puedes añadir apps (p. ej. ruido blanco) en **Apps
  permitidas de noche**.
- **Sin salida:** ni PIN ni saldo. ⚙ queda cerrada en las tres fases, la
  protección de Ajustes se fuerza aunque esté en pausa, y el modo dormir **no se
  puede cambiar ni apagar** de noche ni en las 2 h antes de la transición
  (encenderlo, sí).
- **Premio** (se suma al saldo del día siguiente, aparece en una notificación al
  despertar y en Estadísticas › Últimas noches):
  - Dejarlo **cargando y boca abajo** en los primeros 15 min de la noche: +10 min.
  - **Noche limpia:** +10 min, menos 5 por cada intento de usarlo. Si el bloqueo
    estuvo detenido esa noche, no hay premio de noche limpia.
- El **gris** usa el mismo permiso que la restauración del DNS
  (`WRITE_SECURE_SETTINGS`, ver más abajo). Sin él, todo lo demás funciona.
- **No molestar** usa el modo *prioridad*: suenan las alarmas y las llamadas que
  tengas permitidas en Ajustes › No molestar (p. ej. favoritos y llamadas
  repetidas). Revísalo para que tu familia pueda llamarte.

**Límites honestos:** si Xiaomi detiene la accesibilidad, el bloqueo nocturno
no funciona (y esa noche no cuenta como limpia). El *modo seguro* de Android
también lo salta. Responder desde una notificación desplegada sigue siendo
posible.

### Cuándo bloquear: horario y lugar (v1.4)

En ⚙ › **Cuándo bloquear** (con PIN) se crean **reglas**. Cada regla tiene un
horario (días + desde/hasta), un lugar (tu ubicación + un radio de 100 a 500 m)
o los dos.

- **Sin reglas** (o todas apagadas): todo como antes, el bloqueo funciona siempre.
- **Con reglas:** las apps y secciones marcadas se bloquean solo cuando se
  cumple **alguna** regla. Fuera de ellas quedan libres, sin gastar saldo. En la
  pantalla de inicio verás *"Fuera de horario/lugar: apps y secciones libres"*.
- Una regla con horario **y** lugar exige las dos cosas a la vez.
- Un horario como 22:00–06:00 cruza la medianoche; misma hora de inicio y fin =
  todo el día.
- Las **sesiones de estudio bloquean siempre**, y la **protección del teléfono**
  (Ajustes, desinstalar, DNS) no depende de las reglas.

**Lugar.** Ve al sitio y en la regla toca **Usar mi ubicación actual**.
FocusZone usa *geocercas* de Google (un círculo virtual: Android avisa al entrar
o salir, gastando muy poca batería). Necesita la ubicación **"Permitir todo el
tiempo"**; la tarjeta te lleva a darla. Junto a cada lugar se ve *estás dentro /
estás fuera / sin datos*. **Sin datos cuenta como dentro** (bloquea): si no,
apagar la ubicación sería una salida. Tras reiniciar el celular o encender la
ubicación, el estado puede tardar unos minutos en aparecer.

**Plan B (v1.6.1).** En Xiaomi las geocercas a veces no avisan al llegar, y la
regla se quedaba en "estás fuera". Ahora, mientras una regla con lugar está en
su horario, FocusZone además mira la ubicación **cada 4 minutos** (y al abrir
una app bloqueada que había quedado libre) y mide la distancia al centro.
Junto al lugar se ve la última medida: *a 340 m (±20 m), 14:32*. El botón
**Comprobar ubicación ahora** lo hace al instante. En el borde del círculo (o con
una medida muy imprecisa) no cambia nada, para que el estado no salte a cada
rato. Cada medida queda en ⚙ › **Ver diagnóstico** ("Ubicación · …").

Al empezar un horario o llegar al lugar, si ya estás dentro de una app
bloqueada, FocusZone te saca en menos de 30 segundos.

**Lista propia de cada regla (v1.7).** Al crear o editar una regla puedes marcar
**Lista propia para esta regla** y elegir sus apps y secciones (empieza como
copia de la general). Así "Biblioteca" puede bloquear todo y "Tardes en casa"
solo redes. Si se cumplen dos reglas a la vez, se suman. Una sesión de estudio
y el bloqueo rápido bloquean **todo** lo marcado en cualquier regla encendida o
en la lista general. Las reglas que ya tenías siguen usando la general.

### Botones del panel de ajustes rápidos (v1.7)

Son botones como los de Wi-Fi o linterna. Para añadirlos: baja la cortina, toca
el lápiz (editar) y arrastra **Bloqueo rápido** y **Sesión de estudio**.

- **Bloqueo rápido:** eliges 30, 60 o 120 minutos y todo lo marcado queda
  bloqueado, sin saldo que valga y sin sumar saldo. **No se puede cancelar**, solo
  alargar (hasta 8 horas por delante). Mientras dura, ⚙ queda cerrada y una
  pausa de la protección deja de contar.
- **Sesión de estudio:** abre FocusZone y empieza una sesión con tu última meta.

### Palabras bloqueadas en el navegador (v1.7)

En ⚙ › Protección hay una lista de palabras (empieza con *shorts*, *reels* y
*tiktok*). Si la dirección de la página contiene una, FocusZone vuelve atrás; si
vuelve a salir varias veces seguidas, te lleva al inicio. Sirve para lo que el
filtro DNS no puede: bloquear youtube.com/shorts y dejar YouTube. Funciona con la
protección encendida y sin pausa. Solo se mira la barra de direcciones, y no
mientras escribes en ella. No funciona dentro de las apps (los Shorts de la app
de YouTube no son una página web). Si un navegador no reacciona, ⚙ › **Ver
diagnóstico** dice si FocusZone ve la dirección entera o solo el sitio.

### Protección del teléfono (v1.3)

En ⚙ › **Protección del teléfono** (la pantalla pide tu PIN, y esa es la salida):

- **Bloquear Ajustes.** Solo se puede entrar a Wi-Fi, Bluetooth, datos/SIM,
  sonido, pantalla y batería (y a las pantallas de dentro de ellas). Se revisa
  al instante cada pantalla que se abre. Cualquier pantalla que muestre
  "DNS privado" o "VPN" se cierra aunque su título no se reconozca. Todo lo
  demás te manda al inicio: Más opciones de conectividad, VPN, DNS privado, accesibilidad, aplicaciones
  (borrar datos, forzar detención), fecha y hora, opciones de desarrollador,
  restablecer... También se bloquean la pantalla de Seguridad de Xiaomi (salvo
  batería), la gestión de permisos, el diálogo para activar cualquier VPN nueva
  y los ajustes de Chrome (donde se podría poner otro DNS). Los diálogos de
  "¿Permitir cámara?" de las apps siguen funcionando. Botón **Pausar 15 min**
  para cuando necesites algo. Cuando FocusZone misma te lleva a Ajustes (activar
  accesibilidad, etc.) se abre un pase de 3 minutos.
- **Evitar que se desinstale.** Activa a FocusZone como *administrador del
  dispositivo* (sin ningún poder: no bloquea ni borra nada). Mientras lo sea,
  Android no deja desinstalarla, ni con `adb`. Si aparece el diálogo de
  desinstalar FocusZone, te saca y abre FocusZone. Para desinstalar: ⚙ ›
  **Permitir desinstalar**. Las actualizaciones con `adb install -r` siguen
  funcionando.
- **Filtro de sitios +18 y juegos (DNS privado).** FocusZone no filtra: usa el
  DNS privado de Android y comprueba que siga puesto. Configuración (una vez):
  1. En el PC entra a **nextdns.io** y crea una cuenta gratis.
  2. **Control parental** › Categorías: activa **Pornografía**, **Juegos en
     línea** y, si quieres, **Apuestas**. Activa **SafeSearch** y el **modo
     restringido de YouTube**. En *Sitios, apps y juegos* puedes añadir juegos
     concretos (Roblox, Fortnite...).
  3. En **Configuración** › *Bloquear omisión* (Block bypass methods): actívalo.
  4. En **Configuración** copia tu dirección **DNS-over-TLS** (algo como
     `abc123.dns.nextdns.io`).
  5. En FocusZone › ⚙ › **Abrir Ajustes (3 min)** › *Más opciones de
     conectividad* (en otras versiones *Conexión y uso compartido*) ›
     **DNS privado** › *Nombre de host del proveedor* › pega la dirección.
  6. Vuelve a ⚙: debe decir **✓ Activo: abc123.dns.nextdns.io**. Toca **Fijar
     … como filtro** (al activar "Bloquear Ajustes" se fija solo si no había
     ninguno).
  7. **Restauración automática (v1.3.1, muy recomendada):** si alguien logra
     cambiar el DNS, FocusZone lo vuelve a poner al instante. Necesita un permiso
     que se da una sola vez desde el PC. En Xiaomi, antes activa en *Opciones de
     desarrollador* › **Depuración USB (ajustes de seguridad)** (pide la cuenta
     Xiaomi; con "Bloquear Ajustes" activo, pausa primero). Luego, con el
     teléfono conectado, en la Terminal de Android Studio:
     ```
     & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell pm grant com.focuszone.app android.permission.WRITE_SECURE_SETTINGS
     ```
     En ⚙ debe decir **✓ Restauración automática**.
  El plan gratis cubre 300.000 consultas al mes (de sobra para un teléfono);
  si se pasa, NextDNS sigue funcionando pero deja de filtrar hasta el mes
  siguiente.

Además, los **juegos instalados** salen como *Sugerida* en la lista de apps
distractoras.

**Videos en ventana flotante** (v1.5.2): si una app bloqueada (p. ej. YouTube)
deja su video en una ventanita "imagen en imagen" al sacarte, FocusZone la
cierra sola. Necesita reactivar el servicio de accesibilidad una vez tras
actualizar si no lo hace.

**Apps con clave de Xiaomi** (Seguridad › Bloqueo de aplicaciones): la
pantalla que pide la clave se permite siempre (v1.5.1); el resto de la app
Seguridad sigue bloqueado. Si aun así te saca, ⚙ › **Ver diagnóstico** muestra
el nombre de esa pantalla para reconocerla.

**Límites honestos:** si Xiaomi detiene la accesibilidad, Ajustes queda libre
hasta que la reactives (el aviso del guardián te lo dice). El *modo seguro* de
Android también apaga la accesibilidad. Un navegador con su propio DNS (p. ej.
Firefox con DNS sobre HTTPS) podría saltarse el filtro: lo más simple es marcar
los demás navegadores como apps distractoras. Si una pantalla permitida se
bloquea o al revés, ⚙ › **Ver diagnóstico** muestra qué vio FocusZone
(*"Ajustes · clase · títulos · ventana · PERMITIR/BLOQUEAR"*).

### Ajustes del Xiaomi (si no los hiciste en la Fase 1)

**Ajustes › Aplicaciones › Administrar aplicaciones › FocusZone:**
**Ahorro de batería › Sin restricciones** e **Inicio automático** activado.
Sin esto, HyperOS puede cortar la sesión o apagar el servicio de bloqueo.

### Pruebas automáticas

La lógica de sesión, saldo, estadísticas y secciones tiene 168 pruebas que corren en el PC sin celular. En Android
Studio: panel izquierdo › `app/java/com.focuszone.app (test)/logica` › clic
derecho sobre la carpeta › **Run 'Tests in logica'**. Deben salir 168 en verde.

### Si la detección es demasiado sensible (o poco)

Los umbrales están al principio de dos archivos, con comentarios:

- `logica/DetectorPosicion.kt` → `umbralMovimiento` (1.5 m/s²). Súbelo si te da
  alertas falsas al escribir sobre la mesa.
- `logica/MotorSesion.kt` → `Reglas` (tiempos de arranque, confirmación y tolerancia).

---

## Mapa del proyecto

```
settings.gradle.kts          Qué módulos hay y de dónde bajar las librerías
build.gradle.kts             Compilación raíz (solo declara plugins)
gradle/libs.versions.toml    ← TODAS las versiones de librerías viven aquí

app/src/main/java/com/focuszone/app/
  FocusZoneApp.kt            Lo primero que corre: apunta por qué se cerró y reactiva el bloqueo
  MainActivity.kt            Punto de entrada
  logica/                    Reglas puras, sin Android (probadas con tests)
    Recompensa.kt              Metas y fórmula de créditos
    ReglasSaldo.kt             Saldo diario, opciones de desbloqueo, inicio del día
    Estadisticas.kt            Racha, % de éxito, minutos por día e historial
    ReglasClave.kt             PIN: validar, hash PBKDF2 y esperas tras fallos
    ReglasCaidas.kt            Historial de caídas y sus motivos
    ReglasReactivacion.kt      Cuándo y cómo volver a encender la accesibilidad
    ReglasGuardian.kt          Cuándo considerar caído el bloqueo y cuándo avisar
    ReglasBloqueoRapido.kt     Duraciones y tope del bloqueo rápido
    ReglasPalabras.kt          Palabras en la dirección de una página
    ReglasSubventanas.kt       Reconoce Novedades (WhatsApp), Historias, Reels, inicio y chats (Instagram)
    MotorSoloChats.kt          "Solo chats": cuándo tapar Instagram y cómo volver a los chats
    ReglasAjustes.kt           Qué pantallas de Ajustes se permiten con la protección
    ReglasDns.kt               Cuándo devolver el DNS privado al filtro fijado
    ReglasCondiciones.kt       Reglas de horario/lugar: ¿toca bloquear ahora?
    ReglasDormir.kt            Modo dormir: fases de la noche, avisos y premio
    EstadoSesion.kt            Los 6 estados posibles de una sesión
    DetectorPosicion.kt        Acelerómetro → "boca abajo y quieto"
    MotorSesion.kt             Máquina de estados: arranque, alerta, cancelación, meta
  sesion/
    ServicioSesion.kt          Servicio en primer plano: sensores, cronómetro, vibración, guardar
    SesionActual.kt            Puente servicio ↔ pantallas
    TileSesion.kt              Botón "Sesión de estudio" del panel de ajustes rápidos
    AccesoRapido.kt            Pedido del botón y última meta usada
  bloqueo/                   Bloqueo de apps y No molestar (Fase 3)
    ServicioBloqueo.kt         Servicio de accesibilidad: detecta y bloquea apps y secciones
    ReactivadorAccesibilidad.kt Vuelve a encender la accesibilidad si el sistema la apaga
    RegistroCaidas.kt          Lee de Android por qué se cerró FocusZone y lo guarda
    ServicioGuardian.kt        Servicio permanente: mantiene vivo el bloqueo y avisa si se detiene
    ReceptorArranque.kt        Arranca el guardián al encender el celular
    Desbloqueo.kt              Ventana de desbloqueo activa (hasta qué hora)
    GestorSaldo.kt             Saldo de hoy y gastar minutos
    SolicitudDesbloqueo.kt     "Intentaste abrir X": aviso del servicio a la pantalla
    ClaveAcceso.kt             Guarda y comprueba el PIN de ⚙ (con esperas tras fallos)
    AppsBloqueadas.kt          Tu lista de apps distractoras (guardada en el celular)
    SeccionesBloqueadas.kt     Secciones marcadas (Novedades, Historias, Reels, inicio)
    Diagnostico.kt             Lo último que el servicio vio en WhatsApp/Instagram
    CortinaSoloChats.kt        Pantalla que tapa Instagram fuera de los chats
    ProteccionTelefono.kt      Protección de Ajustes: activa, pausa, pase de 3 min
    AdministradorDispositivo.kt Administrador del dispositivo (no se puede desinstalar)
    FiltroDns.kt               DNS privado (filtro de sitios): estado, filtro fijado y restauración
    CondicionesBloqueo.kt      Guarda las reglas de horario/lugar y si estás dentro de cada lugar
    BloqueoActual.kt           ¿Qué está bloqueado ahora? Junta listas, reglas, sesión y bloqueo rápido
    BloqueoRapido.kt           Hasta qué hora dura el bloqueo rápido
    TileBloqueoRapido.kt       Botón "Bloqueo rápido" del panel de ajustes rápidos
    PalabrasBloqueadas.kt      Palabras bloqueadas en el navegador
    UbicacionBloqueo.kt        Geocercas de Google + comprobación cada 4 min (plan B) + su receptor
    ModoDormir.kt              Configuración y estado del modo dormir (apps permitidas, intentos, historial)
    RevisorDormir.kt           Cada minuto: avisos, gris, No molestar, carga boca abajo y premio
    AppsInstaladas.kt          Lee las apps del menú; sugeridas y nunca-bloqueables
    ModoSilencio.kt            Activa/restaura No molestar sin pisar tu configuración
    PermisosBloqueo.kt         Comprueba y abre los ajustes de los permisos especiales
  datos/                     Base de datos Room
    SesionRegistro.kt          Tabla "sesiones"
    SesionDao.kt               Consultas (insertar, créditos de hoy y totales)
    DesbloqueoRegistro.kt      Tabla "desbloqueos" (minutos gastados)
    DesbloqueoDao.kt           Consultas (insertar, gastado hoy)
    BaseDatos.kt               El archivo focuszone.db (versión 2, con migración)
    RepositorioEstadisticas.kt Lee todo y calcula las estadísticas al vuelo
  ui/
    AppFocusZone.kt            Elige qué pantalla mostrar según el estado
    PantallaInicio.kt          Cámara + zona + elegir meta
    PantallaSesion.kt          Candado, anillo y cronómetro
    PantallaAlerta.kt          "No se permite el celular" + cuenta atrás
    PantallaResultado.kt       Completada / cancelada
    PantallaBloqueo.kt         Permisos + protección + secciones + apps + clave + diagnóstico
    SeccionCaidas.kt           Tarjeta "Reactivar sola" y últimas caídas
    SeccionProteccion.kt       Tarjeta "Protección del teléfono" (Ajustes, desinstalar, DNS)
    SeccionCondiciones.kt      Tarjeta "Cuándo bloquear" (reglas de horario y lugar)
    SeccionDormir.kt           Tarjeta "Modo dormir" (horarios y apps permitidas de noche)
    PantallaClave.kt           PIN con teclado propio: crear, pedir y cambiar la clave
    PantallaDesbloqueo.kt      "X está bloqueada · ¿Desbloquear 5/10/15 min?"
    PantallaEstadisticas.kt    Racha, éxito, gráfica de la semana, saldo e historial
    componentes/               Cámara, zona, anillo, utilidades
    theme/                     Colores, tema claro/oscuro, tipografía

app/src/test/.../logica/     Pruebas automáticas de la lógica
app/src/main/res/            Textos (strings.xml), colores, íconos
```

### Vocabulario rápido

- **Gradle**: el sistema que compila la app. Los archivos `build.gradle.kts` son sus recetas.
- **SDK**: el conjunto de herramientas y librerías de Android. Lo instala Android Studio.
- **minSdk / targetSdk / compileSdk**: versión mínima donde se instala / versión para la
  que está afinada / versión contra la que se compila.
- **Compose**: forma moderna de dibujar la interfaz escribiendo funciones Kotlin
  (marcadas con `@Composable`) en vez de archivos XML de diseño.
- **Manifest**: el "documento de identidad" de la app — nombre, ícono, permisos, pantallas.
- **APK**: el archivo instalable de la app.
- **Servicio en primer plano**: código que sigue corriendo con la pantalla apagada,
  a cambio de mostrar una notificación fija.
- **Room**: la base de datos local; guarda las sesiones en el propio celular.
- **Máquina de estados**: lógica que siempre está en *un* estado (esperando, en curso,
  alerta…) y solo cambia por reglas concretas.
- **Acelerómetro**: sensor que mide la gravedad y los movimientos en 3 ejes.

---

## Permisos declarados y para qué

Están declarados en `AndroidManifest.xml` desde ya, aunque no se usen todavía.
Declarar un permiso **no** lo concede.

| Permiso | Para qué | Cómo se concede |
|---|---|---|
| `CAMERA` | Ver el escritorio y colocar la zona de enfoque | Diálogo dentro de la app (Fase 1) |
| `POST_NOTIFICATIONS` | Notificación de "sesión activa" | Diálogo dentro de la app (Fase 1) |
| `FOREGROUND_SERVICE` (+`SPECIAL_USE`) | Mantener el cronómetro con la pantalla apagada | Automático al instalar |
| `WAKE_LOCK` | Que el sistema no duerma los sensores | Automático al instalar |
| `VIBRATE` | Avisar si levantas el celular antes de tiempo | Automático al instalar |
| `ACCESS_NOTIFICATION_POLICY` | Activar/quitar No molestar durante la sesión | **A mano**: Ajustes › Acceso a No molestar (botón en ⚙) |
| `ACCESS_NETWORK_STATE` | Comprobar que el DNS privado (filtro de sitios) sigue puesto | Automático |
| `ACCESS_FINE_LOCATION` (+`COARSE`) | Saber si estás en el lugar de una regla (solo si creas reglas con lugar) | Diálogo dentro de la app |
| `ACCESS_BACKGROUND_LOCATION` | Que las geocercas funcionen con FocusZone cerrada | **A mano**: "Permitir todo el tiempo" (botón en ⚙ › Cuándo bloquear) |
| `WRITE_SECURE_SETTINGS` | Devolver el DNS privado al filtro si alguien lo cambia y volver a encender el servicio de accesibilidad si el sistema lo apaga | **Una vez desde el PC** con `adb shell pm grant` (ver Protección del teléfono) |
| Administrador del dispositivo | Que no se pueda desinstalar FocusZone (sin ninguna política) | **A mano**: ⚙ › Evitar que se desinstale › Activar |
| Servicio de accesibilidad | Detectar cuándo abres una app distractora | **A mano**: Ajustes › Accesibilidad (botón en ⚙) |

Los sensores de movimiento (acelerómetro y giroscopio) **no necesitan permiso**: cualquier
app puede leerlos.

Los dos últimos son "especiales": Android no deja pedirlos con un diálogo, así que
la app te lleva a la pantalla de Ajustes correcta y tú los activas.
