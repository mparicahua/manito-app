# Manito — Requisitos

> Documento 1 de 3 de la especificación (Spec Driven Development).
> Orden de lectura: **requirements.md** → [design.md](design.md) → [tasks.md](tasks.md).
> Estado: borrador v0.1 (2026-12-24). Cualquier cambio de alcance se hace primero aquí.

## 1. Visión

Manito es una app Android que permite controlar el celular o la tablet **con gestos de la mano, sin tocar la pantalla**, usando la cámara frontal. Está pensada para momentos en que tocar el dispositivo es incómodo: manos sucias o mojadas (cocinar, lavar platos), o el dispositivo está lejos (apoyado en la mesa o en un soporte).

Principios:

1. **La cámara solo mira cuando el usuario lo pide.** La visión se enciende y se apaga a mano, desde una esfera flotante. Así se ahorra batería y se evitan gestos accidentales.
2. **Todo ocurre en el dispositivo.** Ninguna imagen sale del teléfono ni se guarda.
3. **Pocos gestos, bien reconocidos.** Es mejor un scroll que nunca falla que diez gestos que fallan a veces.

## 2. Usuarios y casos de uso

**Usuario principal:** una persona que usa su propio celular o tablet Android y quiere seguir una receta, un video o un documento sin tocar la pantalla.

| ID | Caso de uso | Ejemplo |
|----|-------------|---------|
| CU-1 | Leer o seguir contenido con las manos ocupadas | Bajar por una receta en el navegador mientras amasa |
| CU-2 | Controlar a distancia | Subir el volumen de un video con la tablet en la mesa |
| CU-3 | Señalar y tocar algo sin tocar la pantalla | Pulsar "Siguiente paso" en una app de recetas |
| CU-4 | Pausar el control un momento | Mover las manos libremente sin que la app reaccione |

## 3. Glosario

- **Visión:** estado en el que la cámara frontal está encendida y la app analiza la mano.
- **Esfera:** botón flotante, siempre visible sobre otras apps, que abre el menú de Manito.
- **Gesto:** postura o movimiento de la mano que la app traduce en una acción.
- **Acción:** lo que ocurre en el sistema (scroll, clic, zoom, volumen).
- **Pausa:** la visión sigue encendida, pero no se ejecutan acciones.

## 4. Requisitos funcionales

Formato: historia de usuario + criterios de aceptación en **EARS** (*Cuando… el sistema debe…*). Cada requisito tiene prioridad: **MVP** (necesario para la primera versión útil), **v1** o **Después**.

### RF-1 Permisos y puesta en marcha — MVP

*Como usuario, quiero que la app me guíe para dar los permisos necesarios, para entender por qué los pide.*

1. Cuando el usuario abra la app por primera vez, el sistema debe mostrar el recorrido de permisos y luego la pantalla de Inicio con el estado de los permisos: Cámara, Notificaciones (Android 13 o superior) y Accesibilidad. (Desde la Fase 3 la esfera vive en el servicio de accesibilidad y ya no hace falta "Mostrar sobre otras apps".)
2. Cuando el usuario toque un permiso pendiente, el sistema debe explicar en una frase para qué se usa y luego abrir el diálogo o la pantalla de Ajustes de Android correspondiente.
3. Cuando el usuario vuelva a la app desde Ajustes, el sistema debe actualizar el estado de cada permiso sin reiniciar la app.
4. Mientras falte la Accesibilidad, la esfera no puede aparecer, y la tarjeta de la esfera en Inicio lo dice.
5. Mientras falte el permiso de Accesibilidad, el sistema debe permitir encender la visión pero solo con los gestos que no lo necesitan (volumen), e indicarlo en Inicio.
6. Si el sistema detecta que Android bloquea la activación de Accesibilidad por "ajustes restringidos" (app instalada desde un APK en Android 13+), entonces debe mostrar los pasos para permitirlos.

### RF-2 Esfera flotante — MVP

*Como usuario, quiero un botón flotante sobre cualquier app, para encender o apagar la visión sin salir de lo que estoy haciendo.*

