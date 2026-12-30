# Manito — Plan de tareas

> Documento 3 de 3. Cómo se construye lo que piden [requirements.md](requirements.md) con el diseño de [design.md](design.md).
> Estado: borrador v0.1 (2026-12-24).

## Cómo leer este plan

- Las fases van en orden; cada una termina con algo que se puede probar.
- Cada tarea es pequeña (de una a pocas horas) y tiene una **verificación** concreta.
- **TDD:** en cada fase, las tareas de pruebas van primero. Una tarea de código "está lista" cuando su prueba pasó de rojo a verde y el CI está en verde.
- Quién verifica:
  - **[Claude]**: se puede comprobar sin el celular: código, pruebas unitarias en la JVM, CI en GitHub Actions. (El entorno de Claude puede correr las pruebas del módulo Kotlin puro; la compilación de Android la comprueba el CI.)
  - **[Mharco]**: hay que probarlo en el celular (POCO F5 Pro) o en la tablet, sobre todo todo lo que usa la cámara.
- Cada tarea cita los requisitos que cumple (RF-x, RNF-x).

---

## Fase 0 — Base del proyecto y CI

Objetivo: un proyecto que compila, con un módulo de lógica pura y el CI corriendo desde el primer commit de código.

- [x] **T0.1** Crear el proyecto Android en Kotlin: módulo `:app` (Compose, `minSdk 28` (antes 26; MediaPipe lo exige), `targetSdk` y `compileSdk` = API estable más reciente), paquete `dev.manito`, catálogo de versiones `gradle/libs.versions.toml`, `.gitignore` de Android. — Verificación: `./gradlew assembleDebug` pasa. **[Claude + CI]**, **[Mharco]** abre el proyecto en Android Studio y lo instala por USB.
- [x] **T0.2** Crear el módulo `:gesture-engine` (Kotlin/JVM puro, sin Android) con JUnit 5 y una prueba trivial. `:app` depende de él. — Verificación: `./gradlew :gesture-engine:test` pasa. **[Claude]** (RNF-11)
- [x] **T0.3** Añadir Kover a `:gesture-engine` con regla `minBound(80)` y ktlint o detekt. — Verificación: `./gradlew koverVerify` corre; una prueba borrada a propósito hace fallar el umbral. **[Claude]** (RNF-12, RNF-13)
- [x] **T0.4** Crear `.github/workflows/ci.yml`: checkout → JDK 17 → setup-gradle con caché → `test` → `lint` → `koverVerify` + `koverXmlReport` → `assembleDebug` → subir APK debug y reporte de cobertura como artefactos. En cada push y pull request. — Verificación: el workflow pasa en GitHub y el APK se puede descargar del run. **[Claude + CI]** (RNF-12)
- [ ] **T0.5** Proteger la rama `main`: exigir que el CI pase antes de fusionar. — Verificación: un PR con una prueba rota no se puede fusionar. **[Mharco]** (ajuste del repositorio en GitHub)
- [ ] **T0.6** Tema Compose oscuro con acento `#3DD9C1` y pantalla de Inicio vacía. — Verificación: se ve en el celular. **[Mharco]** *(código listo en el PR de la fase 1; falta verlo en el celular)*

## Fase 1 — Motor de gestos: scroll, pausa y pose de activación (TDD)

Objetivo: el motor reconoce scroll y pausa, y solo los deja pasar cuando está armado, a partir de puntos de la mano, probado en la JVM. No necesita cámara.

