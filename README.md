# Manito

Controla tu Android con gestos de la mano, usando la cámara. Hecho en Kotlin con MediaPipe.

Manito sirve para cuando no puedes o no quieres tocar la pantalla: manos sucias o mojadas mientras cocinas, o el celular lejos en un soporte. Enciendes la visión desde una esfera flotante o desde el menú rápido de Android, armas los gestos con la mano abierta, y luego desplazas, tocas, vuelves atrás o subes el volumen con la mano.

**Estado:** especificación. Todavía no hay código de la app.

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

## Tecnología prevista

Kotlin · Jetpack Compose · CameraX · MediaPipe Tasks (Gesture Recognizer) · AccessibilityService · Quick Settings tile · DataStore · JUnit 5 · Kover · GitHub Actions
