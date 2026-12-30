# Manito — Diseño técnico

> Documento 2 de 3. Responde *cómo* se cumplen los requisitos de [requirements.md](requirements.md).
> Las tareas para construirlo están en [tasks.md](tasks.md).
> Estado: borrador v0.1 (2026-12-24).

## 1. Decisiones principales

| Decisión | Elección | Por qué |
|----------|----------|---------|
| Lenguaje y plataforma | **Kotlin nativo**, Android | MediaPipe Tasks y `AccessibilityService` son APIs de Android/Java; en Kotlin se usan directo, sin capas intermedias (se descartó .NET MAUI). |
| Detección de la mano | **MediaPipe Tasks Vision** (`com.google.mediapipe:tasks-vision`), modelo `gesture_recognizer.task` incluido en `assets/` | Da en una sola pasada los 21 puntos de la mano y gestos ya entrenados (`Closed_Fist`, `Open_Palm`, `Pointing_Up`, `Thumb_Up`, `Thumb_Down`, `Victory`…). Funciona sin internet. |
| Cámara | **CameraX** (`ImageAnalysis`) dentro de un servicio en primer plano de tipo `camera` | Es la forma soportada de usar la cámara cuando la app no está en pantalla. |
| Ejecutar acciones en otras apps | **`AccessibilityService`** con `dispatchGesture` | Es la única API pública que permite tocar y desplazar en otras apps sin root. |
| Esfera flotante | Ventana `TYPE_ACCESSIBILITY_OVERLAY` dentro de `ManitoAccessibilityService` (cambio de la Fase 3, 2026-12-25) | No pide el permiso "Mostrar sobre otras apps" y dura lo mismo que el servicio que hace los gestos. Un servicio de accesibilidad conectado también puede abrir una pantalla de la app desde segundo plano (ver §6). Antes: `TYPE_APPLICATION_OVERLAY` con `SYSTEM_ALERT_WINDOW`; queda como respaldo si alguna versión de Android lo exige. |
| Menú rápido | `TileService` (botón "Manito" en Quick Settings) | Segunda forma de encender y apagar la visión, sin depender de la esfera (RF-13). |
| Interfaz de la app | Jetpack Compose + Material 3, tema oscuro con acento `#3DD9C1` | Moderno y rápido de iterar. |
| Ajustes | Jetpack **DataStore** (Preferences) | Persistencia simple y reactiva (Flow). |
| Lógica de gestos | **Módulo Kotlin puro** `:gesture-engine`, desarrollado con **TDD** | Se prueba en la JVM en milisegundos, sin emulador ni celular (RNF-11). |
| Inyección de dependencias | Manual (un `AppContainer`) | El proyecto es pequeño; Hilt se puede añadir si crece. |
| Concurrencia | Corrutinas y `StateFlow` | Un único estado observable compartido por servicios y UI. |

Versiones: se fijan en `gradle/libs.versions.toml` al crear el proyecto (Fase 0), tomando la versión estable más reciente de cada librería. `minSdk = 28` (Android 9; MediaPipe Tasks 1.4 no admite menos), `targetSdk` y `compileSdk` = API estable más reciente.

## 2. Vista general

```mermaid
flowchart LR
    subgraph UI["Interfaz"]
        A[MainActivity<br/>Inicio · Gestos · Ajustes]
        S[Esfera flotante<br/>SphereOverlay]
        C[Cursor<br/>CursorOverlay]
        Q[Botón del menú rápido<br/>ManitoTileService]
    end

    subgraph Vision["Visión (servicio en primer plano)"]
        V[VisionService]
        CAM[CameraSource<br/>CameraX ImageAnalysis]
        HT[HandTracker<br/>MediaPipe GestureRecognizer]
    end

    subgraph Engine[":gesture-engine (Kotlin puro)"]
        FE[FeatureExtractor]
        GE[GestureEngine<br/>reconocedores + antirrebote]
    end

    subgraph Actions["Acciones"]
        AS[ManitoAccessibilityService]
        GD[GestureDispatcher<br/>dispatchGesture]
        VOL[VolumeController<br/>AudioManager]
    end

    CTRL[(ManitoController<br/>StateFlow del estado)]
    DS[(SettingsRepository<br/>DataStore)]

    S -- "Encender / apagar" --> CTRL
    Q -- "Encender / apagar" --> CTRL
    CTRL -- "estado" --> Q
    A --> CTRL
    CTRL --> V
    V --> CAM --> HT -- "HandFrame (puntos)" --> FE --> GE
    GE -- "GestureEvent" --> CTRL
    CTRL -- "Acción" --> GD
    CTRL -- "Acción" --> VOL
    GD --> AS
    CTRL -- "estado" --> S
    CTRL -- "posición" --> C
    DS --> CTRL
    DS --> GE
```

Todo corre en **un solo proceso**. Los componentes se comunican por `ManitoController`, un objeto de la aplicación que expone el estado (`StateFlow<ManitoState>`) y recibe órdenes. El `AccessibilityService` se registra en el controlador al conectarse (`onServiceConnected`) y se da de baja al destruirse, así el resto de la app sabe si está disponible.

## 3. Módulos y paquetes

```
manito-app/
├── app/                                  # Aplicación Android
│   └── src/main/java/dev/manito/
│       ├── ManitoApp.kt                  # Application + AppContainer
│       ├── core/
│       │   ├── ManitoController.kt       # estado global y órdenes
│       │   ├── ManitoState.kt            # VisionState, permisos, etc.
│       │   └── CoordinateMapper.kt       # imagen → pantalla (espejo, rotación)
│       ├── ui/                           # Compose
│       │   ├── MainActivity.kt
│       │   ├── home/  gestures/  settings/
│       │   ├── onboarding/               # incluye la pantalla de consentimiento (RF-14)
│       │   └── theme/
│       ├── overlay/
│       │   ├── SphereOverlay.kt          # esfera + menú
│       │   ├── CursorOverlay.kt
│       │   └── VisionStarterActivity.kt  # pantalla transparente (ver §6)
│       ├── tile/
│       │   └── ManitoTileService.kt      # botón del menú rápido (ver §6.1)
│       ├── vision/
│       │   ├── VisionService.kt          # LifecycleService, tipo camera
│       │   ├── CameraSource.kt
│       │   ├── HandTracker.kt            # envoltura de MediaPipe
│       │   └── LandmarkRecorder.kt       # solo debug (RF-12)
│       ├── actions/
│       │   ├── ManitoAccessibilityService.kt
│       │   ├── GestureDispatcher.kt      # scroll, toque, zoom
│       │   └── VolumeController.kt
│       └── settings/
│           └── SettingsRepository.kt
├── gesture-engine/                       # Módulo Kotlin/JVM, sin Android
│   └── src/
│       ├── main/kotlin/dev/manito/gestures/
│       │   ├── model/       # HandFrame, Landmark, Handedness, CannedGesture
│       │   ├── features/    # FeatureExtractor, Smoother (EMA), HandFeatures
│       │   ├── recognizers/ # ScrollRecognizer (deslizamiento vertical y horizontal),
│       │   │                # FistHoldRecognizer, PinchRecognizer, PointerRecognizer,
│       │   │                # HomePoseRecognizer, ThumbRecognizer, ZoomRecognizer
│       │   ├── ActivationGate.kt   # pose de activación (armado/desarmado)
│       │   ├── HandCanonicalizer.kt # espeja la mano izquierda a mano canónica derecha
│       │   ├── EngineConfig.kt
│       │   └── GestureEngine.kt
│       └── test/
│           ├── kotlin/...   # pruebas unitarias
│           └── resources/fixtures/   # grabaciones JSON reales (RF-12)
├── specs/
└── .github/workflows/ci.yml
```

