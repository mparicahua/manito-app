package dev.manito.core

data class PermissionStatus(
    val camera: Boolean,
    val notifications: Boolean,
    val accessibility: Boolean,
)

enum class PermissionStep { CAMERA, NOTIFICATIONS, ACCESSIBILITY }

enum class ConsentDecision {
    NONE,
    ACCEPTED,
    DECLINED,
    ;

    companion object {
        fun parse(value: String?): ConsentDecision = NONE
    }
}

object PermissionFlow {
    fun steps(sdk: Int): List<PermissionStep> = emptyList()

    fun current(
        steps: List<PermissionStep>,
        status: PermissionStatus,
        decision: ConsentDecision,
        skippedNotifications: Boolean = false,
    ): PermissionStep? = null

    fun askConsentBeforeGestures(
        accessibility: Boolean,
        decision: ConsentDecision,
    ) = false

    fun showOnLaunch(
        status: PermissionStatus,
        decision: ConsentDecision,
        flowFinished: Boolean,
    ) = false

    fun position(
        steps: List<PermissionStep>,
        step: PermissionStep,
    ) = 0
}

object RestrictedSettings {
    fun mayBlock(
        sdk: Int,
        installer: String?,
    ) = false

    fun explain(
        sdk: Int,
        installer: String?,
        decision: ConsentDecision,
        accessibility: Boolean,
    ) = false
}
