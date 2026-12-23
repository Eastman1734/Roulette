package dev.roulette.watch

import android.app.Activity
import android.graphics.*
import android.hardware.*
import android.opengl.*
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.*
import android.widget.FrameLayout
import android.widget.TextView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*
import android.opengl.GLES30 as G

private val ORDER = intArrayOf(0,32,15,19,4,21,2,25,17,34,6,27,13,36,11,30,8,23,10,5,24,16,33,1,20,14,31,9,22,18,29,7,28,12,35,3,26)
private val RED = setOf(1,3,5,7,9,12,14,16,18,19,21,23,25,27,30,32,34,36)

class MainActivity : Activity(), SensorEventListener, GLSurfaceView.Renderer {
    private lateinit var gl: GLSurfaceView
    private lateinit var info: TextView
    private lateinit var badge: TextView
    private lateinit var sensors: SensorManager

    private val game = Physics() // touched on the GL thread only
    private var shown = false
    private lateinit var vibrator: Vibrator
    private var lastBuzz = 0L
    @Volatile private var pace = 0 // vsyncs per frame, 0 = still
    @Volatile private var looping = false
    private var resumed = false
    private var vsync = 0
    private var drawnX = 0f
    private var drawnY = 0f
    @Volatile private var tiltX = 0f
    @Volatile private var tiltY = 0f
    private var base: FloatArray? = null

    private var program = 0
    private var side = 0
    private var screen = 0 // the watch's own resolution: nothing is scaled afterwards
    @Volatile private var touching = false
    // Set when this GPU cannot keep up with 2x2 sampling in motion.
    private var slow = false
    private var frames = 0
    private var late = 0
    private var period = 1f / 60f
    private var last = 0L

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        sensors = getSystemService(SensorManager::class.java)
        vibrator = getSystemService(Vibrator::class.java)
        gl = GLSurfaceView(this)
        gl.setEGLContextClientVersion(3)
        gl.setRenderer(this)
        gl.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        screen = min(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        period = 1f / (display?.refreshRate ?: 60f)
        info = TextView(this).apply { setTextColor(Color.WHITE); textSize = 11f; setShadowLayer(4f, 0f, 0f, Color.BLACK) }
        val root = FrameLayout(this)
        root.addView(gl, FrameLayout.LayoutParams(screen, screen, Gravity.CENTER))
        root.addView(info, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        // The result: the number in a circle of its pocket colour.
        badge = TextView(this).apply {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            includeFontPadding = false
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            visibility = View.GONE
        }
        val size = (screen * 0.34f).toInt()
        badge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * 0.5f)
        root.addView(badge, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        setContentView(root)
        touch()
    }

    // Swipe spins the rotor with the speed of the finger; a tap then throws the ball.
    private fun touch() {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var x0 = 0f; var y0 = 0f; var px = 0f; var py = 0f; var t = 0L
        var moved = false
        var speed = 0.0
        gl.setOnTouchListener { v, e ->
            val cx = e.x - v.width / 2f
            val cy = v.height / 2f - e.y
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { touching = true; x0 = cx; y0 = cy; moved = false; speed = 0.0 }
                MotionEvent.ACTION_MOVE -> {
                    if (hypot(cx - x0, cy - y0) > slop) moved = true
                    if (moved) {
                        // Turn about the centre; the floor on the radius keeps swipes through it calm.
                        val min = v.width * 0.18f
                        val d = ((px * cy - py * cx) / max(px * px + py * py, min * min)).toDouble()
                        val dt = max(e.eventTime - t, 8L) / 1000.0
                        speed = speed * 0.4 + d / dt * 0.6
                        send { game.drag(d); shown = false }
                        badge.visibility = View.GONE
                    }
                }
                MotionEvent.ACTION_CANCEL -> { touching = false; gl.requestRender() }
                MotionEvent.ACTION_UP -> {
                    touching = false
                    if (moved) {
                        val s = if (e.eventTime - t > 90) 0.0 else speed
                        send { game.release(s) }
                    } else {
                        val a = atan2(cy, cx).toDouble()
                        send { game.tap(a) }
                    }
                }
            }
            px = cx; py = cy; t = e.eventTime
            true
        }
    }

    /** A tick whose strength (0..1) follows the speed of the impact. */
    private fun buzz(strength: Float) {
        val tick = VibrationEffect.Composition.PRIMITIVE_TICK
        val effect = if (vibrator.areAllPrimitivesSupported(tick))
            VibrationEffect.startComposition().addPrimitive(tick, strength).compose()
        else if (vibrator.hasAmplitudeControl())
            VibrationEffect.createOneShot(8, (strength * 180).toInt().coerceIn(1, 255))
        else VibrationEffect.createOneShot((3 + 7 * strength).toLong(), VibrationEffect.DEFAULT_AMPLITUDE)
        vibrator.vibrate(effect)
    }

