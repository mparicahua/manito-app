package dev.manito.gestures.testsupport

/**
 * Posturas sintéticas de una mano derecha canónica, de frente a la cámara y con los dedos hacia arriba.
 * Cada punto es un desplazamiento desde la muñeca en tamaños de mano (la base del dedo medio está a 1).
 * `y` negativa = hacia arriba en la imagen. El pulgar queda hacia `x` negativa.
 */
enum class Pose(
    val offsets: List<Pair<Float, Float>>,
) {
    OPEN_PALM(
        listOf(
            0f to 0f,
            -0.35f to -0.15f,
            -0.6f to -0.35f,
            -0.8f to -0.55f,
            -0.95f to -0.75f,
            -0.3f to -0.95f,
            -0.35f to -1.35f,
            -0.38f to -1.6f,
            -0.4f to -1.85f,
            0f to -1f,
            0f to -1.45f,
            0f to -1.75f,
            0f to -2f,
            0.25f to -0.95f,
            0.28f to -1.35f,
            0.3f to -1.6f,
            0.32f to -1.82f,
            0.48f to -0.85f,
            0.55f to -1.15f,
            0.6f to -1.35f,
            0.63f to -1.55f,
        ),
    ),
    FIST(
        listOf(
            0f to 0f,
            -0.35f to -0.15f,
            -0.5f to -0.4f,
            -0.55f to -0.6f,
            -0.2f to -0.7f,
            -0.3f to -0.95f,
            -0.32f to -1.2f,
            -0.3f to -0.95f,
            -0.28f to -0.8f,
            0f to -1f,
            0f to -1.25f,
            0f to -1f,
            0f to -0.85f,
            0.25f to -0.95f,
            0.26f to -1.2f,
            0.26f to -0.95f,
            0.25f to -0.8f,
            0.48f to -0.85f,
            0.5f to -1.05f,
            0.5f to -0.85f,
            0.48f to -0.72f,
        ),
    ),

    /** Solo el índice extendido; el resto como en el puño. */
    POINTING(
        listOf(
            0f to 0f,
            -0.35f to -0.15f,
            -0.5f to -0.4f,
            -0.55f to -0.6f,
            -0.2f to -0.7f,
            -0.3f to -0.95f,
            -0.35f to -1.35f,
            -0.38f to -1.6f,
            -0.4f to -1.85f,
            0f to -1f,
            0f to -1.25f,
            0f to -1f,
            0f to -0.85f,
            0.25f to -0.95f,
            0.26f to -1.2f,
            0.26f to -0.95f,
            0.25f to -0.8f,
            0.48f to -0.85f,
            0.5f to -1.05f,
            0.5f to -0.85f,
            0.48f to -0.72f,
        ),
    ),

    /** Símbolo de paz: índice y medio extendidos, el resto recogidos como en el puño. */
    VICTORY(
        POINTING.offsets.mapIndexed { i, point ->
            when (i) {
                10 -> 0.05f to -1.45f
                11 -> 0.08f to -1.75f
                12 -> 0.1f to -2f
                else -> point
            }
        },
    ),

    /** "Te quiero" de lengua de señas: pulgar, índice y meñique extendidos; medio y anular doblados. Muestra el cursor. */
    I_LOVE_YOU(
        FIST.offsets.mapIndexed { i, point ->
            when (i) {
                in 1..4, in 5..8, in 17..20 -> OPEN_PALM.offsets[i]
                else -> point
            }
        },
    ),

    /** Como "te quiero", pero con el pulgar pegado al costado de la mano: el gatillo del clic. */
    I_LOVE_YOU_PRESSED(
        I_LOVE_YOU.offsets.mapIndexed { i, point ->
            when (i) {
                1 -> -0.3f to -0.2f
                2 -> -0.4f to -0.45f
                3 -> -0.4f to -0.68f
                4 -> -0.36f to -0.84f
                else -> point
            }
        },
    ),

    /** Tres dedos: índice, medio y anular extendidos; meñique y pulgar recogidos. Controla el volumen (RF-8). */
    THREE(
        VICTORY.offsets.mapIndexed { i, point ->
            when (i) {
                14 -> 0.28f to -1.35f
                15 -> 0.3f to -1.6f
                16 -> 0.32f to -1.82f
                else -> point
            }
        },
    ),

    /** Pulgar arriba: puño con el pulgar extendido hacia arriba, sobresaliendo de los nudillos. Va a Inicio. */
    THUMB_UP(
        FIST.offsets.mapIndexed { i, point ->
            when (i) {
                2 -> -0.45f to -0.5f
                3 -> -0.5f to -1.0f
                4 -> -0.52f to -1.5f
                else -> point
            }
        },
    ),

    /** El pulgar asoma un poco sobre los nudillos, pero no lo bastante: ni puño ni pulgar arriba (diseño 11c). */
    THUMB_HALF(
        FIST.offsets.mapIndexed { i, point ->
            when (i) {
                2 -> -0.45f to -0.5f
                3 -> -0.5f to -0.9f
                4 -> -0.52f to -1.28f
                else -> point
            }
        },
    ),

    /**
     * Puño con el pulgar algo suelto, apoyado de pie al costado del índice: es la pausa, aunque el pulgar quede casi
     * vertical. La punta no sobresale de los nudillos.
     */
    FIST_LOOSE_THUMB(
        FIST.offsets.mapIndexed { i, point ->
            when (i) {
                2 -> -0.5f to -0.4f
                3 -> -0.5f to -0.7f
                4 -> -0.42f to -0.98f
                else -> point
            }
        },
    ),

    /** Pulgar abajo: puño con el pulgar extendido hacia abajo. Vuelve atrás. */
    THUMB_DOWN(
        FIST.offsets.mapIndexed { i, point ->
            when (i) {
                2 -> -0.4f to 0.1f
                3 -> -0.45f to 0.4f
                4 -> -0.48f to 0.7f
                else -> point
            }
        },
    ),

    /** Pulgar abajo inclinado unos 30° hacia afuera. */
    THUMB_DOWN_TILTED(
        FIST.offsets.mapIndexed { i, point ->
            when (i) {
                2 -> -0.4f to 0.1f
                3 -> -0.55f to 0.36f
                4 -> -0.7f to 0.62f
                else -> point
            }
        },
    ),

    /** Pulgar extendido hacia el costado (horizontal). */
    THUMB_SIDE(
        FIST.offsets.mapIndexed { i, point ->
            when (i) {
                2 -> -0.5f to -0.4f
                3 -> -0.8f to -0.42f
                4 -> -1.1f to -0.44f
                else -> point
            }
        },
    ),

    /** Dedos mezclados (índice y anular extendidos): una postura que no es ningún gesto. */
    MIXED(
        POINTING.offsets.mapIndexed { i, point ->
            when (i) {
                14 -> 0.28f to -1.35f
                15 -> 0.3f to -1.6f
                16 -> 0.32f to -1.82f
                else -> point
            }
        },
    ),

    /** Gesto OK: la punta del pulgar toca la punta del índice y los otros tres dedos quedan extendidos. */
    OK(
        listOf(
            0f to 0f,
            -0.35f to -0.15f,
            -0.55f to -0.4f,
            -0.62f to -0.65f,
            -0.55f to -0.9f,
            -0.3f to -0.95f,
            -0.5f to -1.2f,
            -0.6f to -1.05f,
            -0.55f to -0.95f,
            0f to -1f,
            0f to -1.45f,
            0f to -1.75f,
            0f to -2f,
            0.25f to -0.95f,
            0.28f to -1.35f,
            0.3f to -1.6f,
            0.32f to -1.82f,
            0.48f to -0.85f,
            0.55f to -1.15f,
            0.6f to -1.35f,
            0.63f to -1.55f,
        ),
    ),

    /** Mano abierta de canto: la palma mira hacia un lado, así que todo se aplana en `x`. */
    EDGE(OPEN_PALM.offsets.map { (x, y) -> x * 0.2f to y }),
    ;

    /** Centro de la palma (promedio de 0, 5, 9, 13 y 17) en las mismas unidades. */
    val palmOffset: Pair<Float, Float>
        get() {
            val ids = listOf(0, 5, 9, 13, 17)
            return ids.map { offsets[it].first }.average().toFloat() to
                ids.map { offsets[it].second }.average().toFloat()
        }
}
