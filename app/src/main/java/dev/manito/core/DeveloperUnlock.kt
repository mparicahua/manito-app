package dev.manito.core

/**
 * Activa el modo desarrollador con varios toques seguidos, como en Android: [TAPS] toques en la línea de versión de
 * Ajustes, sin pasar más de [WINDOW_MS] entre uno y otro. Sin nada de Android, para probarlo en la computadora.
 */
class DeveloperUnlock(
    private val taps: Int = TAPS,
    private val windowMs: Long = WINDOW_MS,
) {
    private var count = 0
    private var lastTapMs: Long? = null

    /** Lo que pasó con un toque. */
    sealed interface Result {
        /** Faltan [left] toques. Solo se avisa cuando quedan pocos, para no llenar la pantalla. */
        data class Counting(
            val left: Int,
        ) : Result

        /** Este toque lo activó. */
        data object Unlocked : Result
    }

    /** Un toque en [nowMs]; vuelve a empezar si pasó demasiado desde el anterior. */
    fun tap(nowMs: Long): Result {
        val last = lastTapMs
        count = if (last == null || nowMs - last > windowMs) 1 else count + 1
        lastTapMs = nowMs
        if (count >= taps) {
            count = 0
            lastTapMs = null
            return Result.Unlocked
        }
        return Result.Counting(taps - count)
    }

    companion object {
        const val TAPS = 7
        const val WINDOW_MS = 1_500L

        /** Desde cuántos toques faltantes se avisa ("Te faltan 3 toques"). */
        const val HINT_FROM = 3
    }
}
