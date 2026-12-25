package dev.manito.core

/** Deja pasar como máximo [maxFps] fotogramas por segundo, para ahorrar batería (design.md §4, RNF-2). */
class FrameLimiter(
    maxFps: Int,
) {
    init {
        require(maxFps > 0) { "maxFps debe ser mayor que 0" }
    }

    /** Intervalo mínimo, con un margen para el temblor normal de los tiempos de la cámara. */
    private val minIntervalMs = 1000.0 / maxFps - JITTER_MARGIN_MS
    private var lastMs: Long? = null

    /** `true` si el fotograma que llega en [nowMs] debe analizarse. */
    fun shouldProcess(nowMs: Long): Boolean {
        val last = lastMs
        if (last != null && nowMs - last < minIntervalMs) return false
        lastMs = nowMs
        return true
    }

    private companion object {
        const val JITTER_MARGIN_MS = 5.0
    }
}
