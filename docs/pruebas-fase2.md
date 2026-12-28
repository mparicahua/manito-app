# Probar las fases 2 y 3 en el celular o la tablet

Guía para probar el prototipo del scroll en el POCO F5 Pro (o la tablet). Cubre las tareas **[Mharco]** de la
Fase 2 en [specs/tasks.md](../specs/tasks.md): T2.3, T2.4, T2.5, T2.6, T2.7, T2.8 y T2.9.

## 1. Instalar

1. Abre el proyecto en Android Studio y deja que sincronice Gradle. La primera compilación descarga el modelo de
   MediaPipe (`gesture_recognizer.task`, unos 8 MB) a `app/src/main/assets/`.
2. Conecta el celular por USB con la depuración USB activada y pulsa **Run**.

También puedes instalar el APK de depuración que deja el CI en cada run (artefacto `manito-debug-apk`). Ojo: si lo
instalas desde un archivo, Android puede bloquear la accesibilidad hasta que permitas los "ajustes restringidos"
(Ajustes → Apps → Manito → ⋮ → Permitir ajustes restringidos).

## 2. Activar la accesibilidad (T2.6)

1. En Manito, toca **Abrir ajustes de accesibilidad**.
2. Busca Manito (en HyperOS suele estar en *Apps descargadas*) y actívalo.
3. Vuelve a Manito: la tarjeta debe decir "Accesibilidad activa".

## 3. Encender la visión (T2.3, T2.4, T2.5)

1. Toca **Encender visión** y acepta la cámara y las notificaciones.
2. Debe aparecer la notificación "Manito está mirando tu mano" y el indicador verde de cámara de Android.
3. Pon la mano abierta frente a la cámara frontal: la pantalla dice "Mano detectada".
4. Sal de la app (botón Inicio): la notificación y el indicador verde deben seguir. Esa es la prueba de T2.3.

## 4. Probar gestos (empieza por aquí)

En Inicio toca **Probar gestos**. Esta pantalla te dice en vivo:

- **¿Te veo?** Sí o No.
- **Postura:** mano abierta, puño, etc.
- **Gestos:** armados, desarmados o en pausa.
- **¿Entendí tu gesto?** "Sí: scroll hacia arriba", o "No" con el motivo: muy inclinado (con el ángulo), corto
  (con la distancia), lento, o reconocido pero desarmado o en pausa.
- Los puntos de tu mano tal como los ve el motor. Si la mano sale de lado (dedos hacia un costado cuando los
  tienes hacia arriba), la imagen está girada: avísame con una captura.
- Un registro con lo último que pasó.

- Un **texto de prueba** que se mueve con el mismo deslizamiento que Manito manda a Chrome. Si el texto se mueve
  aquí, el camino hasta Chrome funciona. El resto de la pantalla queda quieto.
- El **gesto OK** (punta del pulgar con la punta del índice, los otros tres dedos estirados) medio segundo toma una
  captura de pantalla. Es otro camino de la accesibilidad, útil para comparar si el scroll falla.

Al salir de Manito (botón Inicio o Volver) el modo práctica se apaga y el scroll vuelve a llegar a las otras apps. Lo mismo queda en Logcat con la etiqueta
`Manito`.

## 5. Scroll en Chrome (T2.6, primer demo)

1. Abre una página larga en Chrome.
2. **Arma los gestos:** mano abierta, quieta y de frente, durante 1 segundo. Desde ahí tienes 10 s para hacer un gesto, y cada gesto reinicia los 10 s.
3. Mueve la mano abierta hacia arriba con decisión (más o menos lo que mide tu mano): la página sube. Hacia abajo: baja.
4. Vuelve la mano a su sitio antes del siguiente scroll; la vuelta no cuenta como scroll contrario.
5. **Pausa:** cierra el puño 1 s. Otro puño de 1 s reanuda.

La notificación de Manito dice si los gestos están armados, desarmados o en pausa, y qué pasó con el último gesto
("Sí: scroll hacia arriba", "Scroll enviado a la pantalla", "Android canceló…"); bájala para verlo sin salir de
Chrome. Si pasan 10 s sin gestos se desarman y hay que volver a mostrar la mano abierta quieta.