Pruebas primero:
- [x] **T1.1** Modelo de datos `HandFrame`, `Hand`, `Landmark`, `Handedness`, `CannedGesture` y constructores de prueba legibles (`hand(OPEN_PALM).at(y=…).moveTo(y=…, overMs=…)`). — **[Claude]**
- [x] **T1.2** Pruebas de `FeatureExtractor`: tamaño de la mano, centro de la palma, dedos extendidos, velocidad suavizada. Rojo → verde. — **[Claude]**
- [x] **T1.3** Pruebas de `ScrollRecognizer` (RF-4):
  - mano abierta que sube 0,7 tamaños de mano en 250 ms → un `Scroll(UP)`;
  - que baja → un `Scroll(DOWN)`;
  - movimiento de 0,3 tamaños de mano → nada;
  - diagonal a 45° → nada;
  - mano cerrada que sube → nada;
  - dos movimientos seguidos dentro del enfriamiento → un solo scroll;
  - mano que vuelve a su posición después del scroll → no hay scroll contrario;
  - la mano desaparece a mitad del gesto → nada y vuelve a `Inactivo`.
  — **[Claude]**
- [x] **T1.4** Pruebas de `FistHoldRecognizer` (RF-5): puño 1 s → `TogglePause`; puño 0,5 s → nada; puño 3 s → un solo evento. — **[Claude]**
- [x] **T1.5** Pruebas de `HandCanonicalizer` y del filtro por mano (RF-17):
  - un fotograma de mano izquierda se espeja (`x' = 1 − x`) y uno de mano derecha queda igual;
  - cada prueba de scroll, puño y pose de activación se corre **parametrizada con las dos manos** y da el mismo resultado;
  - con el ajuste Derecha, una mano izquierda no arma ni hace scroll; con Izquierda, al revés; con Ambas, las dos funcionan;
  - si la etiqueta de lateralidad cambia a mitad de un scroll, el gesto sigue con la mano con que empezó.
  — **[Claude]**
- [x] **T1.6** Pruebas de la compuerta de activación (RF-16):
  - al empezar está desarmada y un scroll perfecto no emite nada;
  - mano abierta quieta 1 s → `Armed`; mano abierta que se mueve durante ese segundo → no arma;
  - mano de canto quieta → no arma;
  - armada, un scroll pasa y reinicia la ventana;
  - 10 s sin gestos → `Disarmed`; con ventana configurada en 5 s → `Disarmed` a los 5 s;
  - la mano sale del cuadro 3 s y vuelve → sigue armada;
  - puño 1 s estando armada → pausa; puño otra vez → armada con ventana completa;
  - opción desactivada → siempre armada.
  — **[Claude]**
- [x] **T1.7** Pruebas del árbitro de `GestureEngine`: en pausa solo pasa `TogglePause`; prioridades; gestos desactivados no emiten nada; cambio de `EngineConfig` en caliente. — **[Claude]**

Código:
- [x] **T1.8** Implementar `FeatureExtractor`, `ScrollRecognizer`, `FistHoldRecognizer`, `ActivationGate`, `GestureEngine` y `EngineConfig` hasta poner todo en verde y refactorizar. — Verificación: pruebas en verde y cobertura ≥ 80 % en CI. **[Claude]** (RNF-11, RNF-13)
- [x] **T1.9** Lector de grabaciones JSON (formato de RF-12) y prueba parametrizada que recorre `test/resources/fixtures/`. Al inicio, con fixtures sintéticos. — **[Claude]** (RF-12)

## Fase 2 — Prototipo del scroll en el celular

Objetivo: probar las piezas más arriesgadas juntas, lo antes posible: cámara en segundo plano + MediaPipe + gestos inyectados. Sin esfera todavía: la visión se enciende con un botón en la app.

Pruebas primero:
- [x] **T2.1** Pruebas unitarias de `CoordinateMapper` (espejo de cámara frontal, rotaciones 0/90/180/270, zona activa). — **[Claude]**
- [x] **T2.2** Pruebas de la máquina de estados de la visión en `ManitoController` (Apagada → Encendiendo → Activa → Pausada → Apagada, errores, apagado automático) con `kotlinx-coroutines-test` y reloj virtual. — **[Claude]** (RF-3)