La regla de dependencias: `:app` depende de `:gesture-engine`; `:gesture-engine` no depende de nada de Android (ni de MediaPipe). La traducción de los resultados de MediaPipe a `HandFrame` se hace en `HandTracker`, dentro de `:app`.

## 4. Flujo de datos de un fotograma

1. **CameraX** entrega imágenes de la cámara frontal a `ImageAnalysis` con resolución objetivo 640×480, formato `RGBA_8888` y estrategia `STRATEGY_KEEP_ONLY_LATEST` (si el análisis va lento se descartan fotogramas viejos en vez de acumular retraso).
2. **Limitador:** `CameraSource` deja pasar como máximo un fotograma cada ~50–66 ms (15–20 por segundo, configurable) para ahorrar batería (RNF-2).
3. **HandTracker** convierte la imagen en `MPImage` y llama a `recognizeAsync(imagen, timestamp)` del `GestureRecognizer` en modo `LIVE_STREAM`, con una marca de tiempo creciente (`SystemClock.uptimeMillis()`). En este modo MediaPipe devuelve el resultado por un *listener* y descarta un fotograma nuevo si aún está procesando el anterior.
4. El resultado se traduce a un `HandFrame` puro:
   ```kotlin
   data class HandFrame(
       val timestampMs: Long,
       val hands: List<Hand>,          // vacía si no hay mano
   )
   data class Hand(
       val landmarks: List<Landmark>,  // 21 puntos, x/y normalizados 0..1, z relativo a la muñeca
       val handedness: Handedness,     // LEFT / RIGHT (de la persona, no del observador)
       val cannedGesture: CannedGesture?, // gesto de MediaPipe con su puntaje
   )
   ```
5. **GestureEngine.process(frame)** devuelve cero o más `GestureEvent` (`Armed`, `Disarmed`, `Scroll(dir, magnitud)`, `NavBack`, `NavHome`, `NavRecents`, `TogglePause`, `PointerMoved(x, y)`, `Tap`, `VolumeStep(dir)`, `Zoom(factor)`, `HandPresence(bool)`).
6. **ManitoController** decide qué hacer con cada evento según el estado (pausa, gestos activados) y llama a `GestureDispatcher` o `VolumeController`.

Configuración inicial de MediaPipe: `numHands = 1` (2 solo cuando el zoom esté activado), confianzas de detección, presencia y seguimiento en 0,5 (valores por defecto de la librería, ajustables por la sensibilidad). Delegado: CPU (XNNPACK). La primera prueba en una tablet mostró el equipo lento con la visión encendida; la GPU compite con la interfaz y las demás apps, así que se usa la CPU y se reutiliza el bitmap de cada fotograma. La rotación de `ImageAnalysis` sigue a la de la pantalla (las tablets son horizontales de forma natural). Como referencia, Google publica ~17 ms por fotograma en CPU para este reconocedor en un Pixel 6.

## 5. Motor de gestos (`:gesture-engine`)

### 5.0 Mano izquierda y derecha (RF-17)

MediaPipe entrega la lateralidad (`Left` / `Right`, con un puntaje) de cada mano detectada. La documentación aclara que se refiere a la mano de la persona, no a la del observador, y que una imagen volteada en espejo invierte la etiqueta; como `ImageAnalysis` de la cámara frontal no siempre llega espejada igual en todos los teléfonos, `HandTracker` normaliza la etiqueta y esto se comprueba en el celular en la Fase 2.

El motor trabaja con una **mano canónica derecha**: al entrar cada `Hand` de la mano izquierda, `HandCanonicalizer` espeja sus puntos (`x' = 1 − x`). Así cada reconocedor se escribe y se prueba una sola vez:

- Los gestos simétricos (scroll vertical, puño, pinza, 🤟, pulgar, pose de activación) dan el mismo resultado con cualquier mano.
- Las características que dependen del lado (por ejemplo, saber si el pulgar está extendido, que se mide hacia el lado del pulgar) quedan correctas sin código especial.
- Los deslizamientos laterales quedan espejados, que es el comportamiento por defecto (RF-17.5). Con la opción "según la pantalla", el reconocedor de deslizamiento vuelve a invertir el sentido horizontal antes de emitir `NavBack` o `NavRecents`.
- El puntero (RF-7) es la excepción: su posición en pantalla se calcula con la `x` original, porque el cursor tiene que estar donde está el dedo.

Filtro por mano: con el ajuste Derecha o Izquierda, `GestureEngine` descarta la otra mano antes de los reconocedores. Con Ambas y `numHands = 1`, se usa la mano que MediaPipe entregue. La lateralidad se "fija" al inicio de cada gesto: si a mitad de un movimiento el puntaje de lateralidad baja de 0,6 o cambia de etiqueta, se conserva la mano con que empezó (RF-17.6).

### 5.1 Características por fotograma (`FeatureExtractor`)

Todo se normaliza por el **tamaño de la mano** (distancia muñeca → base del dedo medio, puntos 0 y 9), para que los umbrales no dependan de la distancia a la cámara.

| Característica | Cálculo |
|----------------|---------|
| Centro de la palma | promedio de los puntos 0, 5, 9, 13, 17 |
| Velocidad | derivada del centro de la palma, suavizada con media móvil exponencial (EMA, α≈0,5) |
| Dedos extendidos | por dedo: punta más lejos de la muñeca que la articulación media |
| Apertura de pinza | distancia punta pulgar (4) ↔ punta índice (8) / tamaño de la mano |
| Postura | `CannedGesture` de MediaPipe si su puntaje ≥ umbral; si no, se deduce de los dedos extendidos |

### 5.2 Reconocedores