Si no hay scroll: prueba primero en **Probar gestos** para ver si Manito entiende el movimiento.

## 6. Mano derecha e izquierda (T2.5)

Con el celular conectado, abre **Logcat** en Android Studio y filtra por la etiqueta `Manito`. Cada segundo aparece una
línea como:

```
fps=14.8 latencia=42ms rotación=270 mano=RIGHT (0.97)
```

Pon la mano **derecha**: debe decir `mano=RIGHT`. Pon la **izquierda**: `mano=LEFT`. Si salen al revés, avísame y se
cambia `swapHandedness` en `HandFrameFactory`.

## 7. Grabar gestos para las pruebas (T2.7)

En la compilación de depuración aparece la tarjeta **Grabar gestos**.

1. Enciende la visión.
2. Escribe la etiqueta y toca **Grabar 5 s**. Haz el gesto una vez dentro de esos 5 s.
3. Graba al menos esto, la mitad con cada mano:

| Etiqueta | Cuántas | Qué hacer |
|----------|---------|-----------|
| `armar` | 5 | mano abierta quieta 2 s |
| `scroll_arriba` | 10 | un scroll hacia arriba |
| `scroll_abajo` | 10 | un scroll hacia abajo |
| `puño` | 5 | puño cerrado 2 s |
| `mano_libre` | 5 | mover la mano sin intención (rascarte, tomar el vaso…) |

4. Los archivos quedan en `Android/data/dev.manito/files/grabaciones/`. En Android Studio: **Device Explorer** →
   esa carpeta → clic derecho → **Save As**.
5. Cópialos a `gesture-engine/src/test/resources/fixtures/` y súbelos al repo (o pásamelos y los integro). La
   prueba `FixturesTest` los recorre solos según su nombre.

## 8. Medir (T2.8)

- **fps y latencia:** de las líneas de Logcat de arriba.
- **Batería:** anota el porcentaje, deja la visión encendida 10 minutos con la mano a la vista de vez en cuando y
  anota cuánto bajó.
- **Latencia gesto → acción:** a ojo o con un video en cámara lenta, cuánto tarda la página en moverse.

Pásame los números y los escribo en RNF-2 y RNF-3.

## 9. HyperOS (T2.9)

Si la visión se corta sola con la pantalla encendida:

1. Ajustes → Apps → Manito → Ahorro de batería → **Sin restricciones**.
2. Ajustes → Apps → Manito → **Inicio automático** activado.

Anota si hizo falta, para documentarlo.

## 10. Esfera y botón del menú rápido (Fase 3: T3.3 a T3.7)

Desde esta versión el APK del CI se firma siempre con la misma llave de depuración del proyecto. La primera vez hay
que desinstalar la versión anterior (tenía otra firma); después cada APK nuevo se instala encima, sin volver a
activar la accesibilidad ni los ajustes restringidos.

1. Con la accesibilidad activa, aparece la **esfera** a la derecha (si no, en Manito toca **Mostrar esfera**).
2. Arrástrala: al soltarla se pega al borde más cercano. Gira la tablet: debe quedar en el mismo borde y a la misma
   altura relativa.
3. Abre Chrome, toca la esfera y elige **Encender visión**. Prueba crítica de T3.3: la cámara se enciende sin que
   Manito se abra ni se cierre con error. Si falla, anota el mensaje de Logcat (filtro `Manito` o `AndroidRuntime`).
4. Mira la esfera mientras usas los gestos:
   - **Gris con una mano:** visión apagada.
   - **Contorno turquesa con un ojo:** te mira, pero los gestos están desarmados. El anillo late cuando ve tu mano.
   - **Turquesa con un número:** armada; el número son los segundos que quedan y el anillo se vacía.
   - **Flecha o cámara por 1 s:** reconoció un scroll o el OK. Si sale **gris con borde ámbar**, lo vio pero estaba
     desarmada: arma con la mano abierta quieta 1 s.
   - **Ámbar con pausa:** en pausa (puño 1 s para seguir).
5. En el menú de la esfera: **Apagar visión**, **Probar gestos** (abre la pantalla de práctica), **Abrir Manito** y
   **Ocultar esfera** (también apaga la visión).
