package dev.roulette.watch

import kotlin.math.*
import kotlin.random.Random

/**
 * A rigid ball in 3D (metres, seconds) on a bowl 0.4 m in radius. Only the launch speeds are random:
 * every bounce comes from the geometry of the track, the deflectors, the rotor and its frets.
 */
class Physics(private val rnd: Random = Random.Default) {
    enum class Phase { IDLE, WHEEL, BALL, DONE }
    var phase = Phase.IDLE; private set
    var wheel = 0.0; var wheelSpeed = 0.0
    var pocket = 0; private set
    private var knock = 0.0

    // What the renderer needs: radius and angle in shader units, hop height for the ball size.
    val r get() = hypot(x, y) / 0.4
    val th get() = atan2(y, x)
    var z = 0.0; private set

    private var x = 0.0; private var y = 0.0; private var h = 0.0
    private var vx = 0.0; private var vy = 0.0; private var vh = 0.0
    private var rest = 0.0; private var acc = 0.0
    private val st = 2 * PI / 37
    private val ball = 0.01

    /** A finger is turning the rotor by [d] radians. */
    fun drag(d: Double) {
        if (phase == Phase.BALL) return
        phase = Phase.IDLE; wheelSpeed = 0.0; wheel += d
    }

    /** The finger lets go with angular speed [speed]; a real flick arms the ball. */
    fun release(speed: Double) {
        if (phase == Phase.BALL) return
        wheelSpeed = speed.coerceIn(-6.0, 6.0)
        phase = if (abs(wheelSpeed) > 0.6) Phase.WHEEL else Phase.IDLE
    }

    /** Throws the ball at [angle], against the rotor. */
    fun tap(angle: Double) {
        if (phase != Phase.WHEEL) return
        val rho = 0.349
        x = rho * cos(angle); y = rho * sin(angle); h = surface(rho) + ball * 1.1
        val v = rho * (11.0 + 3 * rnd.nextDouble()) * sign(wheelSpeed)
        vx = v * sin(angle); vy = -v * cos(angle); vh = 0.0
        rest = 0.0; knock = 0.0; z = 0.0; phase = Phase.BALL
    }

    /** Strongest impact (m/s) since the last call. */
    fun takeKnock() = knock.also { knock = 0.0 }

    fun step(dt: Double) {
        acc += dt
        while (acc >= H) { acc -= H; tick() }
    }

    private fun surface(p: Double) = when {
        p >= 0.29 -> (p - 0.29) * 0.4                 // stator slope and ball track
        p >= 0.222 -> -0.002 - (0.29 - p) * 0.22      // number ring
        p >= 0.212 -> -0.026 + (p - 0.212) * 0.9      // outer lip of the pockets
        p >= 0.182 -> -0.026                          // pocket floor
        else -> -0.026 + (0.182 - p) * 0.7            // central cone
    }

