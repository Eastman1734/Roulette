package dev.roulette.watch

import android.app.Activity
import android.graphics.*
import android.hardware.*
import android.opengl.*
import android.os.Bundle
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
    private lateinit var sensors: SensorManager

    @Volatile private var ang = 0f
    @Volatile private var speed = 1.6f
    @Volatile private var dragging = false
    @Volatile private var tiltX = 0f
    @Volatile private var tiltY = 0f
    private var base: FloatArray? = null

    private val sizes = intArrayOf(480, 400, 360)
    private var sizeIndex = 0

    private var program = 0
    private var side = 480
    private var ball = 0.0
    private var last = 0L
    private var statStart = 0L
    private var frames = 0
    private var gpuNs = 0L

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sensors = getSystemService(SensorManager::class.java)
        gl = GLSurfaceView(this)
        gl.setEGLContextClientVersion(3)
        gl.setRenderer(this)
        gl.holder.setFixedSize(sizes[0], sizes[0])
        info = TextView(this).apply { setTextColor(Color.WHITE); textSize = 11f; setShadowLayer(4f, 0f, 0f, Color.BLACK) }
        val root = FrameLayout(this)
        root.addView(gl)
        root.addView(info, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        setContentView(root)
        touch()
    }

    private fun touch() {
        var a = 0f; var t = 0L; var x0 = 0f; var y0 = 0f; var moved = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        gl.setOnTouchListener { v, e ->
            val now = atan2(v.height / 2f - e.y, e.x - v.width / 2f)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dragging = true; speed = 0f; moved = false; x0 = e.x; y0 = e.y }
                MotionEvent.ACTION_MOVE -> {
                    if (hypot(e.x - x0, e.y - y0) > slop) moved = true
                    val d = atan2(sin(now - a), cos(now - a))
                    val dt = max(e.eventTime - t, 8L) / 1000f
                    ang += d
                    speed = (speed * 0.4f + d / dt * 0.6f).coerceIn(-14f, 14f)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (e.eventTime - t > 90) speed = 0f
                    if (!moved && e.eventTime - e.downTime < 300) {
                        sizeIndex = (sizeIndex + 1) % sizes.size
                        gl.holder.setFixedSize(sizes[sizeIndex], sizes[sizeIndex])
                    }
                    dragging = false
                }
            }
            a = now; t = e.eventTime
            true
        }
    }

    override fun onResume() {
        super.onResume()
        gl.onResume()
        base = null
        sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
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

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        program = G.glCreateProgram()
        G.glAttachShader(program, shader(G.GL_VERTEX_SHADER,
            "#version 300 es\nvoid main(){gl_Position=vec4(vec2((gl_VertexID<<1)&2,gl_VertexID&2)*2.-1.,0,1);}"))
        G.glAttachShader(program, shader(G.GL_FRAGMENT_SHADER, assets.open("wheel.frag").bufferedReader().readText()))
        G.glLinkProgram(program)
        val ok = IntArray(1)
        G.glGetProgramiv(program, G.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) fail(G.glGetProgramInfoLog(program))
        G.glUseProgram(program)

        val tex = IntArray(1)
        G.glGenTextures(1, tex, 0)
        G.glBindTexture(G.GL_TEXTURE_2D, tex[0])
        val bmp = numbers()
        GLUtils.texImage2D(G.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        G.glGenerateMipmap(G.GL_TEXTURE_2D)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, G.GL_LINEAR_MIPMAP_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_S, G.GL_CLAMP_TO_EDGE)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_T, G.GL_CLAMP_TO_EDGE)
        if (G.glGetString(G.GL_EXTENSIONS)?.contains("texture_filter_anisotropic") == true)
            G.glTexParameterf(G.GL_TEXTURE_2D, 0x84FE, 4f)
        last = 0L
    }

    override fun onSurfaceChanged(unused: GL10?, w: Int, h: Int) {
        side = w
        G.glViewport(0, 0, w, h)
        statStart = 0L
    }

    override fun onDrawFrame(unused: GL10?) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else min((now - last) / 1e9f, 0.05f)
        last = now
        if (!dragging) { ang += speed * dt; speed *= exp(-0.25f * dt) }
        ball -= 4.5 * dt
        fun u(n: String) = G.glGetUniformLocation(program, n)
        G.glUniform1f(u("ang"), ang)
        G.glUniform1f(u("hr"), side / 2f)
        G.glUniform2f(u("tilt"), tiltX, tiltY)
        G.glUniform2f(u("bp"), 0.921f * cos(ball).toFloat(), 0.921f * sin(ball).toFloat())
        val t0 = System.nanoTime()
        G.glDrawArrays(G.GL_TRIANGLES, 0, 3)
        G.glFinish() // probe only: wait for the GPU to measure the real frame cost
        gpuNs += System.nanoTime() - t0
        frames++
        if (statStart == 0L) { statStart = now; frames = 0; gpuNs = 0 }
        else if (now - statStart > 1_000_000_000L) {
            val text = "%d px\n%.0f fps\n%.1f ms".format(side, frames * 1e9 / (now - statStart), gpuNs / 1e6 / max(frames, 1))
            Log.i("Roulette", text.replace('\n', ' '))
            runOnUiThread { info.text = text }
            statStart = now; frames = 0; gpuNs = 0
        }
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