1. Cuando el usuario toque "Mostrar esfera" en Inicio, el sistema debe mostrar la esfera sobre las demás apps.
2. Mientras la esfera esté visible, el usuario debe poder arrastrarla, y el sistema debe pegarla al borde más cercano al soltarla y recordar su posición.
3. Cuando el usuario toque la esfera, el sistema debe abrir un menú con: **Encender visión** (o **Apagar visión**), **Gestos**, **Ajustes** y **Ocultar esfera**.
4. El sistema debe mostrar el estado en la esfera: en reposo (gris), visión encendida y desarmada (contorno turquesa `#3DD9C1`), armada (turquesa con anillo de tiempo restante, RF-16), mano detectada (pulso), en pausa (ámbar).
5. Cuando el usuario elija "Ocultar esfera", el sistema debe quitarla y, si la visión estaba encendida, apagarla.
6. Cuando el sistema reconozca un gesto, la esfera debe mostrar su icono durante 1 s (flecha del scroll, cámara del OK); si lo vio pero no actuó porque estaba desarmada o en pausa, debe mostrarlo distinto, para que el usuario sepa que lo entendió pero tiene que armar. (Añadido el 2026-12-25: fuera de la app no había forma de saber si Manito estaba armado o qué gesto vio.)

### RF-3 Encender y apagar la visión — MVP

*Como usuario, quiero que la cámara solo funcione cuando yo lo decida.*

1. Cuando el usuario elija "Encender visión", el sistema debe encender la cámara frontal y empezar a analizar en menos de 1,5 s.
2. Mientras la visión esté encendida, el sistema debe mostrar una notificación persistente con la acción "Apagar visión".
3. Cuando el usuario elija "Apagar visión" en la esfera o en la notificación, el sistema debe liberar la cámara en menos de 1 s.
4. Si no se detecta ninguna mano durante el tiempo configurado (por defecto 2 minutos), entonces el sistema debe apagar la visión y avisar con un cambio en la esfera.
5. Si otra app toma la cámara o la cámara falla, entonces el sistema debe apagar la visión y mostrar un aviso breve.
6. Cuando la pantalla se apague, el sistema debe apagar la visión.

### RF-4 Gesto scroll arriba / abajo — MVP (primer gesto)

*Como usuario, quiero desplazar el contenido de la app que estoy usando con la mano.*

**Cambio del 2026-12-25 (pedido de Mharco tras probar en la tablet):** el scroll por movimiento lo entendía mal, así que el scroll por defecto pasa a ser con **poses quietas**:

- **Índice arriba** sostenido: la página sube (se ve lo de arriba). **Símbolo de paz** (índice y medio) sostenido: la página baja.
- El primer deslizamiento llega a los 0,3 s con la pose y luego uno por segundo mientras se sostiene. Cada uno es largo y con impulso, como un dedo (55 % del alto en 0,3 s): en Chrome avanza suave y en TikTok o apps parecidas pasa un video entero, uno por segundo. (Antes eran pasos cortos cada 0,35 s: en Chrome se veían como saltitos y TikTok rebotaba el video a su sitio.)
- Como todos los gestos, solo actúa armado y no en pausa. Cada paso reinicia la ventana de activación, así que sostener la pose no desarma.
- No se usa la mano derecha contra la izquierda para el sentido: la cámara a veces confunde cuál es cuál.
- **Decisión pendiente:** el índice arriba estaba pensado para mover el cursor (RF-7). Antes de la Fase 5 hay que elegir otro gesto para el cursor o para el scroll.

El scroll por movimiento de la mano abierta queda como opción (`ScrollMode.SWIPE`), con las reglas de abajo:

1. Mientras la visión esté encendida y no en pausa, cuando el usuario mueva la **mano abierta** verticalmente más que el umbral configurado, el sistema debe ejecutar un desplazamiento en esa dirección sobre la app en primer plano.
2. La dirección por defecto debe ser "natural": mano hacia arriba = el contenido sube (como arrastrar con el dedo). En Ajustes se debe poder invertir.
3. Cuando el movimiento termine, el sistema no debe ejecutar otro scroll hasta que pase el tiempo de enfriamiento (por defecto 400 ms) **y** la mano vuelva a la zona neutra (cerca de donde empezó el movimiento), para que la mano que regresa no haga un scroll en sentido contrario.
4. Si la mano se mueve en diagonal, el sistema solo debe ejecutar el scroll cuando el componente vertical domine (ángulo dentro de ±35° de la vertical).
5. El sistema debe ejecutar el scroll en menos de 300 ms desde que termina el movimiento (percentil 95).

### RF-5 Pausar y reanudar — MVP

