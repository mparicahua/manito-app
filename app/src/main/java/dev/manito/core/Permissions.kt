package dev.manito.core

/** Qué permisos tiene Manito ahora (RF-1). [notifications] cuenta como dado antes de Android 13, donde no se pide. */
data class PermissionStatus(
    val camera: Boolean,
    val notifications: Boolean,
    val accessibility: Boolean,
)

/** Los pasos del recorrido de permisos, del más común al más delicado (design.md §8). */
enum class PermissionStep {
    CAMERA,
    NOTIFICATIONS,
    ACCESSIBILITY,
}

/** Lo que el usuario respondió en la pantalla de consentimiento de Accesibilidad (RF-14). */
enum class ConsentDecision {
    NONE,
    ACCEPTED,
    DECLINED,
    ;

    companion object {
        fun parse(value: String?): ConsentDecision = entries.firstOrNull { it.name == value } ?: NONE
    }
}

/** La lógica del recorrido de permisos, sin Android, para probarla en la computadora (T4.1). */
object PermissionFlow {
    private const val ANDROID_13 = 33

    fun steps(sdk: Int): List<PermissionStep> =
        buildList {
            add(PermissionStep.CAMERA)
            if (sdk >= ANDROID_13) add(PermissionStep.NOTIFICATIONS)
            add(PermissionStep.ACCESSIBILITY)
        }

    /** El primer paso que falta, o `null` si el recorrido terminó (las notificaciones se pueden saltar). */
    fun current(
        steps: List<PermissionStep>,
        status: PermissionStatus,
        decision: ConsentDecision,
        skippedNotifications: Boolean = false,
    ): PermissionStep? =
        steps.firstOrNull { step ->
            when (step) {
                PermissionStep.CAMERA -> !status.camera
                PermissionStep.NOTIFICATIONS -> !status.notifications && !skippedNotifications
                PermissionStep.ACCESSIBILITY -> !status.accessibility && decision != ConsentDecision.DECLINED
            }
        }

    /**
     * Si hay que mostrar la pantalla de consentimiento antes de encender los gestos (RF-14.3): falta la accesibilidad
     * y el usuario no la aceptó todavía (si la aceptó, ya está en Ajustes o lo frenan los ajustes restringidos).
     */
    fun askConsentBeforeGestures(
        accessibility: Boolean,
        decision: ConsentDecision,
    ): Boolean = !accessibility && decision != ConsentDecision.ACCEPTED

    /** El recorrido se abre solo al iniciar la app si falta la cámara o la accesibilidad y no se terminó antes. */
    fun showOnLaunch(
        status: PermissionStatus,
        decision: ConsentDecision,
        flowFinished: Boolean,
    ): Boolean = !flowFinished && (!status.camera || (!status.accessibility && decision == ConsentDecision.NONE))

    /** "Paso N de M": la posición del paso, desde 1. */
    fun position(
        steps: List<PermissionStep>,
        step: PermissionStep,
    ): Int = steps.indexOf(step) + 1
}

/**
 * "Ajustes restringidos" (RF-1.6, T4.5): en Android 13+, una app instalada desde un archivo APK no puede activar su
 * servicio de accesibilidad hasta que el usuario lo permite en Ajustes → Apps → Manito → ⋮.
 */
object RestrictedSettings {
    private const val ANDROID_13 = 33

    /** Tiendas que no disparan el bloqueo. */
    private val STORES =
        setOf(
            "com.android.vending",
            "com.sec.android.app.samsungapps",
            "com.amazon.venezia",
            "com.huawei.appmarket",
            "com.xiaomi.market",
            "com.xiaomi.mipicks",
            "org.fdroid.fdroid",
        )

    /** Si Android puede estar bloqueando la accesibilidad: Android 13+ e instalada fuera de una tienda. */
    fun mayBlock(
        sdk: Int,
        installer: String?,
    ): Boolean = sdk >= ANDROID_13 && installer !in STORES

    /** Mostrar los pasos: puede estar bloqueada, el usuario aceptó ir a Ajustes y la accesibilidad sigue apagada. */
    fun explain(
        sdk: Int,
        installer: String?,
        decision: ConsentDecision,
        accessibility: Boolean,
    ): Boolean = mayBlock(sdk, installer) && decision == ConsentDecision.ACCEPTED && !accessibility
}