Código:
- [ ] **T2.3** `VisionService` (`LifecycleService`, `foregroundServiceType="camera"`, permisos `FOREGROUND_SERVICE_CAMERA`, `CAMERA`), notificación con acción "Apagar visión". Se inicia desde un botón de `MainActivity` (pantalla visible). — Verificación: con la app en segundo plano, la cámara sigue activa (indicador verde de Android) y la notificación aparece. **[Mharco]** (RF-3) *(Código listo; falta probarlo en el celular: ver [docs/pruebas-fase2.md](../docs/pruebas-fase2.md).)*
- [ ] **T2.4** `CameraSource` con CameraX `ImageAnalysis` (640×480, `RGBA_8888`, `KEEP_ONLY_LATEST`) y limitador de 15 fps. — **[Claude]** el código, **[Mharco]** verifica en el celular. *(Código listo; falta probarlo en el celular: ver [docs/pruebas-fase2.md](../docs/pruebas-fase2.md).)*
- [ ] **T2.5** `HandTracker` con MediaPipe `GestureRecognizer` en `LIVE_STREAM`, modelo `gesture_recognizer.task` en `assets/`, delegado GPU con respaldo a CPU; traduce a `HandFrame`. Registro en Logcat de fps, latencia y lateralidad. — **[Mharco]** confirma que detecta la mano, anota los fps y verifica que la mano derecha sale como `RIGHT` y la izquierda como `LEFT` (si salen al revés, se corrige en `HandTracker`). *(Código listo; falta probarlo en el celular: ver [docs/pruebas-fase2.md](../docs/pruebas-fase2.md).)*
- [ ] **T2.6** `ManitoAccessibilityService` + `GestureDispatcher.scroll()`; se registra en `ManitoController`. — Verificación: con Chrome abierto en una página larga, el scroll funciona con la mano. **[Mharco]** (RF-4) *(Código listo; falta probarlo en el celular: ver [docs/pruebas-fase2.md](../docs/pruebas-fase2.md).)*
- [ ] **T2.7** `LandmarkRecorder` (solo debug): botón "Grabar 5 s" con etiqueta que guarda JSON en la carpeta de la app. — **[Mharco]** graba al menos: 5 `armar` (mano abierta quieta), 10 `scroll_arriba`, 10 `scroll_abajo`, 5 `puño`, 5 `mano_libre`, la mitad con cada mano, (mover la mano sin intención) y los sube al repo en `gesture-engine/src/test/resources/fixtures/`. **[Claude]** ajusta umbrales con pruebas que usen esas grabaciones. (RF-12) *(Código listo; falta probarlo en el celular: ver [docs/pruebas-fase2.md](../docs/pruebas-fase2.md).)*
- [ ] **T2.8** Medición base: latencia gesto→acción, fps y batería consumida en 10 minutos de visión encendida. — **[Mharco]** anota los números; **[Claude]** los escribe en RNF-2 y RNF-3. (RNF-2, RNF-3)
- [ ] **T2.9** Comprobar en HyperOS si hay que quitar la optimización de batería o activar inicio automático para que la visión no se corte. — **[Mharco]**

**Hito: primer demo.** Scroll con la mano en Chrome, con la app en segundo plano.

## Fase 3 — Esfera, notificación y botón del menú rápido

Pruebas primero:
- [x] **T3.1** Pruebas de la lógica de la esfera sin vistas (`SphereLooksTest`, `SphereGeometryTest`, y el fin de la ventana armada en el motor): cálculo de pegado al borde, posición guardada relativa (0..1) que sobrevive a la rotación. — **[Claude]** (RF-2)
- [x] **T3.2** Pruebas de la lógica del tile (`TileLogicTest`): estado del botón según `VisionState` y permisos (activo, inactivo, no disponible). — **[Claude]** (RF-13)

