package dev.roulette.watch

import kotlin.math.*
import kotlin.random.Random

/** Ball and rotor in shader "model" units; angles are counter-clockwise. */
class Physics(private val rnd: Random = Random.Default) {
    enum class Phase { IDLE, WHEEL, TRACK, FALL, DONE }
    var phase = Phase.IDLE; private set
    var wheel = 0.0; var wheelSpeed = 0.0
    var r = 0.893; private set
    var th = 0.0; private set
    var pocket = 0; private set
    private var vr = 0.0; private var w = 0.0; private var z = 0.0; private var vz = 0.0
    private var rest = 0.0
    private val st = 2 * PI / 37

    fun tap(angle: Double) {
        when (phase) {
            Phase.IDLE, Phase.DONE -> { wheelSpeed = 2.6 + rnd.nextDouble(); phase = Phase.WHEEL }
            Phase.WHEEL -> {
                th = angle; r = 0.893; vr = 0.0; z = 0.0; vz = 0.0; rest = 0.0
                w = -(12.0 + 3 * rnd.nextDouble()); phase = Phase.TRACK
            }
            else -> {}
        }
    }

    fun step(dt: Double) {
        wheel += wheelSpeed * dt
        wheelSpeed *= exp(-0.07 * dt)
        when (phase) {
            Phase.TRACK -> {
                w += (0.5 + 0.12 * abs(w)) * dt
                th += w * dt
                if (w > -4.2) phase = Phase.FALL
            }
            Phase.FALL -> fall(dt)
            Phase.DONE -> th += wheelSpeed * dt
            else -> {}
        }
    }

    private fun fall(dt: Double) {
        val onRotor = r < 0.73
        val base = if (onRotor) wheelSpeed else 0.0
        var rel = w - base
        rel *= exp(-(if (onRotor) 2.2 else 0.35) * dt)
        w = base + rel
        vr += (w * w * r * 0.06 - if (onRotor) 0.9 else 1.0) * dt
        vr *= exp(-1.2 * dt)
        r += vr * dt
        th += w * dt
        if (r > 0.9) { r = 0.9; vr = -abs(vr) * 0.4 }
        if (r < 0.445) { r = 0.445; vr = abs(vr) * 0.35 }
        vz -= 6 * dt
        z += vz * dt
        if (z < 0) { z = 0.0; vz = if (vz < -0.2) -vz * 0.4 else 0.0 }
        if (r in 0.72..0.885) diamond()
        if (r < 0.56) pockets(dt) else rest = 0.0
    }

    private fun diamond() {
        val k = floor(th / (PI / 4))
        val c = (k + 0.5) * PI / 4
        val x = r * cos(th - c) - 0.802
        val y = r * sin(th - c)
        val tall = k.mod(2.0) < 0.5
        val sx = (if (tall) 0.0576 else 0.0216) + 0.022
        val sy = (if (tall) 0.0216 else 0.0576) + 0.022
        if (abs(x) / sx + abs(y) / sy >= 1) return
        var nx = (if (x < 0) -1 else 1) / sx
        var ny = (if (y < 0) -1 else 1) / sy
        val n = hypot(nx, ny); nx /= n; ny /= n
        var vt = w * r
        val dot = vr * nx + vt * ny
        if (dot >= 0) return
        vr -= 1.6 * dot * nx
        vt -= 1.6 * dot * ny
        w = vt / r
        vz = -dot * 0.3
    }

    private fun pockets(dt: Double) {
        if (r > 0.53 && vr > 0 && z < 0.02) { r = 0.53; vr = -vr * 0.4 }
        // Clockwise angle from pocket 0, in the rotor frame.
        val a = (PI / 2 - (th - wheel)) / st
        val i = floor(a + 0.5)
        val off = a - i
        var vt = (w - wheelSpeed) * r
        if (z < 0.018 && abs(off) > 0.34 && -vt * off > 0) {
            if (abs(vt) > 0.4) { vz = abs(vt) * 0.35; z = 0.019; vt *= 0.7 }
            else vt *= -0.45
        }
        if (z == 0.0) vt += off * st * r * 30 * dt
        w = wheelSpeed + vt / r
        rest = if (abs(vt) < 0.08 && abs(vr) < 0.08 && z == 0.0) rest + dt else 0.0
        if (rest > 0.4) {
            pocket = i.toInt().mod(37)
            th = wheel + PI / 2 - i * st
            phase = Phase.DONE
        }
    }
}