    private fun tick() {
        wheel += wheelSpeed * H
        wheelSpeed *= exp(-0.05 * H)
        // Bearing friction stops the wheel once no ball is in play, so the screen can rest.
        if (phase != Phase.BALL) {
            wheelSpeed = sign(wheelSpeed) * max(0.0, abs(wheelSpeed) - (if (phase == Phase.DONE) 0.7 else 0.08) * H)
            if (phase == Phase.WHEEL && abs(wheelSpeed) < 0.6) phase = Phase.IDLE
        }
        if (phase == Phase.DONE) {
            val rho = hypot(x, y)
            val a = wheel + PI / 2 - pocket * st
            x = rho * cos(a); y = rho * sin(a)
            return
        }
        if (phase != Phase.BALL) return

        vh -= 9.81 * H
        val air = 1 - (0.12 + 0.1 / max(hypot(vx, vy), 0.3)) * H
        vx *= air; vy *= air
        x += vx * H; y += vy * H; h += vh * H

        var p = hypot(x, y)
        if (p > 0.36) { // outer wall of the track
            val nx = x / p; val ny = y / p
            x = nx * 0.36; y = ny * 0.36; p = 0.36
            val vn = vx * nx + vy * ny
            if (vn > 0) { val k = if (vn > 0.3) 1.4 else 1.0; vx -= k * vn * nx; vy -= k * vn * ny }
        }
        val rotor = p < 0.29

        // Surface under the ball.
        val slope = (surface(p + 1e-4) - surface(p - 1e-4)) / 2e-4
        val len = sqrt(1 + slope * slope)
        val depth = ball - (h - surface(p)) / len
        if (depth > 0) contact(-slope * x / p / len, -slope * y / p / len, 1 / len, depth, rotor, 0.75)

        if (rotor) {
            if (p in 0.17..0.23) {
                // Nearest fret, measured clockwise from pocket 0 in the rotor frame.
                val i = floor((PI / 2 + wheel - atan2(y, x)) / st)
                val a = wheel + PI / 2 - (i + 0.5) * st
                capsule(cos(a) * 0.182, sin(a) * 0.182, cos(a) * 0.214, sin(a) * 0.214, -0.019, 0.002, true, 0.85)
            }
        } else if (p < 0.35) {
            val k = floor(atan2(y, x) / (PI / 4))
            val c = (k + 0.5) * PI / 4
            val radial = k.mod(2.0) < 0.5
            val ux = if (radial) cos(c) else -sin(c)
            val uy = if (radial) sin(c) else cos(c)
            val cx = 0.321 * cos(c); val cy = 0.321 * sin(c)
            capsule(cx - ux * 0.017, cy - uy * 0.017, cx + ux * 0.017, cy + uy * 0.017,
                surface(0.321) + 0.002, 0.007, false, 0.65)
        }

        // A ball cannot stay balanced on a deflector: let it roll off the end.
        if (p in 0.29..0.35 && hypot(vx, vy) < 0.04) { vx = -y / p * 0.12; vy = x / p * 0.12 }

        val q = hypot(x, y)
        z = ((h - surface(q) - ball * 1.05) * 4).coerceIn(0.0, 0.2)
        val slip = hypot(vx + wheelSpeed * y, vy - wheelSpeed * x)
        rest = if (q < 0.215 && slip < 0.05 && z < 0.008) rest + H else 0.0
        if (rest > 0.35) {
            pocket = floor((PI / 2 + wheel - th) / st + 0.5).toInt().mod(37)
            z = 0.0; phase = Phase.DONE
        }
    }

    /** Sphere against a rounded bar lying at height [top]. */
    private fun capsule(ax: Double, ay: Double, bx: Double, by: Double, top: Double,
                        radius: Double, moving: Boolean, bounce: Double) {
        val dx = bx - ax; val dy = by - ay
        val t = (((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
        val ex = x - ax - dx * t; val ey = y - ay - dy * t; val eh = h - top
        val d = sqrt(ex * ex + ey * ey + eh * eh)
        val depth = ball + radius - d
        if (depth > 0 && d > 1e-6) contact(ex / d, ey / d, eh / d, depth, moving, bounce)
    }

    private fun contact(nx: Double, ny: Double, nh: Double, depth: Double, moving: Boolean, bounce: Double) {
        x += nx * depth; y += ny * depth; h += nh * depth
        val sx = if (moving) -wheelSpeed * y else 0.0
        val sy = if (moving) wheelSpeed * x else 0.0
        var ux = vx - sx; var uy = vy - sy; var uh = vh
        val vn = ux * nx + uy * ny + uh * nh
        if (vn >= 0) return
        val impact = vn < -0.12
        val k = if (impact) 1 + bounce else 1.0
        ux -= k * vn * nx; uy -= k * vn * ny; uh -= k * vn * nh
        // A hit costs some sliding speed; rolling costs very little.
        val left = ux * nx + uy * ny + uh * nh
        val keep = if (impact) 0.96 else if (moving) 1 - 1.0 * H else 1.0
        ux = (ux - left * nx) * keep + left * nx
        uy = (uy - left * ny) * keep + left * ny
        uh = (uh - left * nh) * keep + left * nh
        vx = ux + sx; vy = uy + sy; vh = uh
        if (impact) knock = max(knock, -vn)
    }

    private companion object { const val H = 0.001 }
}