*Como usuario, quiero cerrar el puño para que la app deje de reaccionar sin apagar la cámara.*

1. Cuando el usuario mantenga la **mano cerrada (puño)** durante 1 s, el sistema debe alternar entre pausa y activo.
2. Mientras esté en pausa, el sistema no debe ejecutar ninguna acción salvo reanudar, y la esfera debe verse en ámbar.

### RF-6 Volumen — v1

*Como usuario, quiero subir o bajar el volumen con la mano.*

> Decidido el 2026-12-25 con Mharco: en vez del pulgar, **tres dedos** levantados (índice, medio y anular) y mover la mano. La mano abierta ya es la pose de activación y la paz (dos dedos) es el scroll hacia abajo.

1. Con los gestos armados y la pose de **tres dedos** sostenida 300 ms, el sistema debe tomar la altura de la mano como punto de partida.
2. Cada vez que la mano suba un tercio de su tamaño desde el punto de partida, el sistema debe subir el volumen multimedia un paso; cada vez que baje, bajarlo un paso. El punto de partida avanza con cada paso.
3. Cuando cambie el volumen, el sistema debe mostrar el indicador de volumen de Android.
4. Los tres dedos no deben hacer scroll ni armar los gestos, aunque MediaPipe los lea como paz o como mano abierta.
5. Cada paso de volumen reinicia la ventana de activación (RF-16).

### RF-7 Cursor y clic (gatillo) — v1, adelantado el 2026-12-25

*Como usuario, quiero apuntar con la mano para mover un cursor y hacer clic donde apunto.*

> Decidido el 2026-12-25 con Mharco: el índice solo ya es el scroll hacia arriba (RF-4), así que el cursor usa la pose **"te quiero"** de lengua de señas, y el clic es un **gatillo** con el pulgar en vez de la pinza, que se confundía con el gesto OK de la captura.

1. Cuando el usuario haga la pose **"te quiero"** (pulgar, índice y meñique extendidos; medio y anular doblados), el sistema debe mostrar un cursor que siga la punta del índice, suavizado para evitar temblores (filtro One Euro). La zona central de la imagen (15 %–85 %) se estira a toda la pantalla.
2. Cuando el usuario pegue el pulgar al costado de la mano y lo suelte en menos de 800 ms, el sistema debe ejecutar un toque donde estaba el cursor al pegarlo. Mientras el pulgar está pegado el cursor queda quieto, así el clic cae donde apunta.
3. El cursor no debe recibir toques ni tapar la interacción con la app de debajo.
4. Cuando el usuario deje la pose, el cursor debe desaparecer.
5. Como los demás gestos, solo actúa armado y no en pausa; mover el cursor reinicia la ventana de activación.
6. Si el cursor está sobre la esfera (o a menos de 12 dp de ella), el sistema no debe ejecutar el toque, y el registro lo explica. El menú de la esfera se abre con el dedo.

### RF-8 Zoom — v1 (Fase 6)

*Como usuario, quiero acercar o alejar con las dos manos.*

> Decidido el 2026-12-25 con Mharco: con los **dos índices arriba**, no con las manos abiertas, que son la pose de activación.

1. Con los gestos armados y los dos índices arriba 300 ms, cuando el usuario los separe, el sistema debe hacer un pellizco para acercar en el centro de la pantalla; cuando los junte, uno para alejar. Un paso cada vez que la distancia entre las puntas crece o se achica 1,25 veces.
2. Mientras se hace el zoom, el índice de una mano no debe hacer scroll.
3. El zoom usa las dos manos aunque el ajuste "Mano para los gestos" diga una sola. Solo con el zoom activado la cámara busca dos manos.

### RF-9 Pantalla de gestos — v1

1. El sistema debe listar cada gesto con su ilustración, la acción que ejecuta y un interruptor para activarlo o desactivarlo.
2. Cuando el usuario desactive un gesto, el motor no debe reconocerlo.
3. La pantalla debe tener un modo "Probar" que muestre en vivo qué gesto se está reconociendo, sin ejecutar acciones.

### RF-10 Ajustes — v1

