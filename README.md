# Manito

[![CI](https://github.com/mparicahua/manito-app/actions/workflows/ci.yml/badge.svg)](https://github.com/mparicahua/manito-app/actions/workflows/ci.yml)

Controla tu Android con gestos de la mano, usando la cámara. Hecho en Kotlin con MediaPipe.

Manito sirve para cuando no puedes o no quieres tocar la pantalla: manos sucias o mojadas mientras cocinas, o el celular lejos en un soporte. Enciendes la visión desde una esfera flotante o desde el menú rápido de Android, armas los gestos con la mano abierta, y luego desplazas, tocas, vuelves atrás o subes el volumen con la mano.

**Estado:** fase 6 en prueba: pantallas Gestos (catálogo con interruptores) y Ajustes (mano, tiempo armado, apagado automático), y zoom con los dos índices. Fase 5 en main: volumen con tres dedos (índice, medio y anular) subiendo o bajando la mano, pulgar arriba para ir a Inicio y pulgar abajo para Volver, y el clic del cursor ya no toca la esfera. Fase 4 en main: recorrido de permisos con explicación y consentimiento de accesibilidad, como pide Google Play. Antes, fase 3: El scroll y la captura con el gesto OK ya funcionan en otras apps (probado en una Galaxy Tab S10 FE). El scroll ahora es con poses quietas (índice arriba sube, paz baja) y hay cursor con clic de gatillo (pose "te quiero"). Hay una esfera flotante que muestra si Manito te mira, si los gestos están armados y qué gesto reconoció, y un botón "Manito" en el menú rápido de Android. Guía de prueba: [docs/pruebas-fase2.md](docs/pruebas-fase2.md).

## Ideas clave

- **La cámara solo mira cuando tú la enciendes**, para cuidar la batería y evitar gestos accidentales.
- **Todo pasa en el teléfono.** Las imágenes no se guardan ni se envían; la app no pide acceso a internet.
- **Pocos gestos, bien reconocidos:** scroll, pinza para hacer clic, volver, inicio, apps recientes, volumen y pausa.

## Especificación (Spec Driven Development)

| Documento | Qué contiene |
|-----------|--------------|
| [specs/requirements.md](specs/requirements.md) | Visión, casos de uso, requisitos funcionales con criterios de aceptación, requisitos no funcionales y lo que queda fuera |
| [specs/design.md](specs/design.md) | Arquitectura en Kotlin, motor de gestos, permisos, pruebas (TDD), CI y preparación para Google Play |
| [specs/tasks.md](specs/tasks.md) | Plan por fases con tareas pequeñas y verificables, empezando por el gesto de scroll |

## Cómo funciona

### Arquitectura

Todo corre en el teléfono, en un solo proceso. La cámara solo mira cuando el usuario enciende la visión.

```mermaid
flowchart LR
    subgraph Encender["Encender / apagar"]
        S[Esfera flotante]
        Q[Botón del menú rápido]
        A[App: Inicio, Gestos, Ajustes]
    end

    subgraph Vision["Visión (servicio en primer plano)"]
        CAM[Cámara frontal<br/>CameraX]
        MP[MediaPipe<br/>21 puntos de la mano]
    end

    subgraph Motor[":gesture-engine (Kotlin puro)"]
        GE[GestureEngine]
    end

    subgraph Acciones
        ACC[Servicio de accesibilidad<br/>scroll, toque, volver]
        VOL[Volumen]
    end

    CTRL[(ManitoController<br/>estado de la app)]

    S --> CTRL
    Q --> CTRL
    A --> CTRL
    CTRL --> CAM --> MP -- "HandFrame" --> GE -- "GestureEvent" --> CTRL
    CTRL --> ACC
    CTRL --> VOL
```

### De un fotograma a un gesto

Cada fotograma pasa por los mismos pasos dentro del motor. Las imágenes nunca salen de la cámara: el motor solo ve puntos.

```mermaid
flowchart TB
    F["HandFrame<br/>puntos de la mano + tiempo"] --> SEL{"¿Hay una mano<br/>de las permitidas?"}
    SEL -- No --> RESET[Todo vuelve a inactivo]
    SEL -- Sí --> CAN["Mano canónica<br/>la izquierda se espeja"]
    CAN --> FE["Características<br/>tamaño, palma, dedos, velocidad"]
    FE --> SCR[Scroll]
    FE --> FIST[Puño]
    FE --> OK[OK]
    FE --> CUR[Cursor y clic]
    SCR --> ARB["Árbitro<br/>un gesto por fotograma"]
    FIST --> ARB
    OK --> ARB
    CUR --> ARB
    ARB --> GATE{"Compuerta de activación<br/>¿armado?"}
    GATE -- Sí --> OUT["GestureEvent<br/>Scroll, TogglePause, OkSign,<br/>CursorMoved, CursorClick"]
    GATE -- No --> DROP[Se descarta]
    FE --> GATE
```

### Pose de activación

Para que ningún movimiento casual dispare una acción, los gestos se arman con la mano abierta quieta.

```mermaid
stateDiagram-v2
    [*] --> Desarmado
    Desarmado --> Armado: mano abierta quieta 1 s
    Armado --> Armado: gesto (reinicia la ventana)
    Armado --> Desarmado: 10 s sin gestos
    Armado --> Pausa: puño 1 s
    Pausa --> Armado: puño 1 s
```

### Scroll

Por defecto el scroll es con poses quietas: **índice arriba** sube la página y el **símbolo de paz** la baja. Cada pose hace un deslizamiento largo, como el dedo (en TikTok pasa un video), y mientras la sostienes hace otro cada segundo.

```mermaid
stateDiagram-v2
    [*] --> Inactivo
    Inactivo --> Esperando: índice arriba o paz
    Esperando --> Desplazando: 0,3 s con la pose → deslizamiento largo
    Desplazando --> Desplazando: cada 1 s → otro deslizamiento
    Esperando --> Inactivo: otra postura más de 0,3 s
    Desplazando --> Inactivo: otra postura más de 0,3 s
```

El scroll moviendo la mano abierta queda como opción. El desplazamiento se mide desde donde la mano estaba quieta, así cuenta el movimiento entero aunque arranque despacio y frene al final.

```mermaid
stateDiagram-v2
    [*] --> Inactivo
    Inactivo --> Candidato: mano abierta
    Candidato --> Siguiendo: 3 fotogramas seguidos
    Siguiendo --> Siguiendo: mano quieta → el punto de partida la acompaña
    Siguiendo --> Enfriamiento: sube o baja 0,6 tamaños de mano desde el reposo,<br/>con un momento rápido y casi vertical (±35°) → Scroll
    Enfriamiento --> Siguiendo: pasaron 400 ms y la mano descansa cerca del inicio,<br/>o descansa 1,5 s en otro lugar
    Candidato --> Inactivo: se pierde la mano abierta
    Siguiendo --> Inactivo: se pierde la mano abierta
```

### Cursor y clic

Con la pose **"te quiero"** (pulgar, índice y meñique arriba) aparece un cursor que sigue la punta del índice. Para hacer clic, pegas el pulgar al costado de la mano y lo sueltas, como un gatillo: el índice no se mueve, así el clic cae donde apuntas.

```mermaid
stateDiagram-v2
    [*] --> SinCursor
    SinCursor --> Cursor: pose te quiero (3 fotogramas)
    Cursor --> Cursor: el índice se mueve → el cursor lo sigue (filtro One Euro)
    Cursor --> Gatillo: pulgar pegado → el cursor se congela
    Gatillo --> Cursor: pulgar suelto antes de 0,8 s → clic
    Gatillo --> Cursor: pulgar suelto después → nada
    Cursor --> SinCursor: deja la pose o sale del cuadro
```

Si el cursor está encima de la esfera, el gatillo no toca: el menú de la esfera se abre con el dedo.

### Volumen

Con **tres dedos** arriba (índice, medio y anular) Manito toma la altura de la mano; subirla un tercio de su tamaño sube el volumen un paso, y bajarla lo baja. No se confunde con la paz (dos dedos, scroll) ni con la mano abierta (armar).

```mermaid
stateDiagram-v2
    [*] --> Inactivo
    Inactivo --> Esperando: tres dedos
    Esperando --> Siguiendo: 0,3 s con la pose → punto de partida
    Siguiendo --> Siguiendo: sube 1/3 de mano → volumen +1
    Siguiendo --> Siguiendo: baja 1/3 de mano → volumen −1
    Siguiendo --> Inactivo: deja la pose más de 0,3 s o sale del cuadro
```

### Inicio y Volver

**Pulgar arriba** medio segundo va a la pantalla de Inicio de Android; **pulgar abajo** vuelve atrás. Cada pose navega una vez: para repetir, la sueltas y la vuelves a hacer.

### Zoom con dos manos

Con los **dos índices** arriba, separarlos acerca y juntarlos aleja, como un pellizco en el centro de la pantalla. Mientras haces zoom, el índice no hace scroll.

```mermaid
stateDiagram-v2
    [*] --> Inactivo
    Inactivo --> Esperando: dos índices arriba
    Esperando --> Siguiendo: 0,3 s → distancia de partida
    Siguiendo --> Siguiendo: distancia × 1,25 → acercar
    Siguiendo --> Siguiendo: distancia ÷ 1,25 → alejar
    Siguiendo --> Inactivo: baja un índice más de 0,3 s
```

### La esfera

La esfera flotante dice de un vistazo qué está pasando, también fuera de la app.

```mermaid
stateDiagram-v2
    [*] --> Gris: visión apagada
    Gris --> Mirando: Encender visión (esfera o menú rápido)
    Mirando --> Armada: mano abierta quieta 1 s
    Armada --> Gesto: scroll, volumen, Inicio, Volver, clic u OK reconocido
    Gesto --> Armada: después de 1 s
    Mirando --> GestoGris: gesto visto sin armar
    GestoGris --> Mirando: después de 1 s
    Armada --> Mirando: 10 s sin gestos
    Armada --> Ambar: puño 1 s
    Ambar --> Armada: puño 1 s
    Mirando --> Gris: Apagar visión · 2 min sin mano · pantalla apagada

    Mirando: Contorno turquesa con un ojo (late si ve la mano)
    Armada: Turquesa con anillo y segundos que quedan
    Gesto: Flecha o cámara sobre turquesa
    GestoGris: Icono gris con borde ámbar
    Ambar: Ámbar, en pausa
```

### Integración continua

```mermaid
flowchart LR
    P[push / pull request] --> T["Pruebas y ktlint"] --> L[Lint de Android] --> K["Cobertura del motor<br/>mínimo 80 %"] --> APK[APK de depuración] --> ART[Artefactos del run]
```

## Estructura

| Módulo | Qué es |
|--------|--------|
| `app/` | Aplicación Android (Kotlin, Jetpack Compose): pantalla de Inicio, servicio de cámara (CameraX + MediaPipe), servicio de accesibilidad con la esfera flotante, botón del menú rápido y grabador de gestos de depuración. Su lógica sin Android vive en `dev.manito.core` y se prueba en la JVM. |
| `gesture-engine/` | Motor de gestos en Kotlin puro, sin Android: recibe los puntos de la mano y decide qué gesto es. Se desarrolla con TDD. |
| `specs/` | Especificación: requisitos, diseño y plan de tareas. |

## Compilar y probar

Requisitos: JDK 17 o superior. Para la app, Android Studio (o el SDK de Android con la API 37).

```bash
./gradlew :gesture-engine:test         # pruebas del motor de gestos (no necesita Android)
./gradlew :app:testDebugUnitTest       # pruebas de la lógica de la app (coordenadas, estados de la visión)
./gradlew koverVerify koverHtmlReport  # cobertura del motor (mínimo 80 %)
./gradlew ktlintCheck                  # estilo del código del motor
./gradlew assembleDebug                # APK de depuración en app/build/outputs/apk/debug/
```

El CI corre todo esto en cada push y pull request, y deja el APK de depuración y el reporte de cobertura como artefactos descargables del run.

## Tecnología prevista

Kotlin · Jetpack Compose · CameraX · MediaPipe Tasks (Gesture Recognizer) · AccessibilityService · Quick Settings tile · DataStore · JUnit 5 · Kover · GitHub Actions
