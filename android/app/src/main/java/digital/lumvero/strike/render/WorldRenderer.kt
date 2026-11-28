package digital.lumvero.strike.render

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import digital.lumvero.strike.DrawState
import digital.lumvero.strike.MatchSession
import digital.lumvero.strike.core.gen.PropBox
import digital.lumvero.strike.core.weapons.CamoId
import digital.lumvero.strike.core.weapons.HordeKind
import digital.lumvero.strike.core.weapons.PaletteId
import digital.lumvero.strike.core.weapons.PaletteTable
import digital.lumvero.strike.core.weapons.Team
import digital.lumvero.strike.core.weapons.Tuning
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Unlit flat boxes. OpenGL ES 3 is requested; the same shader source falls
 * back to ES 2 if the driver only offers that.
 * [ASSUMPTION] Anlehnen shifts the camera by up to 280 mm. The capsule origin
 * stays on the Swift motor when lean is zero, which is every golden tick.
 */
class WorldRenderer(private val session: MatchSession) : GLSurfaceView.Renderer {
    private var program = 0
    private var mvpLoc = 0
    private val world = Mesh()
    private val actors = Mesh()
    private val view = FloatArray(16)
    private val proj = FloatArray(16)
    private val mvp = FloatArray(16)
    private var doorKey = "\u0000"
    private var es3 = true

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val version = GLES20.glGetString(GLES20.GL_VERSION) ?: ""
        es3 = version.contains("OpenGL ES 3")
        program = buildProgram(es3)
        mvpLoc = GLES20.glGetUniformLocation(program, "uMvp")
        GLES20.glClearColor(16f / 255f, 17f / 255f, 20f / 255f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        world.create()
        actors.create()
        doorKey = ""
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height.coerceAtLeast(1))
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(proj, 0, session.settings.fov.toFloat(), aspect, 0.05f, 80f)
    }

    override fun onDrawFrame(gl: GL10?) {
        session.onFrameTime(System.nanoTime())
        val draw = session.drawState()
        if (draw.fov.toFloat() != lastFov) {
            lastFov = draw.fov.toFloat()
            val viewport = IntArray(4)
            GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, viewport, 0)
            val aspect = viewport[2].toFloat() / viewport[3].coerceAtLeast(1).toFloat()
            Matrix.perspectiveM(proj, 0, lastFov, aspect, 0.05f, 80f)
        }
        val doors = draw.openDoors.joinToString(",")
        if (doors != doorKey) {
            doorKey = doors
            rebuildWorld(draw.openDoors)
        }
        rebuildActors(draw)
        camera(draw)
        actors.upload()
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (program == 0) return
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
        world.draw()
        actors.draw()
    }

    private var lastFov = 78f

    private fun camera(draw: DrawState) {
        val eye = draw.actors.getOrNull(draw.eyeActor)
        val yawDeg = eye?.yaw ?: 0f
        val pitchDeg = ((eye?.let { sessionPitch(draw) } ?: 0) / 65536f) * 360f
        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble())
        val cosP = cos(pitch)
        var fx = (cos(yaw) * cosP).toFloat()
        var fz = sin(pitch).toFloat()
        var fy = (sin(yaw) * cosP).toFloat()
        if (!draw.reduced && eye != null) {
            val sway = (kotlin.math.abs(eye.lean) / 1000f).coerceAtMost(1f) * 0.02f
            fx += sway
        }
        val lean = ((eye?.lean ?: 0) / 1000f).coerceIn(-1f, 1f) * 0.28f
        val rx = -sin(yaw).toFloat()
        val ry = cos(yaw).toFloat()
        val ex = (eye?.x ?: 2f) + rx * lean
        val ez = (eye?.y ?: 2f) + ry * lean
        val stand = if (eye?.crouch == true) Tuning.crouchEye else Tuning.standEye
        val ey = (eye?.feet ?: 0f) + stand / 1000f + if (eye?.alive == false) 1.1f else 0f
        Matrix.setLookAtM(view, 0, ex, ey, ez, ex + fx, ey + fz, ez + fy, 0f, 1f, 0f)
        weaponBox(ex, ey, ez, fx, fy, fz, rx, ry, draw.camo)
    }

    private fun sessionPitch(draw: DrawState): Int = draw.pitch

    private fun weaponBox(
        ex: Float, ey: Float, ez: Float,
        fx: Float, fy: Float, fz: Float,
        rx: Float, ry: Float,
        camo: CamoId
    ) {
        val ox = ex + fx * 0.55f + rx * 0.16f
        val oy = ey + fz * 0.55f - 0.22f
        val oz = ez + fy * 0.55f + ry * 0.16f
        val color = when (camo) {
            CamoId.FROST -> PaletteTable.cold
            CamoId.EMBER, CamoId.HAZARD -> PaletteTable.hazard
            CamoId.BONE -> PaletteTable.bone
        }
        actors.box(ox - 0.03f, oy - 0.04f, oz - 0.03f, ox + 0.05f, oy + 0.04f, oz + 0.28f, color.r, color.g, color.b)
    }

    private fun rebuildWorld(open: Set<Int>) {
        world.clear()
        for (prop in session.sim.map.props) {
            if (prop.doorCell >= 0 && open.contains(prop.doorCell)) continue
            val rgb = palette(prop.palette)
            world.boxMm(prop, rgb[0], rgb[1], rgb[2])
        }
        world.upload()
    }

    private fun rebuildActors(draw: DrawState) {
        actors.clear()
        val palette = PaletteId.from(session.settings.palette)
        val nord = PaletteTable.nord(palette)
        val sued = PaletteTable.sued(palette)
        for (actor in draw.actors) {
            if (!actor.alive || actor.human) continue
            val height = if (actor.crouch) 1.1f else when (actor.horde) {
                HordeKind.HUSCHER -> 0.7f
                HordeKind.KLOPFER -> 1.5f
                HordeKind.WAELZER -> 1.05f
                null -> 1.6f
            }
            val wide = when (actor.horde) {
                HordeKind.WAELZER -> 0.7f
                HordeKind.HUSCHER -> 0.55f
                else -> 0.42f
            }
            val deep = if (actor.team == Team.SUEDWALL && actor.horde == null) 0.42f else 0.34f
            val cx = actor.x
            val cz = actor.y
            val y0 = actor.feet
            val y1 = y0 + height
            actors.box(cx - wide, y0, cz - deep, cx + wide, y1 + 0.08f, cz + deep, 8, 8, 10)
            val color = if (actor.team == Team.NORDLICHT) nord else sued
            actors.box(cx - wide * 0.92f, y0 + 0.02f, cz - deep * 0.92f, cx + wide * 0.92f, y1, cz + deep * 0.92f, color.r, color.g, color.b)
            if (actor.horde == null && actor.team == Team.NORDLICHT) {
                actors.box(cx - 0.05f, y1 * 0.65f, cz + deep, cx + 0.28f, y1 * 0.85f, cz + deep + 0.12f, color.r, color.g, color.b)
            }
            actors.box(cx - 0.34f, y0 + 0.02f, cz - 0.34f, cx + 0.34f, y0 + 0.05f, cz + 0.34f, 10, 10, 12)
        }
    }

    private fun palette(index: Int): IntArray = when (index) {
        0 -> intArrayOf(16, 17, 20)
        2 -> intArrayOf(PaletteTable.hazard.r, PaletteTable.hazard.g, PaletteTable.hazard.b)
        else -> intArrayOf(PaletteTable.bone.r, PaletteTable.bone.g, PaletteTable.bone.b)
    }

    private class Mesh {
        private val floats = ArrayList<Float>(4096)
        private var buffer: FloatBuffer = emptyBuffer()
        private var vbo = 0
        private var count = 0

        fun create() {
            val ids = IntArray(1)
            GLES20.glGenBuffers(1, ids, 0)
            vbo = ids[0]
        }

        fun clear() {
            floats.clear()
        }

        fun boxMm(prop: PropBox, r: Int, g: Int, b: Int) {
            box(
                prop.minX / 1000f, prop.minZ / 1000f, prop.minY / 1000f,
                prop.maxX / 1000f, prop.maxZ / 1000f, prop.maxY / 1000f,
                r, g, b
            )
        }

        fun box(minX: Float, minY: Float, minZ: Float, maxX: Float, maxY: Float, maxZ: Float, r: Int, g: Int, b: Int) {
            val rf = r / 255f
            val gf = g / 255f
            val bf = b / 255f
            val p = arrayOf(
                floatArrayOf(minX, minY, minZ),
                floatArrayOf(maxX, minY, minZ),
                floatArrayOf(maxX, maxY, minZ),
                floatArrayOf(minX, maxY, minZ),
                floatArrayOf(minX, minY, maxZ),
                floatArrayOf(maxX, minY, maxZ),
                floatArrayOf(maxX, maxY, maxZ),
                floatArrayOf(minX, maxY, maxZ)
            )
            face(p[0], p[3], p[2], p[1], rf, gf, bf)
            face(p[4], p[5], p[6], p[7], rf, gf, bf)
            face(p[0], p[1], p[5], p[4], rf, gf, bf)
            face(p[3], p[7], p[6], p[2], rf, gf, bf)
            face(p[0], p[4], p[7], p[3], rf, gf, bf)
            face(p[1], p[2], p[6], p[5], rf, gf, bf)
        }

        private fun face(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, red: Float, green: Float, blue: Float) {
            vert(a, red, green, blue); vert(b, red, green, blue); vert(c, red, green, blue)
            vert(a, red, green, blue); vert(c, red, green, blue); vert(d, red, green, blue)
        }

        private fun vert(p: FloatArray, r: Float, g: Float, b: Float) {
            floats.add(p[0]); floats.add(p[1]); floats.add(p[2]); floats.add(r); floats.add(g); floats.add(b)
        }

        fun upload() {
            count = floats.size / 6
            val bytes = floats.size * 4
            val direct = ByteBuffer.allocateDirect(bytes.coerceAtLeast(4)).order(ByteOrder.nativeOrder()).asFloatBuffer()
            for (value in floats) direct.put(value)
            direct.position(0)
            buffer = direct
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, floats.size * 4, buffer, GLES20.GL_DYNAMIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }

        fun draw() {
            if (count == 0 || vbo == 0) return
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 24, 0)
            GLES20.glEnableVertexAttribArray(1)
            GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 24, 12)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
    }

    companion object {
        private const val TAG = "LumveroGL"

        fun contextFactory(): GLSurfaceView.EGLContextFactory = object : GLSurfaceView.EGLContextFactory {
            override fun createContext(egl: EGL10, display: EGLDisplay, config: EGLConfig): EGLContext {
                val three = intArrayOf(0x3098, 3, EGL10.EGL_NONE)
                val ctx3 = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, three)
                if (ctx3 != null && ctx3 != EGL10.EGL_NO_CONTEXT) return ctx3
                val two = intArrayOf(0x3098, 2, EGL10.EGL_NONE)
                return egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, two)
            }

            override fun destroyContext(egl: EGL10, display: EGLDisplay, context: EGLContext) {
                egl.eglDestroyContext(display, context)
            }
        }

        private fun buildProgram(es3: Boolean): Int {
            val vert = if (es3) VERT_300 else VERT_100
            val frag = if (es3) FRAG_300 else FRAG_100
            val vs = compile(GLES20.GL_VERTEX_SHADER, vert)
            val fs = compile(GLES20.GL_FRAGMENT_SHADER, frag)
            if (vs == 0 || fs == 0) return 0
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vs)
            GLES20.glAttachShader(program, fs)
            GLES20.glBindAttribLocation(program, 0, "aPos")
            GLES20.glBindAttribLocation(program, 1, "aColor")
            GLES20.glLinkProgram(program)
            val status = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                Log.e(TAG, GLES20.glGetProgramInfoLog(program))
                return 0
            }
            return program
        }

        private fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                Log.e(TAG, GLES20.glGetShaderInfoLog(shader))
                return 0
            }
            return shader
        }

        private val VERT_300 = """
            #version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aColor;
            uniform mat4 uMvp;
            out vec3 vColor;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
                vColor = aColor;
            }
        """.trimIndent()

        private val FRAG_300 = """
            #version 300 es
            precision mediump float;
            in vec3 vColor;
            out vec4 fragColor;
            void main() { fragColor = vec4(vColor, 1.0); }
        """.trimIndent()

        private val VERT_100 = """
            attribute vec3 aPos;
            attribute vec3 aColor;
            uniform mat4 uMvp;
            varying vec3 vColor;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
                vColor = aColor;
            }
        """.trimIndent()

        private val FRAG_100 = """
            precision mediump float;
            varying vec3 vColor;
            void main() { gl_FragColor = vec4(vColor, 1.0); }
        """.trimIndent()

        private fun emptyBuffer(): FloatBuffer =
            ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    }
}