Código:
- [ ] **T3.3** `VisionStarterActivity` transparente que inicia `VisionService` y se cierra. — Verificación crítica: desde Chrome, encender la visión con la esfera **no** lanza `SecurityException` en Android 14+. **[Mharco]** (design §6) — Código listo; falta probarlo en el celular o la tablet.
- [ ] **T3.4** `SphereOverlay`: ventana `TYPE_ACCESSIBILITY_OVERLAY` (antes `TYPE_APPLICATION_OVERLAY`, ver design §1), arrastrar, pegar al borde, menú (Encender/Apagar visión, Probar gestos, Abrir Manito, Ocultar esfera; Gestos y Ajustes llegan con sus pantallas en la Fase 6), colores por estado. — **[Mharco]** prueba en celular y tablet, vertical y horizontal. (RF-2) — Código listo; falta probarlo en el celular o la tablet.
- [ ] **T3.5** Apagado automático sin mano, al apagar la pantalla y si otra app toma la cámara. — **[Claude]** pruebas de estados ya cubren la lógica; **[Mharco]** prueba los casos reales. (RF-3.4–3.6) — Código listo; falta probarlo en el celular o la tablet.
- [ ] **T3.6** `ManitoTileService` en modo activo; `onClick` abre `VisionStarterActivity` con `startActivityAndCollapse()` (versión `PendingIntent` en Android 14+) o detiene el servicio; `unlockAndRun` si está bloqueado; `requestListeningState()` al cambiar el estado. — Verificación: encender y apagar desde el menú rápido con otra app abierta y con el teléfono bloqueado; el botón refleja cambios hechos desde la esfera. **[Mharco]** (RF-13) — Código listo; falta probarlo en el celular o la tablet.
- [ ] **T3.7** Ofrecer añadir el botón al menú rápido con `requestAddTileService()` (Android 13+) tras el primer encendido exitoso. — **[Mharco]** (RF-13.7) — Código listo; falta probarlo en el celular o la tablet.

## Fase 4 — Permisos, consentimiento e Inicio

Pruebas primero:
- [x] **T4.1** (`PermissionsTest`, `RestrictedSettingsTest`) Pruebas del modelo de estado de permisos y de la decisión de consentimiento guardada (aceptó / "Ahora no" / volver a mostrar). — **[Claude]** (RF-1, RF-14)

Código:
- [ ] **T4.2** Pantalla de Inicio con estado de visión, botón "Mostrar esfera" y lista de permisos (sin "Mostrar sobre otras apps", que ya no se usa) que se actualiza al volver de Ajustes. — **[Mharco]** (RF-1) — Código listo; falta probarlo en la tablet.
- [ ] **T4.3** Pantalla previa a la cámara (las imágenes no salen del teléfono) y diálogo de cámara; luego notificaciones (Android 13+). — **[Mharco]** (RF-14.5) — Código listo; falta probarlo en la tablet.
- [ ] **T4.4** Pantalla de consentimiento de Accesibilidad dedicada, con "Acepto, ir a Ajustes" y "Ahora no"; sin aceptar no se abre Ajustes. — **[Mharco]** prueba ambos caminos. (RF-14, RNF-14) — Código listo; falta probarlo en la tablet.
- [ ] **T4.5** Detección de "ajustes restringidos" y pantalla con los pasos para permitirlos. — **[Mharco]** prueba instalando el APK del CI desde un archivo. (RF-1.6) — Código listo; falta probarlo en la tablet.

**Hito: MVP.** Instalar, dar permisos con explicación, encender con esfera o menú rápido, armar con la mano abierta, scroll y pausa.

## Fase 5 — Cursor y clic, navegación, volumen (TDD)

Orden de prioridad acordado: primero la pinza (clic), luego la navegación, luego el volumen.