6. **Botón del menú rápido (T3.6, T3.7):** tras el primer encendido, Manito ofrece añadir el botón "Manito" al menú
   rápido (Android 13+; también desde la tarjeta de Inicio). Bájalo con otra app abierta y tócalo: enciende la
   visión; otra vez: la apaga. Debe cambiar también cuando apagas desde la esfera. Prueba con la pantalla bloqueada:
   debe pedir desbloquear antes de encender.
7. **Apagado automático (T3.5):** sin mano 2 minutos, la visión se apaga y la esfera vuelve a gris. Abre la cámara de
   otra app con la visión encendida: Manito debe apagarse y decir "Otra app está usando la cámara".

## 11. Scroll con poses (cambio del 2026-12-25)

El scroll ya no es moviendo la mano: es con poses quietas.

1. Arma con la mano abierta quieta 1 s (la esfera se pone turquesa con el número).
2. **Índice arriba:** la página sube. **Paz (índice y medio):** la página baja. Cada pose hace un deslizamiento
   largo, como el dedo; mientras la sostienes hace otro cada segundo, y al soltarla se detiene. En TikTok, la paz
   debe pasar al siguiente video (uno por segundo si la sostienes).
3. Pruébalo primero en Probar gestos (la casilla Postura dice "Índice arriba" o "Paz") y luego en Chrome.
4. Si se mueve a saltos o deja deslizamientos sin hacer, mira en Logcat (filtro `Manito`) si salen líneas "Deslizamiento
   descartado" y mándame una captura.

## 12. Cursor y clic (cambio del 2026-12-25)

1. Arma con la mano abierta quieta 1 s.
2. Haz la pose **"te quiero"**: pulgar, índice y meñique arriba; medio y anular doblados. Aparece un anillo
   turquesa en la punta del índice y lo sigue. Mueve la mano para llevarlo a los bordes.
3. **Clic:** pega el pulgar al costado de la mano (el anillo se rellena y se queda quieto) y suéltalo. Toca donde
   estaba el anillo, y la esfera muestra un círculo.
4. En Probar gestos, el clic solo toca el **botón de prueba**, en el centro de la pantalla, entre la mano y el texto: lleva el cursor encima y haz el gatillo; el contador
   de clics debe subir. Fuera del botón, el registro dice que cayó fuera.
5. Fuera de la app, prueba tocar un enlace en Chrome o un botón de cualquier app.
6. Si el cursor tiembla mucho o el clic no sale, mándame una captura de Probar gestos (la casilla Postura debe decir
   "Te quiero (cursor)").

## 13. Permisos con explicación (Fase 4: T4.2 a T4.5)

Para ver el recorrido como alguien nuevo, borra los datos de Manito (Ajustes → Apps → Manito → Almacenamiento →
Borrar datos) o desinstala e instala de nuevo.

1. Al abrir Manito aparece el recorrido: **Paso 1 de 3, Cámara**. Lee que las imágenes no salen del teléfono y toca
   **Permitir la cámara**: recién ahí aparece el aviso de Android.
2. **Paso 2, Notificaciones** (Android 13+): permítelas o toca **Ahora no**.
3. **Paso 3, Accesibilidad**: es una pantalla solo para este permiso, con qué permite, qué no hace y para qué se usa.
   - **Ahora no**: no se abre Ajustes. La lista dice "No aceptada" y el recorrido termina con "Listo, sin
     accesibilidad". Luego, al tocar **Encender visión** en Inicio, vuelve a aparecer esta pantalla; con **Ahora no**
     la visión se enciende igual.
   - **Acepto, ir a Ajustes**: abre Accesibilidad. Activa Manito y vuelve: el paso pasa a "Listo" solo y sale
     **Todo listo**.
4. **Ajustes restringidos**: si instalaste el APK desde un archivo y Android no deja activar Manito, la tarjeta de
   **Permisos** en Inicio explica los pasos y tiene el botón **Abrir ajustes de Manito**.
5. Niega la cámara dos veces: el paso de la cámara cambia a **Abrir ajustes de Manito**.
6. En Inicio, la tarjeta **Permisos** muestra cada permiso con Listo, Pendiente o No aceptada, y se actualiza al volver
   de Ajustes.

## 14. Volumen con tres dedos y clic fuera de la esfera (Fase 5)

