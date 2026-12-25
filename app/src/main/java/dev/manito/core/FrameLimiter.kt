package dev.manito.core

/** Deja pasar como máximo [maxFps] fotogramas por segundo, para ahorrar batería (design.md §4, RNF-2). */
class FrameLimiter(
    maxFps: Int,
) {
    /** `true` si el fotograma que llega en [nowMs] debe analizarse. */
    fun shouldProcess(nowMs: Long): Boolean = TODO("T2.4: implementar después de las pruebas")
}