Pruebas primero:
- [x] **T5.1** (adelantado el 2026-12-25 como `CursorRecognizer` con la pose "te quiero", `CursorTest`) Pruebas de `PointerRecognizer` y del filtro One Euro: el cursor sigue al índice; temblor pequeño se filtra; la zona activa llega a los bordes. — **[Claude]** (RF-7)
- [x] **T5.2** (hecho como clic de gatillo con el pulgar en vez de la pinza; el toque sobre la esfera se descarta desde el 2026-12-25) Pruebas de `PinchRecognizer`: cerrar y abrir en < 600 ms → `Tap` en la posición congelada; histéresis 0,25/0,40; pinza larga → nada; toque sobre la esfera → descartado. — **[Claude]** (RF-7)

Código:
- [x] **T5.3** Implementar `PointerRecognizer` y `PinchRecognizer`. (Hecho como `CursorRecognizer`.) — **[Claude]**
- [ ] **T5.4** `CursorOverlay` (no recibe toques) y `GestureDispatcher.tap()`. — **[Mharco]** pulsa botones en una app real. (RF-7) — Código listo (`CursorOverlay`, `GestureDispatcher.tap()`); falta probarlo en la tablet.
- [x] **T5.5** (hecho el 2026-12-26 con el pulgar: arriba = Inicio, abajo = Volver; `NavigationRecognizer`, `NavigationTest`. Recientes sigue sin pose) Pruebas de navegación (RF-15, RF-17): mano derecha hacia la izquierda → `NavBack`, hacia la derecha → `NavRecents`; mano izquierda espejada: hacia la derecha → `NavBack`, hacia la izquierda → `NavRecents`; con "según la pantalla", izquierda → `NavBack` con las dos manos; deslizamiento vertical → solo `Scroll`; 🤟 1 s → `NavHome`; enfriamiento de 800 ms tras una navegación; sin Accesibilidad no se emiten. — **[Claude]**
- [ ] **T5.6** (Inicio y Volver con `performGlobalAction` listos el 2026-12-26; falta probarlos en la tablet y Recientes) Ampliar el reconocedor de deslizamiento a horizontal, `HomePoseRecognizer`, y `GestureDispatcher` con `performGlobalAction`. — **[Claude]** código, **[Mharco]** prueba Volver, Inicio y Recientes. (RF-15)
- [ ] **T5.7** (hecho el 2026-12-25 con tres dedos en vez del pulgar: `VolumeRecognizer`, `VolumeTest`; falta probarlo en la tablet) Pruebas de `ThumbRecognizer`: pulgar arriba 500 ms → un paso; sostenido 2 s → 4 pasos; pulgar abajo igual. Luego implementarlo y `VolumeController` con `AudioManager`. — **[Claude]** pruebas, **[Mharco]** en el celular. (RF-6)
- [ ] **T5.8** Grabar fixtures de índice, pinza, deslizamientos laterales, 🤟 y pulgar, y añadirlos a las pruebas. — **[Mharco]** graba, **[Claude]** integra.
- [ ] **T5.9** Esfera: anillo de tiempo armado y vibración al armar (RF-16.2, RF-16.5). — **[Mharco]**

## Fase 6 — Pantallas Gestos y Ajustes, zoom

