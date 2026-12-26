# Claude en tus lentes Ray-Ban Meta

App de Android para hablar con **Claude** desde unos lentes Ray-Ban Meta: ve lo que miras con la cámara, busca en internet, consulta tu calendario y tus contactos, y recuerda lo que le cuentas. Funciona **en la calle, con los datos del teléfono y sin computadora encendida**.

Es una adaptación de [BYO AI Glasses](https://github.com/hellopl/byo-ai-glasses) (licencia MIT). Este documento explica de dónde viene, qué se cambió y por qué, cómo quedó y cómo usarla.

**[Descargar la app para Android (APK, versión 8)](https://github.com/bourbouze12/claude-lentes-meta/releases/tag/version-8)**

- **Solo quiero usarla:** descarga la app y lee [Instalación](#instalación) y [Cómo se usa](#cómo-se-usa), o la [guía en PDF](docs/Guia-Claude-en-tus-lentes.pdf).
- **Quiero entender o cambiar el código:** lee [Qué se cambió y por qué](#qué-se-cambió-y-por-qué) y [Para desarrolladores](#para-desarrolladores).

> Proyecto personal y experimental, probado con unos Ray-Ban Meta Gen 2 y un Galaxy S26 Ultra con Android 16. No es un producto oficial de Meta ni de Anthropic.

## Contexto

**Lo que se buscaba:** usar Claude con la cámara de los lentes, en la calle, con un teléfono Android y una PC con Windows.

**El problema:** el proyecto original envía cada pregunta a un servidor con Claude Code, en una computadora que debe quedarse encendida. La interfaz solo se podía elegir en inglés o ruso.

**La solución:** se conservó lo que ya resolvía bien (audio, cámara, gesto de la patilla) y se agregó una conexión directa del teléfono a la API de Claude.

```
Lentes  ⇄ Bluetooth ⇄  Teléfono Android  ⇄ internet ⇄  API de Claude
micrófono, altavoz      voz a texto, fotos,             responde, mira la foto,
y cámara                memoria, lee la respuesta       busca en internet
```

**De dónde sale cada parte:**

| Proyecto | Qué aporta |
|---|---|
| [Tupo Vision](https://github.com/KeonyRus/tupo_vision), de KeonyRus (MIT) | La app original: audio, cámara e inicio desde la patilla |
| [BYO AI Glasses](https://github.com/hellopl/byo-ai-glasses), de hellopl (MIT) | La base directa de este repositorio |
| ClaudeVision, de MR Dula Solutions (MIT) | La idea y parte de las frases en español que activan la cámara. Ver [THIRD_PARTY.md](THIRD_PARTY.md) |

## Cómo quedó

La versión actual es la **8**, del 25 de diciembre de 2026.

| Función | Estado |
|---|---|
| Preguntar por voz y oír la respuesta en los lentes | Probado en los lentes |
| Tomar una foto y preguntar por ella, también en la calle | Probado en los lentes |
| Seguir hablando de la misma foto | Probado en los lentes |
| Empezar con la patilla y terminar con la voz | Probado en los lentes |
| Buscar en internet, sola o junto con una foto | Probado en los lentes |
| Calendario, contactos y memoria | Probado en los lentes |
| Gmail | No está hecho |

**Tiempos medidos** hasta que empieza a hablar, con Haiku 5.5:

| Tipo de pregunta | Tiempo |
|---|---|
| Sin foto | Unos 2 segundos |
| Con búsqueda en internet | De 3 a 5 segundos |
| Con foto | De 6 a 8 segundos; algunas, hasta 13 |
| Con foto y búsqueda | Unos 10 segundos |

**Costo:** un día de pruebas, con al menos 45 preguntas y 5 búsquedas, costó 0.10 dólares. Con 20 preguntas y 5 búsquedas al día serían unos 2 dólares al mes. Es una estimación.

## Qué se cambió y por qué

| Cambio | Por qué |
|---|---|
| **Conexión directa a la API de Claude** | Para usarla en la calle sin una computadora encendida. La opción del servidor propio sigue disponible. |
| **Haiku 5.5 como modelo inicial** | Es el más rápido y barato. Sonnet 5.6 y Opus 5.6 se pueden elegir en la app. |
| **Interfaz en español** | Para que cualquiera pueda usarla sin saber inglés. |
| **SDK de Meta de 1.0.1 a 1.2.0** | La cámara pedía una actualización. Subir el SDK no bastó: funcionó después de reiniciar los lentes. |
| **Aviso para actualizar los lentes** | Ese error de la cámara no decía qué hacer. Ahora hay un botón que lleva a Meta AI. |
| **Frases que activan la cámara** | Con “¿qué es esto?” la foto se toma enseguida, sin esperar a que Claude la pida. |
| **La foto se pide antes** | Reduce la espera. Si falla muy rápido, se reintenta con el micrófono de los lentes liberado. |
| **Las fotos quedan en la conversación** | Al hacer una segunda pregunta sobre una foto, Claude perdía el hilo. Ahora se reenvían las 2 últimas. |
| **Calendario y contactos, solo lectura** | Para preguntar por citas y teléfonos sin riesgo de que cambie algo. |
| **Lo consultado queda en la conversación** | Claude se corregía a sí mismo. La causa probable era que no conservaba lo que ya había consultado. |
| **Memoria permanente** | Para no repetirle los mismos datos en cada conversación. |
| **Terminar con la voz** | Para cerrar la conversación sin sacar el teléfono. |
| **Búsqueda en internet** | Claude no conocía información actual. Hay un máximo de 2 búsquedas por pregunta para cuidar el costo y el tiempo. |

### Decisiones que conviene conocer

- **No reconoce a las personas por su cara.** La memoria puede guardar datos que le cuentas sobre alguien, pero no su aspecto. Las cosas, mascotas y lugares sí se guardan con una descripción corta.
- **No sabe dónde estás.** Al buscar solo se envía la zona horaria. Para el clima o tiendas, dile la ciudad.
- **El registro no guarda lo que dices** ni lo que responde Claude, solo tiempos y eventos.
- **Se quitó `CRASH_REPORTING_OPT_OUT`** del manifiesto al subir el SDK de Meta. La exclusión de analíticas, `ANALYTICS_OPT_OUT`, sigue activa.

### Historia de las versiones

| Versión | Qué trajo |
|---|---|
| 1 | API directa, español y frases para la cámara |
| 2 | SDK de Meta 1.2.0 y aviso de actualización de los lentes |
| 3 | Fotos más rápidas |
| 4 | Continuidad después de una foto |
| 5 y 6 | Calendario, contactos y memoria; lo consultado se conserva |
| 7 | Frases para terminar con la voz |
| 8 | Búsqueda en internet con fuentes |

## Instalación

### Qué necesitas

- Unos Ray-Ban Meta vinculados a la app Meta AI.
- Un teléfono con Android 12 o posterior, con servicio de reconocimiento de voz. **No hay versión para iPhone.**
- Spotify instalado y con la sesión iniciada, para usar el gesto de la patilla.
- Una clave de la API de Claude con saldo. Es distinta de la suscripción a Claude y se cobra por uso.
- Una cuenta de desarrollador de Meta. Meta puede pedir verificar la identidad.

### 1. Instala la app

1. En tu teléfono, abre la [página de descarga](https://github.com/bourbouze12/claude-lentes-meta/releases/tag/version-8) y baja `claude-lentes-v8.apk`. Pesa 128 MB.
2. Ábrelo y acepta instalarlo. Android puede pedirte permiso para instalar apps desde el navegador.
3. En Samsung, quizá debas apagar **Bloqueador automático** mientras instalas; después vuelve a encenderlo.

Es una versión experimental con firma de desarrollo.

#### Si prefieres crear el APK tú mismo

Necesitas una computadora con Git, un JDK 17 o posterior y el SDK de Android, que viene con [Android Studio](https://developer.android.com/studio).

```powershell
git clone https://github.com/bourbouze12/claude-lentes-meta claude-lentes
cd claude-lentes\android
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat assembleDebug
```

En macOS o Linux, define `ANDROID_HOME` con la carpeta de tu SDK y usa `./gradlew assembleDebug`.

El APK queda en `android/app/build/outputs/apk/debug/app-debug.apk`. Pásalo al teléfono y ábrelo para instalarlo.

> **Para actualizar**, instala la versión nueva encima, del mismo origen: siempre la de la página de descarga, o siempre la que creas en tu computadora. Si cambias de origen, la firma es otra y Android la rechazará. Desinstalar la app borra tu clave y tu memoria.

### 2. Prepara los lentes en Meta AI

1. Actualiza los lentes. Después **apágalos y enciéndelos**.
2. Entra en **Configuración → Información de la app** y toca la versión 5 veces.
3. Activa **Developer Mode** e instala **Device Access Toolkit** si te lo ofrece.

### 3. Configura la app

1. Abre **BYO AI Glasses** y toca **Dar permisos**.
2. Toca **Vincular los lentes con Meta AI** y acepta.
3. Crea una clave en [platform.claude.com](https://platform.claude.com), agrega saldo y **pon un límite de gasto**.
4. En la tarjeta **Claude**, pega la clave y toca **Guardar clave**. No la escribas en el código ni la compartas.
5. Ponte los lentes, toca **Hablar** y pregunta: “¿Qué es esto?”. Si Meta AI pide permiso para la cámara, elige **Permitir siempre**.

### 4. Activa el inicio desde la patilla

La app aprovecha el gesto que abre Spotify: detecta que empieza a sonar, lo pausa y llama a Claude.

1. En Meta AI, busca los controles táctiles de los lentes. En **Mantener presionado**, elige **Música → Spotify**. Los nombres pueden variar.
2. En la app, toca **Dar acceso a notificaciones**. Solo sirve para detectar Spotify.
3. Con los lentes puestos, enciende **Mantener presionado inicia la conversación**.
4. Elige cómo usar **Spotify es solo un botón**:

| Ajuste | Cuándo funciona la patilla | Tu música en Spotify |
|---|---|---|
| Encendido | Con el teléfono bloqueado o en uso | No puedes escucharla en los lentes |
| Apagado | Solo con el teléfono bloqueado o la pantalla apagada | Puedes escucharla si la pones con el teléfono desbloqueado |

## Cómo se usa

1. **Empieza:** mantén presionada la zona táctil de la patilla derecha y suelta al oír el tono. También puedes tocar **Hablar** en la app.
2. **Pregunta** directamente. No digas “Hey Meta”: eso llama a Meta AI, no a Claude.
3. **Termina:** cuando te esté escuchando, di “adiós Claude” o quédate 20 segundos en silencio.

### Gestos

| Qué haces | Si Claude está hablando | Si te está escuchando |
|---|---|---|
| Mantener presionada la patilla | Se calla y te escucha | Termina |
| Un toque corto | Se calla y te escucha | No hace nada |
| Decir “adiós Claude” | No te oye | Termina |

### Qué decir

| Para | Prueba con |
|---|---|
| Que mire algo | “¿Qué es esto?”, “¿Qué ves?”, “¿Qué dice ahí?”, “Toma una foto” |
| Seguir con lo mismo | “¿Y para qué sirve?”, sin decir “esto” ni “mira” |
| Buscar en internet | “Busca opiniones de…”, “¿Va a llover hoy en Santiago?” |
| Consultar el calendario | “¿Qué tengo mañana?” |
| Consultar los contactos | “¿Cuál es el número de Ana?” |
| Guardar un dato | “Recuerda que esta es mi bici” |
| Borrar un dato | “Olvida lo de la bici” |
| Terminar | “Adiós Claude”, “chao”, “eso es todo”, “deja de escuchar” |

Las frases de la cámara y de despedida funcionan con el idioma de la conversación en español. Con otras palabras, Claude también puede pedir una foto si la necesita, aunque tarda un poco más.

**Calendario** y **Contactos** vienen apagados. Enciéndelos en la tarjeta **Claude**. **Buscar en internet** viene encendido.

### Conversación y memoria

| | Conversación | Memoria |
|---|---|---|
| Qué guarda | Las 10 últimas preguntas y respuestas, y las 2 últimas fotos | Hasta 60 datos cortos |
| Cuándo se borra | Al cerrar la app o tocar **Nueva conversación** | Cuando la borras o desinstalas la app |

“Adiós Claude” solo deja de escuchar; no borra la conversación.

## Si algo falla

| Qué pasa | Qué hacer |
|---|---|
| La cámara falla o pide una actualización | Apaga los lentes, espera 10 segundos y enciéndelos. Si sigue igual, toca **Actualizar en Meta AI**. |
| Suena música al mantener la patilla | Bloquea el teléfono y repite, o enciende **Spotify es solo un botón**. |
| Responde Meta AI | No digas “Hey Meta”. |
| No pasa nada con la patilla | Abre la app una vez con los lentes puestos y revisa que el gesto siga en Spotify. |
| “La clave de Claude no funciona” | Bórrala en la tarjeta **Claude** y vuelve a pegarla. |
| “Tu cuenta de Claude ya no tiene saldo” | Agrega saldo en platform.claude.com. |
| Mezcla temas | Toca **Nueva conversación**. |
| No encuentra información de un producto | Pregunta primero la marca y el modelo, y luego di “Busca opiniones de…” con el nombre. |

## Privacidad

- Tus preguntas, las fotos, la memoria y lo que Claude consulta se envían a Anthropic para responder. El calendario y los contactos no se envían completos, solo lo consultado.
- La voz se convierte en texto con el servicio de reconocimiento del teléfono.
- La clave y la memoria se guardan cifradas en el teléfono. **Este repositorio no contiene ninguna clave.**
- Claude puede equivocarse. No dependas solo de él para cruzar la calle, conducir o tomar decisiones médicas.

## Para desarrolladores

El código principal está en `android/app/src/main/java/com/keonyrus/tupovision/`.

| Archivo | Qué hace |
|---|---|
| `ClaudeApi.kt` (nuevo) | Llamadas a Claude, instrucciones, fotos, herramientas y búsqueda |
| `PhoneData.kt` (nuevo) | Lectura del calendario y los contactos |
| `Memory.kt` (nuevo) | Memoria cifrada |
| `CameraPhrases.kt` (nuevo) | Frases que toman una foto |
| `EndPhrases.kt` (nuevo) | Frases que terminan la conversación |
| `Engine.kt` | Une todo: escucha, foto, respuesta, gesto y registro |
| `MainActivity.kt` | Pantalla y ajustes |
| `res/values-es/strings.xml` | Textos en español |

**Límites por pregunta** en `ClaudeApi.kt`: 4 solicitudes, 2 fotos y 2 búsquedas.

**Pruebas:** hay 4 unitarias y 17 en Android. La versión 8 las pasó todas; las de Android usan respuestas simuladas de Claude y no gastan saldo.

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest
```

> Ejecuta `connectedDebugAndroidTest` **solo en un emulador**. En tu teléfono puede desinstalar la app y borrar tu clave y tu memoria.

**Compilación en GitHub:** el proyecto original incluye `.github/workflows/android.yml`, que crea el APK al subir cambios en `android/`. Sin una clave de firma propia, esos APK no se instalan encima de los que creas en tu computadora.

**Documentación original:** [README.original.md](README.original.md) (en inglés), [arquitectura](docs/ARCHITECTURE.md) e [instalación con servidor propio](docs/INSTALL.md). Describen el proyecto antes de estos cambios.

## Licencia

[MIT](LICENSE), igual que el proyecto original. Se conservan los avisos de sus autores en [LICENSE](LICENSE), [android/LICENSE](android/LICENSE) y [THIRD_PARTY.md](THIRD_PARTY.md). El SDK de Meta está sujeto a las condiciones de Meta.