    override fun onResume() {
        super.onResume()
        gl.onResume()
        base = null
        resumed = true
        gl.requestRender()
        sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        resumed = false
        looping = false
        Choreographer.getInstance().removeFrameCallback(loop)
        sensors.unregisterListener(this)
        gl.onPause()
        super.onPause()
    }

    // Highlights react to wrist motion; the slow baseline makes any resting pose neutral.
    override fun onSensorChanged(e: SensorEvent) {
        val b = base ?: e.values.clone().also { base = it }
        for (i in 0..1) b[i] += (e.values[i] - b[i]) * 0.01f
        tiltX = ((e.values[0] - b[0]) * 0.06f).coerceIn(-0.3f, 0.3f)
        tiltY = ((e.values[1] - b[1]) * 0.06f).coerceIn(-0.3f, 0.3f)
        // At rest, redraw only when the highlights would visibly move.
        if (pace == 0 && abs(tiltX - drawnX) + abs(tiltY - drawnY) > 0.02f) {
            drawnX = tiltX
            drawnY = tiltY
            gl.requestRender()
        }
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}

    private fun shader(type: Int, src: String): Int {
        val s = G.glCreateShader(type)
        G.glShaderSource(s, src)
        G.glCompileShader(s)
        val ok = IntArray(1)
        G.glGetShaderiv(s, G.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) fail(G.glGetShaderInfoLog(s))
        return s
    }

    private fun fail(msg: String) {
        Log.e("Roulette", msg)
        runOnUiThread { info.text = msg }
    }

    private fun link(fragment: String): Int {
        val p = G.glCreateProgram()
        G.glAttachShader(p, shader(G.GL_VERTEX_SHADER,
            "#version 300 es\nvoid main(){gl_Position=vec4(vec2((gl_VertexID<<1)&2,gl_VertexID&2)*2.-1.,0,1);}"))
        G.glAttachShader(p, shader(G.GL_FRAGMENT_SHADER, assets.open(fragment).bufferedReader().readText()))
        G.glLinkProgram(p)
        val ok = IntArray(1)
        G.glGetProgramiv(p, G.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) fail(G.glGetProgramInfoLog(p))
        G.glUseProgram(p)
        return p
    }