- [x] **T6.1** (`SettingsTest`, `ManitoControllerTest`: ajustes con `SharedPreferences` y `SettingsCodec` en vez de DataStore) Pruebas de `SettingsRepository` (valores por defecto, guardar, leer, migración) y del cambio de `EngineConfig` sin reiniciar la cámara. — **[Claude]** (RF-10)
- [ ] **T6.2** (código listo el 2026-12-26: apagado automático, mano para los gestos y "Los gestos funcionan por" 5, 10, 30 s o siempre; el sentido de los gestos laterales ya no aplica; falta probarlo en la tablet) Pantalla Ajustes con DataStore, incluidos "Pedir pose de activación" y la duración de la ventana (5–30 s), "Mano para los gestos" y el sentido de los gestos laterales. — **[Mharco]** prueba con las dos manos. (RF-10, RF-16, RF-17)
- [ ] **T6.3** (código listo el 2026-12-26: catálogo con filtros, interruptores y botón Probar gestos, `GestureCatalogTest`; falta probarlo en la tablet) Pantalla Gestos con interruptores y modo "Probar" (muestra el gesto reconocido y los puntos de la mano, sin ejecutar acciones). — **[Mharco]** (RF-9)
- [ ] **T6.4** (código listo el 2026-12-26 con los dos índices arriba en vez de las manos abiertas: `ZoomRecognizer`, `ZoomTest`; falta probarlo en Google Maps o la galería) Pruebas y luego `ZoomRecognizer` con dos manos; `GestureDispatcher.zoom()`; `numHands = 2` solo si el zoom está activo. — **[Claude]** pruebas, **[Mharco]** en Google Maps o la galería. (RF-8)
- [ ] **T6.9** (código listo el 2026-12-28, `SettingsTest`) Ajustes de sensibilidad (baja, media, alta), vibración al reconocer un gesto y tamaño de la esfera (chica, normal, grande). — **[Mharco]** prueba en el celular. (RF-10)
- [ ] **T6.10** (código listo el 2026-12-28, diseño 17, `ActionMapTest` y `ManitoControllerTest`) Qué hace cada gesto: pulgar arriba, pulgar abajo y OK eligen entre Inicio, Volver, Apps recientes, Captura, Notificaciones, Bloquear pantalla o Nada; índice y paz eligen subir, bajar o nada (así también se invierte el scroll). El puño siempre pausa. — **[Mharco]** prueba en el celular.
- [ ] **T6.11** (código listo el 2026-12-28, diseño 16, `CalibrationTest`, `ManitoControllerTest`, `SettingsTest`) Calibrar los gestos con tu mano: en Ajustes, "Tus gestos". Cada pose tiene su versión de fábrica y, encima, la tuya, grabada 2 s; Restablecer vuelve a la de fábrica. Sin nombres ni perfiles. — **[Mharco]** calibra el puño y el pulgar en el celular y prueba que no se confundan.
- [ ] **T6.5** (Opcional) Gesto victoria para apagar la visión, desactivado por defecto. — (RF-11)
- [ ] **T6.6** (código listo el 2026-12-28, diseño 11c aprobado por Mharco) Puño y pulgar sin confundirse: la punta del pulgar tiene que sobresalir unos 0,2 tamaños de mano de los nudillos para ser pulgar arriba o abajo; recogida a la altura de los nudillos es puño; en medio es `Posture.UNSURE` (no pausa ni navega, esfera ámbar). Pulgar 0,6 s para navegar y 1 s sin pausar tras navegar (y al revés). `NavigationTest`. — **[Mharco]** prueba en la tablet.
- [ ] **T6.7** (código listo el 2026-12-28, diseño 11b aprobado) Probar gestos nueva: visor con la acción y un anillo, las tres poses más vistas en el último segundo con aviso de duda (`PracticeMonitor`, `PracticeMonitorTest`), zona de prueba con clic, scroll y zoom, y fila de poses probadas. — **[Mharco]** prueba.
- [ ] **T6.8** (código listo el 2026-12-28) Grabador de gestos (T2.7) en un modo desarrollador escondido: siete toques en la línea de abajo de Ajustes (`DeveloperUnlock`). Guarda en Descargas/Manito y se puede compartir; mientras graba, los gestos no actúan. — **[Mharco]** graba puño y pulgar para ajustar umbrales.

## Fase 7 — Pulido para el portafolio

> Cambiado el 2026-12-26 a pedido de Mharco: el pulido para el portafolio va antes de la publicación en Google Play (antes eran las fases 8 y 7).

