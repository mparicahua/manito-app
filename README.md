# Manito

[![CI](https://github.com/mparicahua/manito-app/actions/workflows/ci.yml/badge.svg)](https://github.com/mparicahua/manito-app/actions/workflows/ci.yml)

Controla tu Android con gestos de la mano, usando la cámara. Hecho en Kotlin con MediaPipe.

Manito sirve para cuando no puedes o no quieres tocar la pantalla: manos sucias o mojadas mientras cocinas, o el celular lejos en un soporte. Enciendes la visión desde una esfera flotante o desde el menú rápido de Android, armas los gestos con la mano abierta, y luego desplazas, tocas, vuelves atrás o subes el volumen con la mano.

**Estado:** fase 1 en marcha. Hay proyecto base, CI y el motor de gestos ya reconoce el scroll arriba/abajo en pruebas (sin cámara todavía).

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

## Estructura

| Módulo | Qué es |
|--------|--------|
| `app/` | Aplicación Android (Kotlin, Jetpack Compose). Por ahora, la pantalla de Inicio vacía con el tema de Manito. |
| `gesture-engine/` | Motor de gestos en Kotlin puro, sin Android: recibe los puntos de la mano y decide qué gesto es. Se desarrolla con TDD. |
| `specs/` | Especificación: requisitos, diseño y plan de tareas. |

## Compilar y probar

Requisitos: JDK 17 o superior. Para la app, Android Studio (o el SDK de Android con la API 37).

```bash
./gradlew :gesture-engine:test         # pruebas del motor de gestos (no necesita Android)
./gradlew koverVerify koverHtmlReport  # cobertura del motor (mínimo 80 %)
./gradlew ktlintCheck                  # estilo del código del motor
./gradlew assembleDebug                # APK de depuración en app/build/outputs/apk/debug/
```

El CI corre todo esto en cada push y pull request, y deja el APK de depuración y el reporte de cobertura como artefactos descargables del run.

## Tecnología prevista

Kotlin · Jetpack Compose · CameraX · MediaPipe Tasks (Gesture Recognizer) · AccessibilityService · Quick Settings tile · DataStore · JUnit 5 · Kover · GitHub Actions