    // Shape and materials are computed once into two textures; each frame only lights them.
    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        val tex = IntArray(3)
        G.glGenTextures(3, tex, 0)
        for (i in 0..1) {
            G.glBindTexture(G.GL_TEXTURE_2D, tex[i])
            G.glTexStorage2D(G.GL_TEXTURE_2D, 11, if (i == 0) G.GL_RGBA8 else G.GL_RGB10_A2, 1024, 1024)
            G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, G.GL_LINEAR_MIPMAP_LINEAR)
            G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_S, G.GL_CLAMP_TO_EDGE)
            G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_T, G.GL_CLAMP_TO_EDGE)
        }
        G.glBindTexture(G.GL_TEXTURE_2D, tex[2])
        val bmp = numbers()
        GLUtils.texImage2D(G.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        G.glGenerateMipmap(G.GL_TEXTURE_2D)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, G.GL_LINEAR_MIPMAP_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_S, G.GL_CLAMP_TO_EDGE)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_T, G.GL_CLAMP_TO_EDGE)

        val fbo = IntArray(1)
        G.glGenFramebuffers(1, fbo, 0)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, fbo[0])
        for (i in 0..1) G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_COLOR_ATTACHMENT0 + i, G.GL_TEXTURE_2D, tex[i], 0)
        G.glDrawBuffers(2, intArrayOf(G.GL_COLOR_ATTACHMENT0, G.GL_COLOR_ATTACHMENT1), 0)
        val bake = link("bake.frag")
        // Edges are baked about one screen pixel wide, never finer than a texel.
        G.glUniform1f(G.glGetUniformLocation(bake, "px"), max(1f / screen, 0.002f))
        G.glViewport(0, 0, 1024, 1024)
        G.glDrawArrays(G.GL_TRIANGLES, 0, 3)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
        G.glDeleteFramebuffers(1, fbo, 0)
        G.glDeleteProgram(bake)
        G.glDeleteTextures(1, tex, 2)

        program = link("wheel.frag")
        for (i in 0..1) {
            G.glActiveTexture(G.GL_TEXTURE0 + i)
            G.glBindTexture(G.GL_TEXTURE_2D, tex[i])
            G.glGenerateMipmap(G.GL_TEXTURE_2D)
        }
        G.glUniform1i(G.glGetUniformLocation(program, "sa"), 0)
        G.glUniform1i(G.glGetUniformLocation(program, "sn"), 1)
        last = 0L
    }

    override fun onSurfaceChanged(unused: GL10?, w: Int, h: Int) {
        side = w
        G.glViewport(0, 0, w, h)
    }

    override fun onDrawFrame(unused: GL10?) {
        val now = System.nanoTime()
        val gap = if (last == 0L) 0f else (now - last) / 1e9f
        val dt = min(gap, 0.05f)
        watchPace(gap)
        last = now
        game.step(dt.toDouble())
        // Only real hits are felt; soft bounces stay silent.
        val knock = game.takeKnock().toFloat()
        if (knock > 0.35f && now - lastBuzz > 80_000_000L) {
            lastBuzz = now
            buzz(((knock - 0.35f) / 1.2f).coerceIn(0.08f, 0.7f))
        }
        if (game.phase == Physics.Phase.DONE && !shown) {
            buzz(0.6f)
            shown = true
            val v = ORDER[game.pocket]
            runOnUiThread { showResult(v) }
        }
        // Full rate for the ball, half for a coasting wheel, nothing for a still picture.
        pace = if (game.phase == Physics.Phase.BALL) 1 else if (game.wheelSpeed != 0.0) 2 else 0

        fun u(n: String) = G.glGetUniformLocation(program, n)
        // A still picture is always drawn at full quality.
        G.glUniform1i(u("ss"), if (slow && (pace != 0 || touching)) 1 else 2)
        G.glUniform1f(u("ang"), (game.wheel % (2 * PI)).toFloat())
        G.glUniform1f(u("hr"), side / 2f)
        G.glUniform2f(u("tilt"), tiltX, tiltY)
        val hidden = game.phase == Physics.Phase.IDLE || game.phase == Physics.Phase.WHEEL
        val m = game.r
        val d = if (hidden) 9.0 else if (m < 0.73) m / 0.9125 else 0.8 + (m - 0.73) / 1.35
        G.glUniform2f(u("bp"), (d * cos(game.th)).toFloat(), (d * sin(game.th)).toFloat())
        G.glUniform1f(u("bz"), if (hidden) 0f else game.z.toFloat())
        G.glDrawArrays(G.GL_TRIANGLES, 0, 3)

        if (pace != 0 && !looping) runOnUiThread { startLoop() }
    }

    /** Drops to one sample in motion if more than 6 of 30 frames miss their time. */
    private fun watchPace(gap: Float) {
        if (slow || pace == 0 || gap == 0f || gap > 0.25f) return
        if (gap > pace * period * 1.3f) late++
        if (++frames < 30) return
        if (late > 6) {
            slow = true
            Log.i("Roulette", "${screen}px: 1 sample in motion, 2x2 at rest")
        }
        frames = 0
        late = 0
    }

    private val loop = object : Choreographer.FrameCallback {
        override fun doFrame(time: Long) {
            val every = pace
            if (every == 0) {
                looping = false
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                return
            }
            if (vsync++ % every == 0) gl.requestRender()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun startLoop() {
        if (looping || !resumed) return
        looping = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Choreographer.getInstance().postFrameCallback(loop)
    }

    private fun showResult(number: Int) {
        val colour = if (number == 0) "#12643a" else if (number in RED) "#98121a" else "#121011"
        badge.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(Color.parseColor(colour))
            setStroke((3 * resources.displayMetrics.density).toInt(), Color.parseColor("#c9a45c"))
        }
        badge.text = number.toString()
        badge.visibility = View.VISIBLE
    }

    private fun send(action: () -> Unit) {
        gl.queueEvent(action)
        gl.requestRender()
    }

    private fun numbers(): Bitmap {
        val bmp = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate(0f, 1024f); c.scale(1f, -1f) // GL reads the first row as the bottom
        c.translate(512f, 512f)
        val k = 512f / 0.73f
        val step = 360f / 37f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val outer = RectF(-512f, -512f, 512f, 512f)
        val inner = RectF(-0.42f * k, -0.42f * k, 0.42f * k, 0.42f * k)
        ORDER.forEachIndexed { i, v ->
            c.save(); c.rotate(i * step)
            val path = Path()
            path.arcTo(outer, -90f - step / 2, step, true)
            path.arcTo(inner, -90f + step / 2, -step)
            path.close()
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor(if (v == 0) "#12643a" else if (v in RED) "#98121a" else "#121011")
            c.drawPath(path, paint)
            paint.color = Color.parseColor("#c9a45c"); paint.strokeWidth = 3f
            c.save(); c.rotate(step / 2); c.drawLine(0f, -0.562f * k, 0f, -0.73f * k, paint); c.restore()
            paint.color = Color.parseColor("#f6ecd8"); paint.textSize = 56f
            paint.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); paint.textAlign = Paint.Align.CENTER
            paint.textScaleX = 1f
            paint.textScaleX = min(1f, 70f / paint.measureText(v.toString()))
            c.drawText(v.toString(), 0f, -0.646f * k - (paint.ascent() + paint.descent()) / 2, paint)
            c.restore()
        }
        return bmp
    }
}
