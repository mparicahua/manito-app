package dev.manito.core

enum class TileStatus { ACTIVE, INACTIVE, UNAVAILABLE }

enum class TileAction { START_VISION, STOP_VISION, OPEN_APP }

object TileLogic {
    fun status(vision: VisionState, cameraGranted: Boolean) = TileStatus.UNAVAILABLE

    fun onClick(status: TileStatus) = TileAction.OPEN_APP

    fun shouldOfferTile(vision: VisionState, alreadyOffered: Boolean, sdk: Int) = false
}