Cada gesto es una pequeña **máquina de estados** independiente. Encima de ellos, `GestureEngine` tiene una **compuerta de activación** (RF-16) y un árbitro que resuelve conflictos con prioridades: Pausa > OK > Clic y esconder el cursor > Cursor > Deslizamiento (scroll y navegación) > Inicio > Volumen.

**Compuerta de activación (RF-16).** Es una máquina de estados del motor, por encima de los reconocedores. Mientras está desarmada, los reconocedores siguen calculando (para que la esfera muestre "mano detectada") pero sus eventos se descartan, salvo `Armed`. El tiempo sale de `timestampMs`, así que se prueba sin esperas reales.

```mermaid
stateDiagram-v2
    [*] --> Desarmado: empieza la visión (opción activada)
    [*] --> Armado: opción desactivada (siempre armado)
    Desarmado --> Armado: mano abierta quieta 1 s → evento Armed
    Armado --> Armado: gesto ejecutado → reinicia la ventana
    Armado --> Desarmado: pasa la ventana sin gestos (10 s por defecto) → evento Disarmed
    Armado --> Pausa: puño 1 s
    Pausa --> Armado: puño 1 s (ventana completa)
```

"Mano abierta quieta" significa: postura `Open_Palm`, velocidad del centro de la palma por debajo de `armStillnessMax` durante `armHoldMs`, y la palma de frente (los puntos de las bases de los dedos 5 y 17 separados al menos un mínimo, para descartar la mano de canto). Como el scroll también empieza con la mano abierta, el reconocedor de deslizamiento no arranca hasta que la compuerta está armada; armar pide quietud y deslizar pide movimiento, así no se confunden.

Reconocedores:

```mermaid
stateDiagram-v2
    [*] --> Inactivo
    Inactivo --> Candidato: postura correcta N fotogramas seguidos
    Candidato --> Inactivo: se pierde la postura
    Candidato --> Activo: se cumple la condición (desplazamiento, tiempo, distancia)
    Activo --> Enfriamiento: se emite el evento
    Enfriamiento --> Inactivo: pasa el enfriamiento y la mano vuelve a la zona neutra
```

**Scroll con poses quietas (RF-4, por defecto desde el 2026-12-25):** `PoseScrollRecognizer`. Índice arriba (`Pointing_Up`, o solo el índice extendido) → `Scroll(UP, steady = true)`; símbolo de paz (`Victory`, o índice y medio extendidos) → `Scroll(DOWN, steady = true)`. Con `steady` la dirección es la de la página. Primer deslizamiento a los 300 ms (`poseScrollHoldMs`) y luego uno por segundo (`poseScrollRepeatMs`) mientras se sostiene; otra postura breve se tolera 300 ms. En la app, cada uno es un deslizamiento del 55 % del alto en 300 ms, centrado y con su impulso natural: así TikTok y apps parecidas pasan de video (con uno corto el video rebota) y Chrome avanza con su animación suave. La primera versión hacía pasos del 20 % cada 350 ms terminados con el dedo quieto; en la tablet se veían como saltitos y TikTok no pasaba de video. En el registro solo queda el primer deslizamiento de cada serie. La pausa de "10 segundos entre acciones" que se notó en la tablet era la ventana de activación: tras un scroll por movimiento que no contaba, los gestos se desarmaban a los 10 s; con la pose, cada paso reinicia la ventana.

**Scroll por movimiento (RF-4, opción `ScrollMode.SWIPE`):** (ajustado el 2026-12-25 tras la primera prueba en la tablet, donde muchos movimientos reales no contaban)
- Postura: mano abierta (`Open_Palm` o ≥ 4 dedos extendidos) durante 3 fotogramas.
- El punto de partida acompaña a la mano mientras está **en reposo** (velocidad bajo `scrollRestVelocity`, 0,5 tamaños de mano por segundo). El desplazamiento se mide desde ahí, así cuenta el movimiento entero, también su arranque lento. Antes el punto de partida seguía a la mano mientras la velocidad suavizada no llegaba al mínimo, y se perdía el comienzo de cada movimiento.
- Se activa cuando el desplazamiento vertical supera `scrollThreshold` (por defecto 0,6 tamaños de mano), **la velocidad vertical más alta del movimiento** llegó al mínimo (1 tamaño de mano por segundo) y el ángulo está dentro de ±35° de la vertical. Contar la velocidad más alta, y no la del último fotograma, deja pasar los movimientos que frenan al final.
- Emite `Scroll(dirección, magnitud)`; la magnitud es esa velocidad más alta (más rápido = más distancia).
- Enfriamiento de 400 ms. Para volver a disparar, la mano tiene que **descansar** cerca del punto de partida (histéresis): la mano que regresa, aunque se pase, no genera un scroll en sentido contrario. Si descansa 1,5 s (`scrollRestartRestMs`) en otro lugar, ese lugar pasa a ser el nuevo punto de partida, para que el scroll no quede trabado.
- Ya confirmada la mano abierta, una postura que MediaPipe no sabe decir (desconocida, pasa con la mano en movimiento) no corta el scroll; otra postura se tolera hasta 300 ms (`postureGraceMs`) antes de empezar de nuevo.
- Cada movimiento que no termina en scroll queda explicado en el diagnóstico del motor: muy inclinado (con el ángulo), corto (con la distancia) o lento; y un gesto que la compuerta no deja pasar, como bloqueado por estar desarmado o en pausa. La pantalla de práctica y Logcat lo muestran.
- La velocidad y la magnitud se miden en tamaños de mano por segundo. La dirección es la de la mano (`UP` = la mano sube); el sentido del contenido (scroll natural o invertido, RF-4.2) lo aplica la app.

**Navegación (RF-15):** el reconocedor de deslizamiento clasifica la dirección dominante del movimiento de la mano abierta: vertical → `Scroll`; horizontal hacia la izquierda → `NavBack`; horizontal hacia la derecha → `NavRecents` (izquierda y derecha desde el punto de vista del usuario, ya corregido el espejo de la cámara frontal). Mismos umbrales que el scroll pero con ±35° de la horizontal y enfriamiento de 800 ms. La pose 🤟 (`ILoveYou` de MediaPipe) sostenida 1 s → `NavHome`.

**OK → captura (RF-18):** la postura OK se reconoce por los puntos (MediaPipe no tiene ese gesto entrenado): apertura de pinza ≤ 0,3 tamaños de mano y medio, anular y meñique extendidos. Sostenida 0,5 s → `OkSign`, una vez por gesto, con 1,5 s de enfriamiento. La app la ejecuta con `performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)`. Prioridad: después de la pausa y antes del deslizamiento.

**Pausa (RF-5):** puño (`Closed_Fist`) sostenido 1 s → `TogglePause`. Enfriamiento de 1,5 s para que no se active y desactive seguido.

