package it.clubaudiolibro.myborsello.core

/** Un tratto di curva di Bézier: due punti di controllo e l'arrivo. */
data class Segment(val c1x: Float, val c1y: Float, val c2x: Float, val c2y: Float, val x: Float, val y: Float)

/**
 * Interpolazione cubica monotona (Fritsch–Carlson): ammorbidisce la linea
 * senza mai salire o scendere oltre i valori veri.
 */
object Curve {
    fun monotone(xs: FloatArray, ys: FloatArray): List<Segment> {
        require(xs.size == ys.size)
        val n = xs.size
        if (n < 2) return emptyList()
        val slope = FloatArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
        val tangent = FloatArray(n)
        tangent[0] = slope[0]
        tangent[n - 1] = slope[n - 2]
        for (i in 1 until n - 1) {
            tangent[i] = if (slope[i - 1] * slope[i] <= 0f) 0f else (slope[i - 1] + slope[i]) / 2f
        }
        for (i in 0 until n - 1) {
            if (slope[i] == 0f) {
                tangent[i] = 0f
                tangent[i + 1] = 0f
                continue
            }
            val a = tangent[i] / slope[i]
            val b = tangent[i + 1] / slope[i]
            val length = a * a + b * b
            if (length > 9f) {
                val scale = 3f / kotlin.math.sqrt(length)
                tangent[i] = scale * a * slope[i]
                tangent[i + 1] = scale * b * slope[i]
            }
        }
        return (0 until n - 1).map { i ->
            val third = (xs[i + 1] - xs[i]) / 3f
            Segment(
                xs[i] + third, ys[i] + tangent[i] * third,
                xs[i + 1] - third, ys[i + 1] - tangent[i + 1] * third,
                xs[i + 1], ys[i + 1],
            )
        }
    }
}
