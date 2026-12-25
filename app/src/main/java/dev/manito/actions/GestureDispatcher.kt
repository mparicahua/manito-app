package dev.manito.actions

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import dev.manito.core.GestureActions
import dev.manito.core.SwipePlanner

/**
 * Inyecta los gestos en la app que está en pantalla con `dispatchGesture` (design.md §7, T2.6). Si llega un gesto
 * mientras otro todavía se ejecuta, se descarta.
 */
class GestureDispatcher(
    private val service: AccessibilityService,
) : GestureActions {
    private val main = Handler(Looper.getMainLooper())
    private var busy = false

    override fun scroll(
        swipeUp: Boolean,
        magnitude: Float,
    ) {
        main.post {
            if (busy) return@post
            val metrics = service.resources.displayMetrics
            val swipe = SwipePlanner.plan(swipeUp, magnitude, metrics.widthPixels, metrics.heightPixels)
            val path =
                Path().apply {
                    moveTo(swipe.startX, swipe.startY)
                    lineTo(swipe.endX, swipe.endY)
                }
            val gesture =
                GestureDescription
                    .Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, swipe.durationMs))
                    .build()
            busy =
                service.dispatchGesture(
                    gesture,
                    object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            busy = false
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            busy = false
                        }
                    },
                    main,
                )
        }
    }
}
