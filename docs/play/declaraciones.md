# Declaraciones de Play Console (borrador, T8.4)

Respuestas preparadas para la sección "Contenido de la app" de Play Console. Revisadas contra la política vigente el 2026-12-28 (ver `specs/design.md` §14). Las llena Mharco en su cuenta.

## API de Accesibilidad (AccessibilityService)

- **¿Es una herramienta de accesibilidad?** No. `isAccessibilityTool="false"`: Manito está pensada para manos ocupadas o sucias, no principalmente para personas con discapacidad. Por eso usa la divulgación destacada y el consentimiento propios (pantalla de consentimiento de Accesibilidad, RF-14).
- **Motivo de uso:** funcionalidad de la app. Manito convierte cada gesto de la mano frente a la cámara en una acción fija en otras apps: deslizar (scroll), tocar donde está el cursor, zoom de dos dedos, Volver, Inicio y captura de pantalla.
- **¿Recopila datos con la API?** No. El servicio no pide eventos de contenido (`canRetrieveWindowContent="false"`, solo `typeAnnouncement`) y no lee la pantalla.
- **¿Actúa de forma autónoma?** No. Cada acción la dispara un gesto concreto del usuario, con una regla fija.
- **Video** (lo graba Mharco, T8.5): abrir la app desde cero, llegar a la pantalla de consentimiento de Accesibilidad, tocar "Ahora no" y ver que vuelve a aparecer al encender la visión, tocar "Acepto, ir a Ajustes" y activar el servicio, y luego usar el scroll con el índice arriba en Chrome.

## Servicio en primer plano de tipo cámara

- **Tipo:** `camera` (con `FOREGROUND_SERVICE_CAMERA`).
- **Caso de uso:** acceso a la cámara en segundo plano.
- **Qué hace:** mientras la visión está encendida, la cámara frontal sigue mirando la mano aunque el usuario esté en otra app, para que los gestos funcionen ahí (por ejemplo, deslizar una receta en Chrome con las manos mojadas). Lo enciende siempre el usuario, desde la app, la esfera o el botón del menú rápido, y hay una notificación con "Apagar" todo el tiempo.
- **Impacto si el sistema lo pausa o lo reinicia:** los gestos dejan de funcionar hasta que el usuario vuelva a encender la visión; no se pierde nada, porque Manito no guarda datos.
- **Video** (T8.5): el usuario enciende la visión desde la esfera o el menú rápido, aparece la notificación, cambia a Chrome y hace scroll con un gesto.

## Seguridad de los datos

- **¿La app recopila o comparte datos del usuario?** No.
- **Notas:** las imágenes de la cámara se procesan solo en el dispositivo y de forma efímera, lo que la política no cuenta como recopilación. La app no tiene permiso de internet. Los ajustes se guardan solo en el teléfono.
- **¿Los datos se cifran en tránsito?** No aplica: no se transmiten datos.
- **¿El usuario puede pedir que se borren?** No aplica: no se recopilan datos. Borrar los datos de la app o desinstalarla quita los ajustes locales.

## Otras secciones

- **Anuncios:** la app no tiene anuncios.
- **Acceso a la app:** no hace falta cuenta ni contraseña; todas las funciones están disponibles.
- **Público objetivo:** mayores de 13 años (no está dirigida a niños).
- **Clasificación de contenido:** cuestionario de IARC sin violencia, contenido sexual, apuestas ni interacción entre usuarios.
- **Permisos sensibles:** cámara (con su explicación en la app antes del diálogo) y notificaciones.
