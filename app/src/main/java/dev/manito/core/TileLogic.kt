package dev.manito.core

/** Cómo se ve el botón "Manito" del menú rápido (RF-13.4, RF-13.5). */
enum class TileStatus {
    ACTIVE,
    INACTIVE,
    UNAVAILABLE,
}

/** Qué hace el botón al tocarlo. */
enum class TileAction {
    START_VISION,
    STOP_VISION,
    OPEN_APP,
}

/** La lógica del botón del menú rápido, sin Android (T3.2). */
object TileLogic {
    fun status(
        vision: VisionState,
        cameraGranted: Boolean,
    ): TileStatus =
        when {
            vision != VisionState.OFF -> TileStatus.ACTIVE
            !cameraGranted -> TileStatus.UNAVAILABLE
            else -> TileStatus.INACTIVE
        }

    fun onClick(status: TileStatus): TileAction =
        when (status) {
            TileStatus.ACTIVE -> TileAction.STOP_VISION
            TileStatus.INACTIVE -> TileAction.START_VISION
            TileStatus.UNAVAILABLE -> TileAction.OPEN_APP
        }

    /** Se ofrece añadir el botón una vez, tras el primer encendido que funcionó, en Android 13+ (RF-13.7, T3.7). */
    fun shouldOfferTile(
        vision: VisionState,
        alreadyOffered: Boolean,
        sdk: Int,
    ): Boolean = vision == VisionState.ACTIVE && !alreadyOffered && sdk >= ANDROID_13

    private const val ANDROID_13 = 33
}
