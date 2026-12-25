package dev.manito.core

import dev.manito.gestures.EngineConfig
import dev.manito.gestures.model.HandFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Estado global de Manito y sus órdenes (design.md §2, §6.3). Recibe los fotogramas de la mano, los pasa por el
 * motor de gestos y manda las acciones al servicio de accesibilidad.
 *
 * No usa nada de Android: el tiempo viene de [now] y los temporizadores corren en [scope], así la máquina de estados
 * se prueba con un reloj virtual (T2.2).
 */
class ManitoController(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val engineConfig: EngineConfig = EngineConfig(),
    /** Minutos sin mano antes de apagar la visión; `null` = nunca (RF-3, design.md §9). */
    private val autoOffMinutes: Int? = 2,
    /** Scroll natural: la mano sube y el contenido sube, como arrastrar con el dedo (RF-4.2). */
    private val naturalScroll: Boolean = true,
) {
    val state: StateFlow<ManitoState> get() = TODO("T2.2: implementar después de las pruebas")

    /** El servicio de cámara empezó a encender la visión. */
    fun onVisionStarting(): Unit = TODO("T2.2")

    /** La cámara y MediaPipe están listos. */
    fun onCameraReady(): Unit = TODO("T2.2")

    /** Falló la cámara o MediaPipe. */
    fun onCameraError(message: String): Unit = TODO("T2.2")

    /** Apaga la visión (el usuario, la notificación o el propio controlador). */
    fun stopVision(reason: OffReason = OffReason.USER): Unit = TODO("T2.2")

    /** Se apagó la pantalla: la visión se apaga (RF-3). */
    fun onScreenOff(): Unit = TODO("T2.2")

    /** Un fotograma de la mano desde HandTracker. */
    fun onHandFrame(frame: HandFrame): Unit = TODO("T2.2")

    /** El servicio de accesibilidad se conecta (con sus acciones) o se desconecta (`null`). */
    fun registerActions(actions: GestureActions?): Unit = TODO("T2.2")

    /** Escucha cada fotograma que llega mientras la visión está encendida (para el grabador de depuración). */
    fun setFrameListener(listener: ((HandFrame) -> Unit)?): Unit = TODO("T2.7")
}