**Cursor (RF-7, hecho el 2026-12-25):** `CursorRecognizer`. Pose "te quiero" (`ILoveYou` de MediaPipe, o índice y meñique extendidos con medio y anular doblados) durante 3 fotogramas → `CursorMoved(x, y, pressed)` en cada fotograma con la punta del índice (punto 8) en la vista del usuario, sin espejar la mano izquierda, filtrada con un filtro *One Euro* (corte mínimo 1 Hz, beta 5). La app estira la zona central de la imagen (15 %–85 %) a toda la pantalla (`CursorZone`) y dibuja el cursor en una ventana de accesibilidad que no recibe toques (`CursorOverlay`). Al dejar la pose (más de 300 ms) o perder la mano → `CursorHidden`. Mover el cursor no queda como "último gesto" en el diagnóstico, para no llenar el registro.

**Clic con gatillo (RF-7):** con el cursor visible, el pulgar cuenta como pegado cuando su punta queda a menos de 0,4 tamaños de mano de la base del índice (punto 5) y como suelto sobre 0,55 (histéresis). Al pegarlo el cursor se congela; al soltarlo antes de 800 ms → `CursorClick` en la posición congelada. La app lo hace con un trazo de 60 ms de `dispatchGesture`. En la pantalla de práctica el toque solo se hace sobre el botón de prueba. Se descartó la pinza porque se confunde con el gesto OK.

**Volumen (RF-6, cambiado el 2026-12-25):** `VolumeRecognizer`. La postura `THREE_FINGERS` (índice, medio y anular extendidos) se deduce de los puntos antes de mirar el gesto de MediaPipe, que suele decir paz; solo cede ante una mano abierta con el pulgar fuera que MediaPipe da por segura, para no romper el armado. Tras 300 ms con la pose se toma la altura de la palma; cada 0,3 tamaños de mano hacia arriba o hacia abajo emite `Volume(UP/DOWN)` y mueve el punto de partida. La app llama a `AudioManager.adjustStreamVolume(STREAM_MUSIC, …, FLAG_SHOW_UI)`.

**Inicio y Volver (RF-15, 2026-12-26):** `NavigationRecognizer`. `Thumb_Up` de MediaPipe sostenido 500 ms → `Navigate(HOME)`, `Thumb_Down` → `Navigate(BACK)`; una vez por pose y 800 ms de enfriamiento. No se deducen de los puntos, para no confundir un puño con el pulgar algo suelto. La app llama a `performGlobalAction(GLOBAL_ACTION_HOME / GLOBAL_ACTION_BACK)`; en Probar gestos solo se cuenta.

**Clic sobre la esfera (RF-7.6):** `SphereOverlay` le dice al controlador dónde está la esfera cada vez que la coloca; el toque lleva ese rectángulo y `GestureDispatcher` no toca si el punto cae dentro o a 12 dp.

**Zoom (RF-8, hecho el 2026-12-26):** `ZoomRecognizer`, con los **dos índices arriba** (aprobado por Mharco; las manos abiertas chocan con la pose de activación). Mira todas las manos del fotograma aunque el ajuste diga solo una. Tras 300 ms toma la distancia entre las puntas de los índices, en tamaños de mano; cada vez que crece 1,25 veces emite `Zoom(IN)` y cada vez que se achica lo mismo, `Zoom(OUT)`. Mientras sigue el zoom, el scroll con el índice no actúa. La app hace un pellizco de 250 ms en el centro de la pantalla. MediaPipe busca dos manos (`numHands = 2`) solo si el zoom está activado.

**Rotación de la imagen (2026-12-26):** el sensor de la cámara frontal de la tablet está montado de lado; en vertical la imagen llegaba girada 90° a MediaPipe, cuyos gestos entrenados leían un pulgar a la izquierda como pulgar abajo. `HandTracker` gira cada imagen según `rotationDegrees` de CameraX antes de pasarla a MediaPipe, y el mapeo de puntos solo espeja. Además, el pulgar arriba o abajo se reconoce por los puntos si el pulgar es largo y está a menos de 40° de la vertical, y con el zoom activo el primer paso del índice arriba espera 500 ms y no actúa si se ve la otra mano.

**Botón "Esfera" del menú rápido (2026-12-26):** `SphereTileService`, aparte de "Manito", muestra u oculta la esfera (el mismo ajuste que "Mostrar esfera" en Inicio). No toca la visión: con la esfera oculta los gestos siguen y la visión se apaga con "Manito". Sin accesibilidad no está disponible y abre la app. La lógica está en `TileLogic.sphereStatus` y `onSphereClick`, probadas.

**Ajustes (RF-10, 2026-12-26):** `ManitoSettings` y `SettingsCodec` (Kotlin puro, probados) guardan en `SharedPreferences` la mano, cuánto duran armados (5, 10, 30 s o siempre, que apaga la pose de activación), el apagado automático (2, 5, 10 min o nunca) y los gestos desactivados. `ManitoController.applySettings` cambia el motor sin apagar la visión.

**Sensibilidad, vibración y tamaño de la esfera (2026-12-28):** la sensibilidad multiplica todos los tiempos de sostener una pose (`armHoldMs`, `pauseHoldMs`, `navHoldMs`, `okHoldMs`, scroll por pose, volumen y zoom): baja ×1,5, media ×1, alta ×0,7. Así la pausa sigue siendo más larga que Inicio con cualquier sensibilidad (el arreglo 11c). Los umbrales de forma (pulgar, puño) no cambian: esos los afinará la calibración personal. La vibración es un toque de 30 ms cuando un gesto actúa (no con el cursor moviéndose), por eso el manifiesto declara `VIBRATE`. La esfera tiene tres tamaños del círculo: chica 44 dp, normal 56 dp y grande 68 dp, más 12 dp de anillo; al cambiarlo, la ventana se vuelve a crear en el mismo lugar.
**Qué hace cada gesto (diseño 17, 2026-12-28):** `ActionMap` (Kotlin puro, probado) guarda solo lo que el usuario cambió; lo demás queda de fábrica. El motor no cambia: sigue dando `Navigate`, `OkSign` y `Scroll`, y `ManitoController` traduce cada uno a la acción elegida antes de llamar al servicio de accesibilidad (`GestureActions.systemAction` para Apps recientes, Notificaciones y Bloquear pantalla). En práctica solo la captura actúa, como antes. El puño, tres dedos, "te quiero" y el zoom no se pueden cambiar: el puño tiene que poder parar todo y los otros hacen cosas continuas.
**Calibración personal (diseño 16, 2026-12-28):** `HandShape` resume la forma de la mano en 9 números que no dependen de la posición ni del tamaño: cuánto se estira cada dedo, cuánto asoma el pulgar por arriba y por abajo del resto de la mano, y las aperturas pulgar–índice e índice–medio. `CalibrationRecorder` graba 2 s de la pose; guarda la mediana como centro y un radio de dos veces la distancia del 90 % de las formas (entre 0,12 y 0,3). No guarda si vio la mano menos de 12 veces, si la forma cambió mucho o si choca con otra pose ya calibrada. `Calibration` va en `EngineConfig`: `FeatureExtractor` mira primero si la mano cae dentro del radio de una pose grabada, y con margen claro sobre la segunda; si no, decide la versión de fábrica. Mientras graba, el motor no procesa (un puño grabado no pausa). Se guarda como JSON en `SharedPreferences`; si no se entiende, se lee como sin calibrar.