1. El sistema debe permitir configurar: sensibilidad (baja, media, alta), mano para los gestos (RF-17), dirección del scroll, apagado automático (1, 2, 5 minutos o nunca), tamaño de la esfera y vibración al reconocer un gesto. (Fase 6, 2026-12-26: hechos la mano, el apagado automático en 2, 5, 10 min o nunca, y cuánto duran armados en 5, 10, 30 s o siempre. 2026-12-28: hechos también la sensibilidad, el tamaño de la esfera y la vibración. La dirección del scroll queda para la elección de acción por gesto.)
2. Cuando el usuario cambie un ajuste, el sistema debe aplicarlo sin reiniciar la visión.
3. El sistema debe guardar los ajustes entre reinicios.

### RF-11 Gesto para apagar la visión — Después

1. Cuando el usuario mantenga el gesto **victoria (✌️)** durante 1,5 s, el sistema debe apagar la visión. Desactivado por defecto hasta medir falsos positivos.

### RF-15 Gestos de navegación: Volver, Inicio y Apps recientes — v1

*Como usuario, quiero volver atrás, ir a la pantalla de inicio o ver las apps recientes sin tocar el celular.*

> Decidido el 2026-12-26 con Mharco: el **pulgar arriba** va a Inicio y el **pulgar abajo** vuelve atrás (MediaPipe ya reconoce las dos poses). Recientes todavía no tiene pose.

1. Con los gestos armados, cuando el usuario mantenga el **pulgar abajo** 500 ms, el sistema debe ejecutar **Volver**.
2. (Pendiente) **Apps recientes**: sin pose por ahora.
3. Con los gestos armados, cuando el usuario mantenga el **pulgar arriba** 500 ms, el sistema debe ir a **Inicio**.
3a. Cada pose navega una sola vez; para repetir hay que soltarla. El puño (pausa) no navega, y el pulgar no pausa.
3b. En Probar gestos se reconoce y se cuenta en el registro, pero no sale de la pantalla.
4. Estas tres acciones necesitan el permiso de Accesibilidad; sin él, el motor no debe reconocerlas.
5. Después de una acción de navegación, el sistema no debe ejecutar otra durante el enfriamiento (por defecto 800 ms), porque cambiar de pantalla mueve la mano sin querer.
6. La asignación de poses es inicial y se revisa con las pruebas en el celular; la pantalla Gestos debe mostrar qué pose hace qué.

### RF-16 Pose de activación (armar los gestos) — v1, modelada en el motor desde la Fase 1

*Como usuario, quiero tener que "armar" los gestos con una pose antes de que funcionen, para que ningún movimiento casual dispare una acción.*

1. Mientras la opción "Pedir pose de activación" esté encendida (por defecto sí), el sistema debe empezar cada sesión de visión **desarmado**: reconoce la mano, pero no ejecuta acciones.
2. Cuando el usuario mantenga la **mano abierta quieta**, con la palma hacia la cámara, durante 1 s, el sistema debe pasar a **armado** y dar una señal (anillo en la esfera y vibración si está activada).
3. Mientras esté armado, el sistema debe ejecutar los gestos normalmente.
4. Cuando pase la ventana de activación sin ningún gesto reconocido (por defecto 10 s, configurable entre 5 y 30 s), el sistema debe volver a desarmado. Cada gesto ejecutado reinicia la ventana.
5. La esfera debe mostrar el tiempo que queda armado (anillo que se vacía).
6. Cuando el usuario cierre el puño 1 s estando armado, el sistema debe pasar a pausa (RF-5); reanudar deja el sistema armado con la ventana completa.
7. Si la mano sale del cuadro, el sistema debe seguir armado hasta que se acabe la ventana.
8. Con la opción apagada, el sistema debe comportarse como siempre armado.

### RF-17 Mano izquierda, derecha o ambas — v1, modelada en el motor desde la Fase 1

*Como usuario zurdo, o con una mano ocupada, quiero que los gestos funcionen igual de bien con cualquier mano.*

1. En Ajustes, el sistema debe ofrecer "Mano para los gestos": **Derecha**, **Izquierda** o **Ambas** (por defecto: Ambas).
2. El sistema debe usar la lateralidad que informa MediaPipe para saber qué mano ve.
3. Mientras el ajuste sea Derecha o Izquierda, el sistema debe ignorar la otra mano (no arma, no ejecuta gestos).
4. Los gestos simétricos (scroll, pinza, puño, pose de activación, 🤟, pulgar, puntero) deben funcionar igual con las dos manos, con los mismos umbrales.
5. Los gestos laterales (RF-15) se **espejan** con la mano izquierda: el movimiento hacia afuera de la mano hace la misma acción con las dos (mano derecha hacia la derecha o mano izquierda hacia la izquierda = Apps recientes; hacia adentro = Volver). En Ajustes se debe poder cambiar a "según la pantalla" (izquierda siempre es Volver).
6. Si la confianza de lateralidad que da MediaPipe es baja, el sistema debe conservar la última mano reconocida durante el gesto en curso, para no cambiar de sentido a mitad de un movimiento.