- [ ] **T7.1** (2026-12-30: prueba de precisión dentro de Probar gestos, diseño 18, `AccuracyLogTest`; exporta reporte y puntos a Descargas/Manito) Protocolo de precisión (RNF-4): 5 minutos moviendo la mano sin intención (contar acciones accidentales) y 20 intentos de cada gesto (contar aciertos). Repetir con poca luz y a 1 m. — **[Mharco]** mide, **[Claude]** ajusta umbrales con nuevas grabaciones.
- [ ] **T7.2** (README e imagen de los estados de la esfera listos el 2026-12-28; faltan las capturas) README con diagramas (como en Nido), capturas de las pantallas, arquitectura resumida, insignias de CI y cobertura. — **[Claude]** redacta, **[Mharco]** toma las capturas.
- [ ] **T7.3** (2026-12-30: el flujo `release.yml` adjunta el APK al publicar una versión; beta v1.0.0-beta como borrador) Versión 1.0: etiqueta en git y APK en GitHub Releases. — **[Mharco]**

> El video demo para el portafolio queda para después (Mharco, 2026-12-27: "el video demo todavía no"). No es parte de esta fase.

## Fase 8 — Preparación para Google Play

Publicar queda fuera de este plan; esta fase deja todo listo para hacerlo.

- [x] **T8.1** (2026-12-28: sin cambios que afecten a Manito; design §14 actualizado) Revisar de nuevo la política vigente de Google Play sobre la API de Accesibilidad y servicios en primer plano, y actualizar design §14 si cambió. — **[Claude]**
- [ ] **T8.2** (borrador listo el 2026-12-28 en `docs/privacidad.md`; falta el correo de contacto y activar Pages) Escribir la política de privacidad (español e inglés) en `docs/privacidad.md` y publicarla en GitHub Pages. — **[Claude]** redacta, **[Mharco]** la revisa y activa Pages. (RNF-14)
- [x] **T8.3** (2026-12-28: `verificarSinInternet` en el CI y `tools:node="remove"` para INTERNET y ACCESS_NETWORK_STATE) Verificar el manifiesto: sin `INTERNET`, `foregroundServiceType="camera"` con `FOREGROUND_SERVICE_CAMERA`, `isAccessibilityTool="false"`, descripción del servicio de accesibilidad en español. Añadir una prueba que falle si aparece `INTERNET` en el manifiesto final. — **[Claude + CI]** (RNF-1, RNF-14)
- [ ] **T8.4** (borradores listos el 2026-12-28 en `docs/play/`; los llena Mharco en Play Console) Borradores de las declaraciones de Play Console: Accesibilidad (motivo: funcionalidad; datos: ninguno), servicio en primer plano de cámara (función, impacto si se pausa o reinicia, caso de uso) y Seguridad de los datos. — **[Claude]** en `docs/play/`. (RNF-14)
- [ ] **T8.5** Grabar los videos de demostración: (a) abrir la app, llegar al consentimiento, aceptar y no aceptar, volver a verlo, y usar el scroll; (b) el usuario encendiendo la cámara. — **[Mharco]**
- [ ] **T8.6** (2026-12-28: R8 y reglas de MediaPipe listos, el CI compila el AAB sin firmar y mide el tamaño; falta la llave de publicación, que crea Mharco, y probar el APK de release) Firma de release, `assembleRelease` con minificación (R8) y reglas para MediaPipe; tamaño del APK medido en CI. — **[Claude + CI]**, **[Mharco]** prueba el APK de release.

---

## Orden sugerido para empezar

1. Fase 0 completa (proyecto + CI).
2. Fase 1 (motor de scroll con TDD): se puede avanzar sin el celular.
3. Fase 2 lo antes posible: es la que confirma que la idea funciona en el POCO.

## Definición de "terminado" para cualquier tarea de código

- Existe una prueba que fallaba antes del cambio y ahora pasa (si la tarea tiene lógica).
- CI en verde: pruebas, Lint, Kover y compilación.
- Si la tarea dice **[Mharco]**, él confirmó el resultado en el dispositivo.
- Si el comportamiento cambió, la especificación (requirements o design) se actualizó en el mismo pull request.