**Prueba de precisión (diseño 18, T7.1, 2026-12-30):** al final de Probar gestos. El usuario elige gesto, distancia (cerca, media, lejos) y ángulo (de frente, de lado, inclinada), lo hace y anota si Manito lo reconoció; si no, qué vio en su lugar. `AccuracyLog` (Kotlin puro, probado) arma el resumen por gesto, distancia, ángulo y combinación, y las confusiones. `AccuracyStore` guarda cada intento en un CSV de la app y los puntos de la mano del último segundo y medio (`ManitoController.recentFrames`) en un JSONL con el formato del grabador, unidos por `intento_<tiempo>_<gesto>_<bien|mal>`. Exportar deja en Descargas/Manito el reporte legible con el CSV al final y el archivo de puntos, con botón para compartir los dos.

### 5.3 Valores por defecto (`EngineConfig`)

La tabla es el plan original. Lo que se hizo (2026-12-28) es más simple: la sensibilidad solo escala los tiempos de sostener una pose (ver Ajustes, arriba).

| Parámetro | Baja | Media (defecto) | Alta |
|-----------|------|------|------|
| Fotogramas para confirmar postura | 5 | 3 | 2 |
| Umbral de scroll (tamaños de mano) | 0,8 | 0,6 | 0,45 |
| Puntaje mínimo de gesto de MediaPipe | 0,7 | 0,6 | 0,5 |
| Enfriamiento de scroll | 500 ms | 400 ms | 300 ms |
| Tiempo de mano quieta para armar (`armHoldMs`) | 1 200 ms | 1 000 ms | 700 ms |
| Ventana de activación | configurable por el usuario: 10 s por defecto (5–30 s) | | |
| Enfriamiento de navegación | 1 000 ms | 800 ms | 600 ms |

Además, para todas las sensibilidades: ángulo máximo del scroll ±35°, velocidad de reposo 0,5 y velocidad mínima 1 tamaño de mano por segundo, tolerancia de postura 300 ms, nuevo punto de partida tras 1,5 s quieta.

Estos números son el punto de partida; se ajustan con las grabaciones reales (RF-12) y el protocolo de RNF-4.

### 5.4 Reglas de diseño del motor

- Es **determinista**: con la misma secuencia de `HandFrame` siempre produce los mismos eventos. El tiempo viene en cada fotograma (`timestampMs`), nunca del reloj del sistema, así las pruebas no dependen de esperas reales.
- No guarda imágenes, solo puntos.
- Si se pierde la mano, todos los reconocedores vuelven a `Inactivo` (la compuerta de activación sigue armada hasta que se acabe su ventana).

## 6. Encender la visión: el punto delicado

Android pone tres reglas que afectan directamente a Manito:

1. Desde Android 11, una app solo puede usar la cámara en segundo plano dentro de un servicio en primer plano declarado con `foregroundServiceType="camera"`.
2. Desde Android 14, ese servicio además exige declarar `FOREGROUND_SERVICE_CAMERA`, y **no se puede crear mientras la app está en segundo plano**: la documentación pide llamar a `startForegroundService()` mientras la app tiene una pantalla (activity) visible, salvo excepciones (por ejemplo, tocar una notificación de la app). La esfera flotante **no** está en esa lista de excepciones, así que encender la cámara directamente desde la esfera fallaría con `SecurityException`.
3. Sí está permitido **abrir una activity desde segundo plano** a una app con el permiso "Mostrar sobre otras apps" o con un servicio que el sistema mantiene enlazado, como su servicio de accesibilidad o su botón del menú rápido. Manito usa este último caso: la esfera vive en el servicio de accesibilidad.

Solución: al tocar "Encender visión", la esfera abre `VisionStarterActivity`, una pantalla transparente y sin animación. Como esa pantalla está visible, inicia `VisionService` y se cierra enseguida. El usuario no la nota y sigue en la app que estaba usando.

```mermaid
sequenceDiagram
    actor U as Usuario
    participant E as Esfera (overlay)
    participant T as VisionStarterActivity (transparente)
    participant V as VisionService (FGS camera)
    participant C as CameraX + MediaPipe

    U->>E: toca "Encender visión"
    E->>T: startActivity (permitido: servicio de accesibilidad enlazado)
    T->>V: startForegroundService() con la pantalla visible
    T-->>T: finish() sin animación
    V->>V: startForeground(notificación, TYPE_CAMERA)
    V->>C: abrir cámara frontal y empezar análisis
    C-->>E: estado "visión encendida" (esfera turquesa)
```

Respaldo: la notificación de Manito tiene la acción "Encender visión"; iniciar el servicio desde una notificación está entre las excepciones documentadas. Esto se valida en el celular en la Fase 3 (ver riesgos).

### 6.1 Botón del menú rápido (Quick Settings tile)

`ManitoTileService` extiende `TileService` y se declara en el manifiesto con el permiso `BIND_QUICK_SETTINGS_TILE` y la acción `android.service.quicksettings.action.QS_TILE`, con etiqueta "Manito" (máximo 18 caracteres) y un icono monocromo de mano. Se usa el **modo activo** (`<meta-data android:name="android.service.quicksettings.ACTIVE_TILE" android:value="true"/>`): el botón solo se actualiza cuando la app lo pide con `TileService.requestListeningState()`, que `ManitoController` llama cada vez que cambia el estado de la visión. Así no consume nada mientras el menú no está abierto.

Al tocarlo (`onClick`):
- **Visión apagada:** el tile **no** inicia el servicio de cámara directamente, porque tocar un tile no figura entre las excepciones documentadas para crear un servicio de cámara desde segundo plano. En su lugar abre la misma `VisionStarterActivity` con `startActivityAndCollapse()`, que además cierra el menú rápido. En Android 14+ se usa la versión que recibe un `PendingIntent` (la que recibe un `Intent` está obsoleta desde esa versión); el `Intent` lleva `FLAG_ACTIVITY_NEW_TASK`. Si el teléfono está bloqueado (`isLocked()`), se usa `unlockAndRun { … }` para pedir el desbloqueo primero (RF-13.6).
- **Visión encendida:** detiene `VisionService` directamente; apagar no tiene restricciones.