1. Pon un video (por ejemplo en TikTok o YouTube) y arma los gestos con la mano abierta.
2. Levanta **tres dedos** (índice, medio y anular; el meñique doblado) y quédate quieto un momento.
3. Sube la mano despacio: el volumen sube un paso por cada tercio de mano y aparece el control de volumen de Android.
   Bájala: el volumen baja. La esfera muestra un altavoz.
4. Con la paz (dos dedos) sigue bajando la página: no cambia el volumen. Con los tres dedos quietos no pasa nada.
5. En **Probar gestos**, la postura dice "Tres dedos (volumen)". Ahí el volumen también cambia, para que lo pruebes.
6. Saca el cursor con "te quiero", ponlo encima de la esfera y haz el gatillo: no toca, y el registro dice que el
   cursor estaba sobre la esfera. El menú de la esfera se sigue abriendo con el dedo.

## 15. Inicio y Volver con el pulgar (Fase 5)

1. Abre una app cualquiera (por ejemplo Ajustes) y entra a una pantalla interna. Arma los gestos.
2. **Pulgar abajo** medio segundo: vuelve atrás una vez, y la esfera muestra una flecha que regresa. Para volver otra
   vez, suelta la pose y repítela.
3. **Pulgar arriba** medio segundo: va a la pantalla de Inicio de Android, y la esfera muestra una casa.
4. El puño sigue pausando y no navega. En **Probar gestos**, la postura dice "Pulgar arriba (Inicio)" o "Pulgar
   abajo (Volver)" y el registro lo cuenta, sin salir de la pantalla.
5. La esfera muestra el altavoz al subir o bajar el volumen (antes salía en blanco).

## 16. Pantallas Gestos y Ajustes, y zoom con dos manos (Fase 6)

1. En Inicio toca **Gestos**: aparece cada gesto con su pose, lo que hace y un interruptor, y arriba "N de 7 activos".
   Los filtros (Navegar, Sistema, Tocar, Multimedia, Visión) dejan solo esa categoría.
2. Apaga el interruptor del **Volumen** y prueba los tres dedos: ya no cambia el volumen. Vuelve a encenderlo.
3. Toca **Ajustes** (desde Inicio o desde la tarjeta "Pose de activación"):
   - **Mano para los gestos → Derecha**: con la izquierda no pasa nada; con la derecha sí. Vuelve a **Ambas**.
   - **Los gestos funcionan por → 30 s**: la esfera cuenta 30 s al armar. Con **Siempre**, no hace falta armar.
   - **Apagar la visión sola después de**: elige 5 min o Nunca.
   Los cambios se aplican sin apagar la visión, y siguen ahí al cerrar y abrir Manito.
4. **Zoom**: abre Google Maps o una foto en la galería. Arma los gestos, levanta los **dos índices** (una mano a cada
   lado) y quédate quieto un momento. Sepáralos: acerca, y la esfera muestra una lupa con más. Júntalos: aleja.
   Con un solo índice sigue el scroll hacia arriba. El zoom se activa al encender la visión, así que apágala y vuelve
   a encenderla después de instalar.
5. **Zoom sin scroll**: sube primero un índice y, un momento después, el otro. No debe hacer scroll antes del zoom.
   Con el zoom activo, el primer scroll con un solo índice tarda medio segundo (antes, 0,3 s).
6. **Pulgar abajo derecho**: con la tablet en vertical y en horizontal, el pulgar apuntando hacia abajo vuelve atrás
   (ya no hace falta ladearlo a la izquierda), y el pulgar arriba va a Inicio.
7. En **Probar gestos**, el botón de prueba está arriba del visor, y el visor dibuja las dos manos.
8. **Botón Esfera en el menú rápido**: edita el menú rápido (lápiz) y arrastra **Esfera** junto a **Manito**. Tócalo:
   la esfera se oculta (dice "Oculta") y vuelve a aparecer (dice "Visible"). La visión no cambia: con la esfera oculta
   los gestos siguen funcionando, y se apaga con el botón Manito. Sin accesibilidad, el botón abre la app.

## Qué no hay todavía

- La visión se apaga sola tras 2 minutos sin ver la mano, o al apagar la pantalla.
