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

/** Qué hace el botón "Esfera" al tocarlo (pedido del 2026-12-26). */
enum class SphereTileAction {
    SHOW,
    HIDE,
    OPEN_APP,
}

/** La lógica de los botones del menú rápido, sin Android (T3.2). */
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

    /**
     * Botón "Esfera": muestra u oculta la esfera flotante, sin tocar la visión. La esfera vive en el servicio de
     * accesibilidad, así que sin él no está disponible y abre la app.
     */
    fun sphereStatus(
        visible: Boolean,
        accessibilityReady: Boolean,
    ): TileStatus =
        when {
            !accessibilityReady -> TileStatus.UNAVAILABLE
            visible -> TileStatus.ACTIVE
            else -> TileStatus.INACTIVE
        }

    fun onSphereClick(status: TileStatus): SphereTileAction =
        when (status) {
            TileStatus.ACTIVE -> SphereTileAction.HIDE
            TileStatus.INACTIVE -> SphereTileAction.SHOW
            TileStatus.UNAVAILABLE -> SphereTileAction.OPEN_APP
        }

    /** Se ofrece añadir el botón una vez, tras el primer encendido que funcionó, en Android 13+ (RF-13.7, T3.7). */
    fun shouldOfferTile(
        vision: VisionState,
        alreadyOffered: Boolean,
        sdk: Int,
    ): Boolean = vision == VisionState.ACTIVE && !alreadyOffered && sdk >= ANDROID_13

    private const val ANDROID_13 = 33
}