Estados del botón: `STATE_ACTIVE` (visión encendida), `STATE_INACTIVE` (apagada), `STATE_UNAVAILABLE` (faltan permisos de cámara o de mostrar sobre otras apps).

Para que el usuario lo encuentre, en Android 13+ la pantalla de Inicio llama a `StatusBarManager.requestAddTileService(…)`, que muestra el diálogo del sistema para añadirlo; Google recomienda pedirlo en contexto (por ejemplo, la primera vez que el usuario enciende la visión con éxito) y el sistema deja de mostrarlo si el usuario lo rechaza varias veces. En versiones anteriores se muestran los pasos para añadirlo a mano.

### 6.2 Apagar

Apagar es más simple: la esfera o la notificación envían `stopService`, el servicio libera la cámara y llama a `stopForeground`.

### 6.3 Estados de la visión

```mermaid
stateDiagram-v2
    [*] --> Apagada
    Apagada --> Encendiendo: Encender visión
    Encendiendo --> Activa: cámara lista
    Encendiendo --> Apagada: error de cámara o permiso
    Activa --> Pausada: puño 1 s
    Pausada --> Activa: puño 1 s
    Activa --> Apagada: Apagar · sin mano N min · pantalla apagada · error
    Pausada --> Apagada: Apagar · sin mano N min · pantalla apagada · error
```

## 7. Ejecutar acciones (`ManitoAccessibilityService`)

Configuración en `res/xml/accessibility_service_config.xml`: `android:canPerformGestures="true"`, `android:isAccessibilityTool="false"` (ver §14), una `android:description` clara en español, sin pedir eventos de contenido (`accessibilityEventTypes` mínimo), porque Manito no necesita leer la pantalla. Esto reduce consumo y es más respetuoso con la privacidad.

`GestureDispatcher` construye gestos con `GestureDescription` (API 24+) y los envía con `dispatchGesture`:

| Acción | Gesto inyectado |
|--------|-----------------|
| Scroll | un trazo vertical de ~35 % del alto de pantalla, centrado en la zona de contenido y lejos de la esfera, duración 150–250 ms (más corto = más inercia) |
| Toque | trazo de un punto, 50 ms, en la posición del cursor |
| Zoom | dos trazos simultáneos que se separan o juntan desde el centro |
| Volver / Inicio / Apps recientes | sin trazos: `performGlobalAction(GLOBAL_ACTION_BACK)`, `GLOBAL_ACTION_HOME`, `GLOBAL_ACTION_RECENTS` |

Volumen no necesita accesibilidad: `AudioManager.adjustStreamVolume(STREAM_MUSIC, ADJUST_RAISE/LOWER, FLAG_SHOW_UI)`.

Detalles:
- Antes de inyectar, se verifica que el punto no caiga sobre la esfera.
- Si llega un gesto mientras otro aún se está ejecutando, se descarta (el `GestureResultCallback` indica cuándo terminó).
- La pantalla de la app se adapta a la orientación: `CoordinateMapper` aplica el espejo de la cámara frontal y la rotación actual.

## 8. Permisos y orden en que se piden

| # | Permiso | Cómo se pide | Para qué |
|---|---------|--------------|----------|
| 1 | `CAMERA` | Diálogo normal de permisos | Ver la mano |
| 2 | `POST_NOTIFICATIONS` (Android 13+) | Diálogo normal | Notificación de visión encendida con botón "Apagar" |
| 3 | Servicio de accesibilidad | Pantalla de consentimiento y luego `Settings.ACTION_ACCESSIBILITY_SETTINGS`; comprobar con la conexión del servicio | Scroll, clic, captura, esfera y cursor |

Desde la Fase 3 no se pide "Mostrar sobre otras apps" (`SYSTEM_ALERT_WINDOW`): la esfera y el cursor son ventanas del servicio de accesibilidad.

**Fase 4 (hecha el 2026-12-25).** `PermissionFlow` y `RestrictedSettings` (Kotlin puro, probados) deciden el paso actual, si se muestra el recorrido al abrir y si hay que explicar los ajustes restringidos (Android 13+ e instaladora que no es una tienda, como el instalador de paquetes al abrir un APK). `PermissionsScreen` sigue el diseño "Permisos": "Paso N de M", barra de progreso, el motivo antes de cada diálogo, la lista de pasos con Listo, Pendiente o No aceptada, y la pantalla final "Todo listo". La decisión de Accesibilidad, si las notificaciones se saltaron y si el recorrido terminó se guardan en `SharedPreferences` (`PermissionPrefs`).

Permisos declarados en el manifiesto sin diálogo: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA`, `VIBRATE`. **No se declara `INTERNET`** (RNF-1).

Antes del permiso 1 se muestra una pantalla corta que explica que las imágenes se analizan en el teléfono y no se guardan ni se envían. Antes del permiso 4 se muestra la **pantalla de consentimiento de Accesibilidad** (RF-14): dedicada solo a ese permiso, dice qué permite, qué no hace y para qué se usa, y tiene dos botones, "Acepto, ir a Ajustes" y "Ahora no". Solo el primero abre Ajustes. La decisión se guarda; si el usuario dijo "Ahora no", la pantalla vuelve a aparecer cuando intente activar un gesto que necesita Accesibilidad. Este flujo es el que pide Google Play (§14).

El orden va del más común al más delicado: así la persona ya entendió la app antes de llegar a Accesibilidad, que es el permiso que más desconfianza genera. Cada paso muestra antes una frase con el motivo.

Nota sobre Android 13+: si la app se instala desde un archivo APK (no desde una tienda), Android bloquea activar su servicio de accesibilidad hasta que el usuario entre a *Ajustes → Apps → Manito → ⋮ → Permitir ajustes restringidos*. La pantalla de Inicio debe detectar este caso y explicar los pasos (RF-1.6). Instalar desde Android Studio por USB normalmente no lo dispara, pero compartir el APK con otra persona sí.

## 9. Ajustes (DataStore)

```kotlin
data class ManitoSettings(
    val sensitivity: Sensitivity = Sensitivity.MEDIUM,
    val naturalScroll: Boolean = true,
    val autoOffMinutes: Int? = 2,          // null = nunca
    val enabledGestures: Set<GestureId> = setOf(SCROLL, PAUSE),
    val requireActivationPose: Boolean = true,
    val dominantHand: HandPreference = HandPreference.BOTH, // RIGHT, LEFT, BOTH
    val mirrorLateralForLeftHand: Boolean = true,
    val activationWindowSeconds: Int = 10, // 5..30
    val sphereSizeDp: Int = 56,
    val sphereEdge: Edge = Edge.RIGHT, val sphereY: Float = 0.5f,
    val hapticFeedback: Boolean = true,
    val maxAnalysisFps: Int = 15,
)
```

`SettingsRepository` expone `Flow<ManitoSettings>`; `GestureEngine` recibe un `EngineConfig` nuevo cuando cambia la sensibilidad, sin reiniciar la cámara (RF-10.2).

## 10. Interfaz

Pantallas (según el diseño de noviembre): **Inicio** (estado de la visión, botón mostrar esfera, lista de permisos), **Esfera en reposo**, **Menú de la esfera**, **Visión encendida** (esfera turquesa y, opcionalmente, una miniatura de la mano detectada dibujada con puntos, nunca la imagen), **Gestos** (lista con interruptores y modo Probar), **Ajustes**.

Estilo: fondo oscuro, acento turquesa `#3DD9C1`, ámbar para pausa, tipografía Material 3. La esfera y el cursor se dibujan con `View` simples (más livianos que Compose dentro de una ventana flotante); el resto con Compose.