### RF-18 Gesto OK → captura de pantalla — prueba (añadido 2026-12-25)

*Como usuario, quiero hacer el gesto OK (pulgar con índice) para tomar una captura, y así probar que Manito puede actuar sobre el sistema.*

1. Cuando el usuario mantenga el **gesto OK** (punta del pulgar tocando la punta del índice, los otros tres dedos extendidos) durante 0,5 s estando armado, el sistema debe tomar una captura de pantalla con la acción global de accesibilidad.
2. El gesto OK no debe confundirse con el puño (RF-5) ni con la pinza para hacer clic (RF-7), en la que los otros dedos van recogidos.
3. Como los demás gestos, se puede desactivar (RF-9) y no actúa desarmado ni en pausa.

### RF-12 Herramienta de grabación de gestos (solo en compilación de depuración) — MVP

*Como desarrollador, quiero grabar secuencias reales de puntos de la mano para usarlas como pruebas del motor de gestos.*

1. En la compilación de depuración, el sistema debe permitir grabar los puntos de la mano (no las imágenes) durante unos segundos y exportarlos como archivo JSON con una etiqueta (por ejemplo `scroll_arriba_01.json`).
2. Estos archivos deben poder copiarse al módulo de pruebas del motor de gestos.

### RF-13 Botón en el menú rápido de Android (Quick Settings tile) — v1

*Como usuario, quiero bajar el menú rápido (donde están Wi-Fi y Bluetooth) y tocar "Manito" para encender o apagar la visión, sin buscar la esfera.*

1. El sistema debe ofrecer un botón "Manito" que el usuario puede añadir al menú rápido de Android.
2. Cuando la visión esté apagada y el usuario toque el botón, el sistema debe encender la visión y cerrar el menú rápido.
3. Cuando la visión esté encendida y el usuario toque el botón, el sistema debe apagarla.
4. El botón debe mostrarse activo mientras la visión esté encendida e inactivo mientras esté apagada, también cuando el cambio venga de la esfera, la notificación o el apagado automático.
5. Mientras falte el permiso de Cámara, el botón debe mostrarse como no disponible. (Cambio del 2026-12-25: la esfera ya no usa el permiso de Mostrar sobre otras apps, ver design §1.)
6. Si el teléfono está bloqueado, el sistema debe pedir desbloquearlo antes de encender la cámara.
7. En Android 13 o superior, la pantalla de Inicio debe ofrecer añadir el botón al menú rápido con el diálogo del sistema; en versiones anteriores debe explicar cómo añadirlo a mano.
8. El botón funciona aunque la esfera esté oculta; son dos formas de hacer lo mismo.

### RF-14 Explicación y consentimiento antes de Accesibilidad — MVP

*Como usuario, quiero entender qué hace Manito con el permiso de Accesibilidad antes de darlo.*

1. Antes de abrir los Ajustes de Accesibilidad, el sistema debe mostrar una pantalla propia, dedicada solo a este permiso, que diga: qué permite (simular toques y desplazamientos en otras apps), qué **no** hace (no lee el contenido de la pantalla, no guarda ni envía datos) y para qué se usa (ejecutar los gestos que el usuario hace frente a la cámara).
2. La pantalla debe tener un botón explícito para aceptar ("Acepto, ir a Ajustes") y otro para no aceptar. Sin aceptar, el sistema no debe abrir los Ajustes de Accesibilidad.
3. Si el usuario no acepta, el sistema debe seguir funcionando con los gestos que no necesitan Accesibilidad y debe volver a mostrar esta pantalla la próxima vez que intente activar un gesto que la necesite.
4. Esta explicación no debe ir mezclada con la de otros permisos.
5. Antes de pedir el permiso de Cámara, el sistema debe explicar que las imágenes se analizan en el teléfono y no se guardan ni se envían.

## 5. Requisitos no funcionales

