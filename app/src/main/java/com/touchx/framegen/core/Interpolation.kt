package com.touchx.framegen.core

import kotlin.math.floor
import kotlin.math.max

/** State interpolation for TouchX's own demo animation. */
object Interpolation {
    data class Sample(val held: Double, val blended: Double)

    /** Moves 0 -> 1 -> 0 once per period. */
    fun pingPong(seconds: Double, periodSeconds: Double): Double {
        val phase = (seconds / periodSeconds) % 1.0
        return if (phase < 0.5) phase * 2.0 else 2.0 - phase * 2.0
    }

    fun lerp(from: Double, to: Double, amount: Double): Double =
        from + (to - from) * amount.coerceIn(0.0, 1.0)

    /**
     * `held` is what a low-rate renderer shows. `blended` moves between the previous and the
     * current simulation states, which adds one source frame of delay.
     */
    fun sample(seconds: Double, sourceHz: Int, periodSeconds: Double): Sample {
        val step = 1.0 / sourceHz
        val tick = floor(seconds / step)
        val current = pingPong(tick * step, periodSeconds)
        val previous = pingPong(max(0.0, tick - 1.0) * step, periodSeconds)
        return Sample(current, lerp(previous, current, seconds / step - tick))
    }
}