**Esfera (Fase 3).** `SphereView` dibuja un `SphereLook` que calcula `SphereLooks` (Kotlin puro, probado en `:app` sin Android) a partir del estado, el diagnóstico del motor y la hora:

| Estado | Cómo se ve |
|--------|-----------|
| Visión apagada | Gris semitransparente con una mano |
| Encendiendo | Contorno turquesa tenue |
| Mirando (desarmada) | Fondo oscuro con contorno turquesa y un ojo; un anillo late mientras ve la mano |
| Armada | Turquesa con un anillo que se vacía y los segundos que quedan (`EngineDiagnostics.armedUntilMs`) |
| En pausa | Ámbar con el icono de pausa |
| Gesto reconocido | Durante 1 s, la flecha del scroll o la cámara del OK sobre turquesa; si lo vio desarmada o en pausa, gris con borde ámbar |

Se actualiza 10 veces por segundo con la visión encendida y 2 con ella apagada. Su posición se guarda como borde y altura relativa (`SphereGeometry`), así sobrevive a la rotación.

## 11. Estrategia de pruebas (TDD)

Se sigue el ciclo **rojo → verde → refactorizar**: primero una prueba que falla describiendo el comportamiento, después el código mínimo que la pasa, y luego se limpia.

```mermaid
flowchart TB
    subgraph JVM["Pruebas en la JVM (rápidas, corren en CI)"]
        U1[":gesture-engine<br/>reconocedores, árbitro, características"]
        U2[":app (test/)<br/>CoordinateMapper, máquina de estados de visión,<br/>SettingsRepository, ManitoController"]
    end
    subgraph DEV["En el dispositivo"]
        I1["Pruebas instrumentadas (androidTest)<br/>DataStore, permisos (opcional)"]
        M1["Pruebas manuales con protocolo<br/>precisión, latencia, batería"]
    end
    JVM --> DEV
```

| Nivel | Qué | Herramientas | Quién lo corre |
|-------|-----|--------------|----------------|
| Unitarias del motor | Cada reconocedor y el árbitro, con secuencias de `HandFrame` | JUnit 5, aserciones de Kotest o AssertJ | Claude, el autor y CI |
| Pruebas con grabaciones reales | Archivos JSON grabados en el celular (RF-12), en `gesture-engine/src/test/resources/fixtures/`. Lo esperado sale del nombre: `armar_*` → un `Armed`; `scroll_arriba_*` → un `Scroll(UP)`; `scroll_abajo_*` → un `Scroll(DOWN)`; `puño_*` → un `TogglePause`; `mano_libre_*` → nada. El formato JSON está descrito en `recording/Recording.kt` | JUnit 5 parametrizado | Claude, el autor y CI |
| Unitarias de `:app` | Lógica sin pantalla: mapeo de coordenadas, estados de la visión, controlador | JUnit + corrutinas de prueba (`kotlinx-coroutines-test`) | CI |
| Instrumentadas | Lo que necesita Android real | AndroidX Test | El autor (opcional) |
| Manuales | Gestos con la cámara, latencia, batería, falsos positivos | Protocolo en [tasks.md](tasks.md) | El autor en su celular |

Constructores de datos de prueba para que las pruebas se lean como frases:

```kotlin
@Test
fun `mano abierta que sube 0,7 tamaños de mano produce un scroll hacia arriba`() {
    val frames = hand(OPEN_PALM).at(y = 0.6f).moveTo(y = 0.35f, overMs = 250)
    val events = engine.processAll(frames)
    assertThat(events).containsExactly(Scroll(Direction.UP, any()))
}
```

## 12. Integración continua (GitHub Actions)

Archivo `.github/workflows/ci.yml`, se ejecuta en cada `push` y en cada `pull_request`:

```mermaid
flowchart LR
    P[push / PR] --> CO[checkout] --> J[JDK 17 Temurin] --> G[setup-gradle<br/>con caché]
    G --> T["./gradlew test"]
    T --> L["./gradlew lint"]
    L --> K["./gradlew koverVerify<br/>koverXmlReport"]
    K --> A["./gradlew assembleDebug"]
    A --> U[subir APK debug<br/>y reporte de cobertura<br/>como artefactos]
```

- Acciones: `actions/checkout`, `actions/setup-java`, `gradle/actions/setup-gradle`, `actions/upload-artifact` (versión mayor más reciente al crear el workflow).
- **Cobertura con Kover** (`org.jetbrains.kotlinx.kover`): regla de verificación en `:gesture-engine` con mínimo 80 % de líneas.
  ```kotlin
  // gesture-engine/build.gradle.kts
  kover {
      reports {
          verify {
              rule { minBound(80) }
          }
      }
  }
  ```
  `koverVerify` hace fallar el build si la cobertura baja del umbral; `koverHtmlReport` genera el reporte para revisarlo en el navegador.
- El APK de depuración queda como artefacto descargable del run (útil para instalarlo en el celular sin compilar).
- Protección sugerida para la rama `main`: exigir que el CI pase antes de fusionar un pull request.
- Sin CD: no se publica en ninguna tienda.

## 13. Riesgos técnicos y mitigación