| ID | Tema | Requisito |
|----|------|-----------|
| RNF-1 | Privacidad | Ningún fotograma se guarda ni sale del dispositivo. La app **no declara el permiso `INTERNET`**; el modelo de MediaPipe va incluido en la app. |
| RNF-2 | Batería | La cámara solo está activa con la visión encendida. El análisis usa resolución baja (objetivo 640×480) y como máximo 15–20 análisis por segundo. Se mide el consumo en la Fase 2 y se fija un objetivo en este documento con ese dato. |
| RNF-3 | Rendimiento | Latencia gesto→acción ≤ 300 ms (p95) en el celular de pruebas. La interfaz de la app que está debajo no debe perder fluidez. |
| RNF-4 | Precisión | Con la mano moviéndose libremente frente a la cámara sin intención de controlar, como máximo 1 acción accidental cada 5 minutos. Al menos 9 de cada 10 intentos de scroll deben reconocerse. Se mide con el protocolo de [tasks.md](tasks.md). |
| RNF-5 | Distancia e iluminación | Funcionar con la mano entre 0,3 m y 1,2 m de la cámara, con luz de interior normal. |
| RNF-6 | Compatibilidad | Android 9 (API 28) como mínimo, porque MediaPipe Tasks lo exige; compilar contra la API estable más reciente. Probado en un celular y en una tablet, en vertical y horizontal. |
| RNF-7 | Transparencia | Mientras la cámara esté encendida, debe haber una notificación visible (Android además muestra su propio indicador de cámara desde Android 12). |
| RNF-8 | Accesibilidad de la propia app | Textos con contraste suficiente, etiquetas para lectores de pantalla y botones de al menos 48 dp. |
| RNF-9 | Idioma | Interfaz en español; todos los textos en `strings.xml` para poder traducir después. |
| RNF-10 | Calidad de código | Kotlin; análisis estático (Android Lint y ktlint o detekt) sin errores. |
| RNF-11 | Desarrollo guiado por pruebas (TDD) | El motor de gestos vive en un módulo Kotlin puro, sin dependencias de Android, y se desarrolla con TDD: primero la prueba que falla, luego el código mínimo, luego refactorizar. Ninguna regla de reconocimiento entra sin su prueba. Las pruebas usan secuencias sintéticas y grabaciones reales (RF-12). |
| RNF-12 | Integración continua (CI) | En cada push y en cada pull request, GitHub Actions compila con Gradle, corre las pruebas unitarias y Lint, y mide la cobertura con Kover. El build falla si la cobertura del motor de gestos baja del umbral (80 % de líneas al empezar; se puede subir). El APK de depuración se publica como artefacto descargable. No hay entrega continua (CD) en esta versión. |
| RNF-13 | Cobertura | Motor de gestos ≥ 80 % de líneas desde la Fase 1. El resto de la app no tiene umbral; su lógica no visual (ajustes, máquina de estados de la visión, mapeo de coordenadas) se prueba igual con pruebas unitarias. |
| RNF-14 | Lista para Google Play | La app se diseña desde el inicio para poder publicarse en Google Play más adelante (publicar no es parte de este trabajo): explicación y consentimiento dentro de la app antes de Accesibilidad (RF-14); uso de Accesibilidad acotado y determinista (cada acción la dispara un gesto del usuario, nunca la app por su cuenta); `foregroundServiceType="camera"` declarado con su permiso; política de privacidad publicada; formulario de "Seguridad de los datos" que declara que no se recopilan datos; videos de demostración para las declaraciones de Play Console. Detalle en [design.md](design.md) §14. |

## 6. Fuera de alcance (por ahora)

- Control por voz (posible respaldo más adelante).
- iOS u otras plataformas.
- Gestos entrenados por el usuario (modelos personalizados).
- Detección siempre activa o encendido automático de la cámara.
- Cámara trasera.
- Publicar en Google Play. La app sí se prepara para poder publicarse (RNF-14), pero subirla a la tienda es un paso aparte.
- Juegos o apps que bloqueen gestos inyectados.

## 7. Preguntas abiertas

1. ¿La dirección "natural" del scroll se siente bien en el uso real, o conviene invertirla por defecto? (Se decide tras probar la Fase 2.)
2. ¿El puño para pausar choca con gestos involuntarios al cocinar? (Se mide con RNF-4.)
3. ¿Hace falta un gesto para apagar la visión, o basta con el apagado automático y la notificación?
4. Nombre final de la app: "Manito" (repositorio) o "Manos Libres" (diseño anterior).