| Riesgo | Impacto | Mitigación |
|--------|---------|------------|
| Android 14+ no deja crear el servicio de cámara desde la esfera | No se puede encender la visión desde otras apps | Pantalla transparente `VisionStarterActivity` (§6) y respaldo desde la notificación. Se valida en el celular en la Fase 3. |
| Capas de personalización (HyperOS/MIUI en Xiaomi y POCO) matan servicios en segundo plano o restringen ventanas flotantes | La visión se apaga sola o la esfera desaparece | Servicio en primer plano con notificación; guiar al usuario a quitar la optimización de batería para Manito y activar el inicio automático si hace falta. Probar en el celular real desde la Fase 2. |
| Falsos positivos (la mano se mueve sin intención) | Scroll o clics no deseados | Visión solo bajo demanda, confirmación por varios fotogramas, enfriamiento, histéresis, pausa con el puño y medición con el protocolo de RNF-4. |
| Consumo de batería y calor | Experiencia mala en uso largo | Resolución baja, límite de 15–20 análisis por segundo, apagado automático sin mano, medir en la Fase 2. |
| Poca luz o mano lejos | No detecta | Mostrar en la esfera si hay mano detectada; documentar la distancia recomendada; modo Probar en la pantalla Gestos. |
| Algunas apps ignoran gestos inyectados o tienen zonas especiales | La acción no ocurre | Probar con apps comunes (Chrome, YouTube, apps de recetas, PDF); documentar las que no funcionan. |
| Google Play revisa con detalle las apps que usan `AccessibilityService` | Rechazo o suspensión al publicar | Diseñar desde el inicio según la política (§14): consentimiento propio, uso determinista y acotado, sin leer la pantalla, sin recopilar datos, declaraciones y videos preparados. |
| Tocar el botón del menú rápido tampoco permite crear el servicio de cámara | No enciende desde el tile | Abrir `VisionStarterActivity` con `startActivityAndCollapse()` (§6.1). Se valida en el celular en la Fase 3. |
| Ajustes restringidos en Android 13+ al instalar por APK | No se puede activar Accesibilidad | Detectarlo y mostrar los pasos (RF-1.6, §8). |
| El modelo aumenta el tamaño del APK | APK más pesado | Incluir solo `gesture_recognizer.task`; medir el tamaño en CI. |

## 14. Preparación para Google Play

Publicar no es parte de este trabajo, pero la app se construye para que publicar no obligue a rediseñar (RNF-14). Lo que exige hoy la política de Google Play y cómo lo cumple Manito:

| Exigencia de Google Play | Cómo la cumple Manito |
|--------------------------|-----------------------|
| **Uso de la API de Accesibilidad acotado.** La automatización solo se permite para un propósito estrecho y claro; las acciones autónomas (la app decide y actúa por su cuenta) están prohibidas, pero la automatización determinista definida por el usuario ("si pasa X, haz Y") no. | Cada acción la dispara un gesto concreto del usuario frente a la cámara, con una regla fija (mano abierta que sube → scroll). Manito no lee el contenido de la pantalla ni decide nada por su cuenta. |
| **`isAccessibilityTool`.** Solo para apps cuyo propósito principal es ayudar a personas con discapacidad (por ejemplo, sistemas de entrada para discapacidad motora). | Manito nace para manos ocupadas o sucias, así que se declara `isAccessibilityTool="false"` y se sigue el camino de "app que no es herramienta de accesibilidad". Si en el futuro el foco pasa a ser personas que no pueden tocar la pantalla, se puede revisar esta decisión. |
| **Divulgación destacada y consentimiento** dentro de la app, durante el uso normal (no escondida en menús), que describa qué datos se acceden y cómo se usan, que exija una acción afirmativa (tocar "Acepto"), separada de otras divulgaciones y no solo en la política de privacidad. | Pantalla de consentimiento de Accesibilidad (RF-14, §8), mostrada en el flujo de Inicio antes de abrir Ajustes. |
| **Declaración de Accesibilidad en Play Console:** motivos de uso, si se recopilan datos por la API y un video que muestre abrir la app, llegar a la divulgación, los caminos de aceptar y de no aceptar (incluido volver a mostrarla) y una función principal. | Motivo: funcionalidad de la app. Datos recopilados: ninguno. Video grabado en la Fase 8. |
| **Servicio en primer plano de tipo cámara:** declarar `foregroundServiceType="camera"` y `FOREGROUND_SERVICE_CAMERA`, y completar en Play Console la declaración con la función, el impacto si el sistema la pausa o reinicia, el caso de uso ("acceso a la cámara en segundo plano") y un video que muestre al usuario iniciando la cámara. | Ya está en el diseño (§6, §8). La declaración y el video se preparan en la Fase 8. |
| **Política de privacidad** pública (obligatoria para apps que piden cámara) y formulario de **Seguridad de los datos**. | Política de privacidad en el repositorio y publicada en GitHub Pages: no se recopilan, guardan ni comparten imágenes ni datos; la app no tiene acceso a internet. Formulario: "no recopila datos". |
| **La ficha de la tienda explica el uso de Accesibilidad.** | Párrafo propio en la descripción completa (`docs/play/ficha.md`). |
| Nivel de API objetivo reciente | `targetSdk` = API estable más reciente (§1). |

Fuentes: política de uso de la API de Accesibilidad (support.google.com/googleplay/android-developer/answer/10964491) y requisitos de servicios en primer plano (support.google.com/googleplay/android-developer/answer/13392821), consultadas el 2026-12-24 y otra vez el 2026-12-28 (T8.1): sin cambios que afecten a Manito. La única novedad anunciada para servicios en primer plano es que la geovalla deja de ser un caso de uso aprobado el 27 de enero de 2027, y Manito no la usa. La ficha tiene que documentar el uso de Accesibilidad, y eso ya está en el borrador. La política cambia; se vuelve a revisar antes de publicar.

Borradores listos (Fase 8): política de privacidad en español e inglés (`docs/privacidad.md`), textos de la ficha (`docs/play/ficha.md`) y respuestas de las declaraciones de Play Console (`docs/play/declaraciones.md`). La compilación de release usa R8 con reglas para MediaPipe (`app/proguard-rules.pro`); el CI compila el AAB sin firmar y anota su tamaño. La tarea `verificarSinInternet` falla si el manifiesto final pide permisos de red.

## 15. Referencias consultadas

- MediaPipe Hand Landmarker para Android: https://developers.google.com/edge/mediapipe/solutions/vision/hand_landmarker/android
- MediaPipe Gesture Recognizer: https://developers.google.com/edge/mediapipe/solutions/vision/gesture_recognizer
- Tipos de servicio en primer plano: https://developer.android.com/develop/background-work/services/fgs/service-types
- Restricciones para iniciar servicios en primer plano desde segundo plano: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Restricciones para abrir activities desde segundo plano: https://developer.android.com/guide/components/activities/background-starts
- Crear un servicio de accesibilidad: https://developer.android.com/guide/topics/ui/accessibility/service
- Botones del menú rápido (Quick Settings tiles): https://developer.android.com/develop/ui/views/quicksettings-tiles
- Google Play, uso de la API de Accesibilidad: https://support.google.com/googleplay/android-developer/answer/10964491
- Google Play, servicios en primer plano: https://support.google.com/googleplay/android-developer/answer/13392821
- Kover (cobertura de Kotlin): https://kotlin.github.io/kotlinx-kover/gradle-plugin
- Ajustes restringidos en Android: https://support.google.com/android/answer/12623953
