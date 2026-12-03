package digital.lumvero.strike.render

import android.content.Context
import digital.lumvero.strike.core.gen.CompiledMap
import java.io.File
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import digital.lumvero.strike.DrawActor
import digital.lumvero.strike.DrawState
import digital.lumvero.strike.MatchSession
import digital.lumvero.strike.core.gen.PropBox
import digital.lumvero.strike.core.weapons.CamoId
import digital.lumvero.strike.core.weapons.MapId
import digital.lumvero.strike.core.weapons.HordeKind
import digital.lumvero.strike.core.weapons.PaletteId
import digital.lumvero.strike.core.weapons.PaletteTable
import digital.lumvero.strike.core.weapons.PropRole
import digital.lumvero.strike.core.weapons.Team
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.WeaponClass
import digital.lumvero.strike.core.weapons.WeaponTable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lit, textured arena. World textures are original. Weapon meshes and gunshot
 * samples are Kenney CC0 (see NOTICE). The sim is not touched from here.
 * [ASSUMPTION] Graphics quality "low" drops blob shadows and lamps. "high" keeps them.
 */
data class GrabPose(
    val name: String,
    val x: Float,
    val eyeY: Float,
    val z: Float,
    val yaw: Float,
    val pitch: Float,
    val present: Boolean = false
)

/** Debug camera tour. Writes PNGs from glReadPixels so a black compositor still yields the real frame. */
object FrameGrab {
    @Volatile var dir: File? = null
    var poses: List<GrabPose> = emptyList()
    var index: Int = 0
    var hold: Int = 0

    fun arm(dir: File) {
        this.dir = dir
        poses = emptyList()
        index = 0
        hold = 0
        File(dir, "done").delete()
    }

    fun pose(): GrabPose? = if (dir == null) null else poses.getOrNull(index)

    fun fill(map: CompiledMap) {
        if (poses.isNotEmpty()) return
        fun eye(col: Int, row: Int, yaw: Float, pitch: Float, name: String, present: Boolean = false): GrabPose {
            val floor = map.cells[row * map.width + col].floor / 1000f
            return GrabPose(name, (col + 0.5f) * 2f, floor + 1.56f, (row + 0.5f) * 2f, yaw, pitch, present)
        }
        poses = if (map.id == MapId.WERKHOF) {
            listOf(
                eye(3, 6, 14f, -5f, "spawn"),
                eye(6, 8, 22f, -6f, "mid"),
                eye(17, 9, 214f, -24f, "catwalk"),
                GrabPose("overview", 16f, 26f, 10f, 62f, -70f),
                eye(6, 8, 22f, -4f, "hip", true),
                eye(6, 8, 22f, -4f, "ads", true)
            )
        } else {
            listOf(
                eye(2, 3, 72f, -3f, "spawn"),
                GrabPose("mid", 13f, 1.62f, 9.1f, 38f, -4f),
                eye(15, 10, 214f, -9f, "catwalk"),
                GrabPose("overview", -2.2f, 18f, -2.4f, 46f, -34f)
            )
        }
    }
}

class WorldRenderer(
    private val session: MatchSession,
    private val context: Context
) : GLSurfaceView.Renderer {
    private var program = 0
    private var mvpLoc = 0
    private var modelLoc = 0
    private var tintLoc = 0
    private var emitLoc = 0
    private var alphaLoc = 0
    private var capLoc = 0
    private var skyLoc = 0
    private var camLoc = 0
    private var texLoc = 0
    private val view = FloatArray(16)
    private val proj = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val ident = FloatArray(16)
    private val skyModel = FloatArray(16)
    private val skyMvp = FloatArray(16)
    private var eyeX = 0f
    private var eyeY = 2f
    private var eyeZ = 0f
    private var doorKey = "\u0000"
    private var lastFov = -1f
    private var lastAspect = 0f
    private val floors = StreamMesh()
    private val walls = StreamMesh()
    private val crates = StreamMesh()
    private val olive = StreamMesh()
    private val blue = StreamMesh()
    private val metals = StreamMesh()
    private val lamps = StreamMesh()
    private val paint = StreamMesh()
    private val guides = StreamMesh()
    private val shade = StreamMesh()
    private val far = StreamMesh()
    private val skyMesh = StreamMesh()
    private val hudMesh = StreamMesh()
    private var hudTex = 0
    private val dynamic = StreamMesh()
    private val gun = IndexedMesh()
    private val pistol = IndexedMesh()
    private var wall = 0
    private var floor = 0
    private var crate = 0
    private var metal = 0
    private var sky = 0
    private var cloth = 0
    private var skin = 0
    private var colormap = 0
    private val walk = FloatArray(32)
    private var recoil = 0f
    private var flash = 0f
    private var sparkLife = 0f
    private var spark = FloatArray(3)
    private var seenShot = -1
    private var clock = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val version = GLES20.glGetString(GLES20.GL_VERSION) ?: ""
        program = buildProgram(version.contains("OpenGL ES 3"))
        mvpLoc = GLES20.glGetUniformLocation(program, "uMvp")
        modelLoc = GLES20.glGetUniformLocation(program, "uModel")
        tintLoc = GLES20.glGetUniformLocation(program, "uTint")
        emitLoc = GLES20.glGetUniformLocation(program, "uEmit")
        alphaLoc = GLES20.glGetUniformLocation(program, "uAlpha")
        capLoc = GLES20.glGetUniformLocation(program, "uCap")
        skyLoc = GLES20.glGetUniformLocation(program, "uSky")
        camLoc = GLES20.glGetUniformLocation(program, "uCam")
        texLoc = GLES20.glGetUniformLocation(program, "uTex")
        Matrix.setIdentityM(ident, 0)
        GLES20.glClearColor(0.36f, 0.62f, 0.92f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        floors.create(); walls.create(); crates.create(); olive.create(); blue.create(); metals.create(); lamps.create()
        paint.create(); guides.create(); shade.create(); far.create(); skyMesh.create()
        dynamic.create()
        hudMesh.create()
        skyMesh.dome()
        skyMesh.upload()
        wall = loadTex("tex/wall.png")
        floor = loadTex("tex/floor.png")
        crate = loadTex("tex/crate.png")
        metal = loadTex("tex/metal.png")
        sky = loadTex("tex/sky.png")
        cloth = loadTex("tex/cloth.png")
        skin = loadTex("tex/skin.png")
        colormap = loadTex("models/colormap.png")
        gun.load(readAsset("models/repeater.lmv"))
        pistol.load(readAsset("models/blaster.lmv"))
        doorKey = "\u0000"
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height.coerceAtLeast(1))
        lastFov = -1f
    }

    override fun onDrawFrame(gl: GL10?) {
        session.onFrameTime(System.nanoTime())
        val draw = session.drawState()
        clock += 0.016f
        if (draw.shotSerial != seenShot) {
            seenShot = draw.shotSerial
            recoil = 1f
            flash = 1f
            if (draw.spark != null) {
                spark = draw.spark
                sparkLife = 1f
            }
        }
        recoil *= 0.84f
        flash *= 0.72f
        sparkLife *= 0.9f
        val aspect = aspect()
        val poseNow = FrameGrab.pose()
        val aim = when {
            poseNow?.name == "ads" -> 1f
            else -> (draw.ads.toFloat() / draw.adsTicks.coerceAtLeast(1)).coerceIn(0f, 1f)
        }
        val fovNow = draw.fov * (1f - 0.36f * aim)
        if (fovNow != lastFov || aspect != lastAspect) {
            lastFov = fovNow
            lastAspect = aspect
            Matrix.perspectiveM(proj, 0, lastFov, aspect, 0.06f, 180f)
        }
        val doors = draw.openDoors.joinToString(",")
        if (doors != doorKey) {
            doorKey = doors
            rebuildWorld(draw)
        }
        camera(draw)
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        GLES20.glClearColor(0.36f, 0.62f, 0.92f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (program == 0) return
        GLES20.glUseProgram(program)
        GLES20.glUniform1i(texLoc, 0)
        GLES20.glUniform3f(camLoc, eyeX, eyeY, eyeZ)
        drawSky()
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        cap(1f)
        sky(0f)
        tint(0.42f, 0.46f, 0.52f, 0f, 1f)
        bind(wall); far.draw(mvpLoc, modelLoc, mvp, ident)
        tint(1f, 1f, 1f, 0f, 1f)
        cap(0.86f)
        bind(floor); floors.draw(mvpLoc, modelLoc, mvp, ident)
        cap(1f)
        decals {
            tint(0.42f, 0.40f, 0.36f, 0f, 1f)
            bind(floor); shade.draw(mvpLoc, modelLoc, mvp, ident)
            tint(0.90f, 0.88f, 0.82f, 0f, 1f)
            bind(metal); guides.draw(mvpLoc, modelLoc, mvp, ident)
            tint(0.886f, 0.341f, 0.118f, 0.15f, 1f)
            bind(metal); paint.draw(mvpLoc, modelLoc, mvp, ident)
        }
        tint(1f, 1f, 1f, 0f, 1f)
        bind(wall); walls.draw(mvpLoc, modelLoc, mvp, ident)
        tint(0.86f, 0.62f, 0.36f, 0f, 1f)
        bind(crate); crates.draw(mvpLoc, modelLoc, mvp, ident)
        tint(0.42f, 0.46f, 0.24f, 0f, 1f)
        bind(metal); olive.draw(mvpLoc, modelLoc, mvp, ident)
        tint(0.16f, 0.26f, 0.42f, 0f, 1f)
        bind(metal); blue.draw(mvpLoc, modelLoc, mvp, ident)
        tint(0.78f, 0.80f, 0.82f, 0f, 1f)
        bind(metal); metals.draw(mvpLoc, modelLoc, mvp, ident)
        tint(1f, 1f, 1f, 0f, 1f)
        if (draw.quality != "low") {
            tint(1f, 0.62f, 0.28f, 1.4f, 1f)
            bind(metal); lamps.draw(mvpLoc, modelLoc, mvp, ident)
            tint(1f, 1f, 1f, 0f, 1f)
        }
        drawActors(draw)
        tracer(draw, poseNow)
        val showGun = poseNow == null || poseNow.present
        if (showGun) drawWeapon(draw, aspect, aim)
        if (poseNow?.present == true) drawHud(draw, aim)
        grabFrame()
    }

    private fun drawSky() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        sky(1f)
        tint(1f, 1f, 1f, 0f, 1f)
        cap(1f)
        skyMesh.draw(mvpLoc, modelLoc, mvp, ident)
        sky(0f)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun sky(value: Float) {
        GLES20.glUniform1f(skyLoc, value)
    }

    private fun decals(block: () -> Unit) {
        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
        GLES20.glPolygonOffset(-1.5f, -3f)
        block()
        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
    }

    private fun tracer(draw: DrawState, pose: GrabPose?) {
        val target = draw.spark ?: if (pose?.name == "hip") floatArrayOf(eyeX + 8f, eyeY - 0.2f, eyeZ + 3f) else return
        if (draw.spark == null && pose?.name != "hip") return
        if (draw.spark != null && flash < 0.15f) return
        dynamic.clear()
        val steps = 10
        for (i in 2 until steps) {
            val t = i / steps.toFloat()
            val x = eyeX + (target[0] - eyeX) * t
            val y = eyeY + (target[1] - eyeY) * t
            val z = eyeZ + (target[2] - eyeZ) * t
            dynamic.box(x - 0.035f, y - 0.035f, z - 0.035f, x + 0.035f, y + 0.035f, z + 0.035f, 1f)
        }
        dynamic.upload()
        tint(1f, 0.72f, 0.28f, 2.4f, 1f)
        bind(metal)
        dynamic.draw(mvpLoc, modelLoc, mvp, ident)
    }

    private fun drawHud(draw: DrawState, aim: Float) {
        val vp = IntArray(4)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, vp, 0)
        val w = vp[2]
        val h = vp[3]
        if (w < 32 || h < 32) return
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val text = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        text.color = android.graphics.Color.rgb(232, 228, 218)
        text.textSize = h * 0.045f
        text.typeface = android.graphics.Typeface.DEFAULT_BOLD
        fill.color = android.graphics.Color.argb(150, 16, 17, 20)
        val pill = android.graphics.RectF(w * 0.38f, h * 0.04f, w * 0.62f, h * 0.11f)
        canvas.drawRoundRect(pill, 28f, 28f, fill)
        text.textAlign = android.graphics.Paint.Align.CENTER
        canvas.drawText("${draw.health}    ${draw.ammo} / ${draw.reserve}", w * 0.5f, h * 0.09f, text)
        val aimLabel = if (aim > 0.5f) "ZIEL" else "HUFTE"
        text.textSize = h * 0.03f
        canvas.drawText(aimLabel, w * 0.5f, h * 0.15f, text)
        fill.style = android.graphics.Paint.Style.STROKE
        fill.strokeWidth = 3f
        fill.color = android.graphics.Color.argb(220, 232, 228, 218)
        val cx = w * 0.5f
        val cy = h * 0.5f
        canvas.drawLine(cx - 18f, cy, cx - 6f, cy, fill)
        canvas.drawLine(cx + 6f, cy, cx + 18f, cy, fill)
        canvas.drawLine(cx, cy - 18f, cx, cy - 6f, fill)
        canvas.drawLine(cx, cy + 6f, cx, cy + 18f, fill)
        fill.style = android.graphics.Paint.Style.FILL
        fill.color = android.graphics.Color.argb(140, 16, 17, 20)
        val labels = arrayOf("ZIEL", "DUCK", "NUTZ", "LAD", "FEUER")
        text.textSize = h * 0.022f
        for (i in labels.indices) {
            val by = h * (0.42f + i * 0.1f)
            canvas.drawCircle(w * 0.93f, by, if (i == 4) h * 0.045f else h * 0.032f, fill)
            canvas.drawText(labels[i], w * 0.93f, by + h * 0.008f, text)
        }
        fill.color = android.graphics.Color.argb(90, 16, 17, 20)
        canvas.drawCircle(w * 0.08f, h * 0.82f, h * 0.07f, fill)
        if (hudTex == 0) {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            hudTex = ids[0]
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, hudTex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        if (hudMesh.tris == 0) {
            hudMesh.screen()
            hudMesh.upload()
        }
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        sky(0f)
        cap(1f)
        tint(1f, 1f, 1f, 4f, 1f)
        bind(hudTex)
        hudMesh.draw(mvpLoc, modelLoc, ident, ident)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawWeapon(draw: DrawState, aspect: Float, aim: Float) {
        val eye = draw.actors.getOrNull(0)
        if (eye != null && !eye.alive && FrameGrab.pose() == null) return
        val stats = WeaponTable.stats(digital.lumvero.strike.core.weapons.WeaponId.from(draw.weaponRaw))
        val klass = stats.klass
        val mesh = if (klass == WeaponClass.PISTOL || klass == WeaponClass.KNIFE) pistol else gun
        if (mesh.count == 0) return
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        val vmProj = FloatArray(16)
        val vmView = FloatArray(16)
        val vmModel = FloatArray(16)
        val vmMvp = FloatArray(16)
        val viewFov = 42f - aim * 8f
        Matrix.perspectiveM(vmProj, 0, viewFov, aspect, 0.02f, 8f)
        Matrix.setLookAtM(vmView, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
        val kick = recoil
        val sway = if (draw.reduced) 0f else sin(clock * 1.7f) * 0.012f
        val bob = if (draw.reduced) 0f else sin(clock * 3.1f) * 0.008f
        val reloadT = if (draw.reloadTicks <= 0 || draw.reload <= 0) 0f
            else 1f - draw.reload.toFloat() / draw.reloadTicks.toFloat()
        val dip = if (reloadT <= 0f) 0f else sin(reloadT * Math.PI.toFloat()) * 0.22f
        val side = if (klass == WeaponClass.PISTOL) 0.18f else if (klass == WeaponClass.SMG) 0.14f else 0.16f
        Matrix.setIdentityM(vmModel, 0)
        Matrix.translateM(
            vmModel, 0,
            (side + sway) * (1f - aim * 0.55f),
            -0.08f - kick * 0.03f - dip + bob + aim * 0.02f,
            -0.42f + kick * 0.04f
        )
        Matrix.rotateM(vmModel, 0, -8f - kick * 16f + dip * 40f, 1f, 0f, 0f)
        Matrix.rotateM(vmModel, 0, 180f + sway * 30f, 0f, 1f, 0f)
        val scale = when (klass) {
            WeaponClass.PISTOL -> 0.2f
            WeaponClass.SMG -> 0.22f
            else -> 0.26f
        }
        Matrix.scaleM(vmModel, 0, scale, scale, scale)
        val tmp = FloatArray(16)
        Matrix.multiplyMM(tmp, 0, vmView, 0, vmModel, 0)
        Matrix.multiplyMM(vmMvp, 0, vmProj, 0, tmp, 0)
        val camo = when (draw.camo) {
            CamoId.FROST -> floatArrayOf(0.75f, 0.85f, 1f)
            CamoId.EMBER -> floatArrayOf(1f, 0.72f, 0.45f)
            CamoId.HAZARD -> floatArrayOf(1f, 0.62f, 0.35f)
            CamoId.BONE -> floatArrayOf(0.95f, 0.93f, 0.88f)
        }
        bind(colormap)
        tint(camo[0], camo[1], camo[2], 0f, 1f)
        mesh.draw(mvpLoc, modelLoc, vmMvp, vmModel)
        dynamic.clear()
        dynamic.box(0.04f, -0.06f, -0.12f, 0.14f, 0.02f, -0.02f, 0.3f)
        dynamic.box(0.0f, -0.02f, -0.08f, 0.08f, 0.04f, 0.0f, 0.25f)
        dynamic.upload()
        bind(skin)
        tint(0.78f, 0.64f, 0.5f, 0f, 1f)
        dynamic.draw(mvpLoc, modelLoc, vmMvp, ident)
        if (flash > 0.15f) {
            dynamic.clear()
            dynamic.box(0.12f, -0.16f, -0.78f, 0.22f, -0.08f, -0.62f, 1f)
            dynamic.upload()
            tint(1f, 0.85f, 0.45f, 2.5f * flash, 1f)
            bind(metal)
            dynamic.draw(mvpLoc, modelLoc, vmMvp, ident)
        }
    }

    private fun rebuildWorld(draw: DrawState) {
        floors.clear(); walls.clear(); crates.clear(); olive.clear(); blue.clear(); metals.clear(); lamps.clear()
        paint.clear(); guides.clear(); shade.clear(); far.clear()
        skyline()
        val span = session.sim.map
        floors.box(-6f, -0.45f, -6f, span.width * 2f + 6f, -0.004f, span.height * 2f + 6f, 2.2f)
        for (prop in span.props) {
            if (prop.doorCell >= 0 && draw.openDoors.contains(prop.doorCell)) continue
            when (prop.role) {
                PropRole.FLOOR, PropRole.RAMP -> floors.boxMm(prop)
                PropRole.WALL -> facade(prop)
                PropRole.DOOR -> metals.boxMm(prop)
                PropRole.CRATE -> cover(prop)
                PropRole.LOW -> sandbags(prop)
                PropRole.PILASTER -> Unit
            }
        }
        dressSlice()
        floors.upload(); walls.upload(); crates.upload(); olive.upload(); blue.upload(); metals.upload(); lamps.upload()
        paint.upload(); guides.upload(); shade.upload(); far.upload()
    }

    private fun skyline() {
        val blocks = arrayOf(
            floatArrayOf(-28f, 0f, 6f, -14f, 11f, 18f),
            floatArrayOf(-22f, 0f, 22f, -10f, 16f, 36f),
            floatArrayOf(8f, 0f, -22f, 20f, 9f, -8f),
            floatArrayOf(28f, 0f, -18f, 40f, 13f, -6f),
            floatArrayOf(52f, 0f, 4f, 66f, 12f, 16f),
            floatArrayOf(50f, 0f, 22f, 64f, 18f, 38f),
            floatArrayOf(10f, 0f, 46f, 24f, 8f, 58f),
            floatArrayOf(-6f, 0f, 48f, 12f, 7f, 60f)
        )
        for (b in blocks) far.box(b[0], b[1], b[2], b[3], b[4], b[5], 8f)
    }

    private fun facade(prop: PropBox) {
        val x0 = prop.minX / 1000f
        val z0 = prop.minY / 1000f
        val x1 = prop.maxX / 1000f
        val z1 = prop.maxY / 1000f
        val y0 = prop.minZ / 1000f
        val y1 = prop.maxZ / 1000f
        walls.box(x0, y0, z0, x1, y1, z1, 2.4f)
        val partial = y0 > 0.25f || (y1 - y0) < 2.2f
        if (!partial) {
            metals.box(x0 - 0.05f, y1 - 0.1f, z0 - 0.05f, x1 + 0.05f, y1 + 0.06f, z1 + 0.05f, 0.45f)
            walls.box(x0 - 0.03f, y0, z0 - 0.03f, x1 + 0.03f, y0 + 0.18f, z1 + 0.03f, 1.2f)
            if ((x0.toInt() + z0.toInt()) % 2 == 0) {
                metals.box(x0 - 0.04f, y0, z0 - 0.04f, x0 + 0.1f, y1, z0 + 0.1f, 0.25f)
            }
            if ((x0.toInt() * 3 + z0.toInt()) % 5 == 0) {
                metals.box(x1 - 0.14f, y0 + 0.2f, z0 - 0.1f, x1 - 0.02f, y1 + 0.04f, z0 + 0.02f, 0.2f)
                metals.box(x0 + 0.2f, y1 - 0.02f, z0 - 0.08f, x1 - 0.1f, y1 + 0.08f, z0 + 0.02f, 0.25f)
            }
        } else if (y0 > 1.5f) {
            metals.box(x0 - 0.04f, y0 - 0.05f, z0 - 0.04f, x1 + 0.04f, y0 + 0.08f, z1 + 0.04f, 0.3f)
        } else if (y1 in 0.7f..1.4f) {
            metals.box(x0 - 0.03f, y1 - 0.04f, z0 - 0.05f, x1 + 0.03f, y1 + 0.05f, z1 + 0.05f, 0.3f)
        }
    }

    private fun cover(prop: PropBox) {
        val x0 = prop.minX / 1000f
        val z0 = prop.minY / 1000f
        val x1 = prop.maxX / 1000f
        val z1 = prop.maxY / 1000f
        val y0 = prop.minZ / 1000f
        val kind = ((x0.toInt() * 3) + z0.toInt()) % 5
        when (kind) {
            0 -> {
                crates.box(x0 + 0.12f, y0, z0 + 0.16f, x1 - 0.12f, y0 + 1.05f, z1 - 0.16f, 0.7f)
                metals.box(x0 + 0.08f, y0, z0 + 0.12f, x0 + 0.22f, y0 + 1.05f, z0 + 0.28f, 0.2f)
                metals.box(x1 - 0.22f, y0, z0 + 0.12f, x1 - 0.08f, y0 + 1.05f, z0 + 0.28f, 0.2f)
                metals.box(x0 + 0.08f, y0, z1 - 0.28f, x0 + 0.22f, y0 + 1.05f, z1 - 0.12f, 0.2f)
                metals.box(x1 - 0.22f, y0, z1 - 0.28f, x1 - 0.08f, y0 + 1.05f, z1 - 0.12f, 0.2f)
            }
            1 -> {
                crates.box(x0 + 0.15f, y0, z0 + 0.2f, x1 - 0.15f, y0 + 0.72f, z1 - 0.15f, 0.7f)
                crates.box(x0 + 0.4f, y0 + 0.72f, z0 + 0.45f, x1 - 0.35f, y0 + 1.28f, z1 - 0.4f, 0.55f)
                metals.box(x0 + 0.12f, y0, z0 + 0.16f, x0 + 0.22f, y0 + 0.72f, z0 + 0.28f, 0.2f)
                metals.box(x1 - 0.22f, y0, z1 - 0.28f, x1 - 0.12f, y0 + 0.72f, z1 - 0.16f, 0.2f)
            }
            2 -> {
                olive.box(x0 + 0.22f, y0, z0 + 0.32f, x0 + 0.82f, y0 + 0.95f, z0 + 0.92f, 0.35f)
                olive.box(x0 + 1.05f, y0, z0 + 0.48f, x1 - 0.18f, y0 + 1.05f, z0 + 1.12f, 0.35f)
                olive.box(x0 + 0.55f, y0, z0 + 1.15f, x0 + 1.15f, y0 + 0.8f, z1 - 0.18f, 0.35f)
                metals.box(x0 + 0.28f, y0 + 0.9f, z0 + 0.38f, x0 + 0.76f, y0 + 1.0f, z0 + 0.86f, 0.2f)
            }
            3 -> {
                walls.box(x0 + 0.12f, y0, z0 + 0.28f, x1 - 0.12f, y0 + 0.95f, z1 - 0.22f, 0.8f)
                walls.box(x0 + 0.28f, y0 + 0.95f, z0 + 0.48f, x0 + 1.2f, y0 + 1.25f, z0 + 1.15f, 0.5f)
            }
            else -> {
                blue.box(x0 + 0.1f, y0, z0 + 0.14f, x1 - 0.1f, y0 + 1.35f, z1 - 0.14f, 0.8f)
                metals.box(x0 + 0.1f, y0 + 0.42f, z0 + 0.1f, x1 - 0.1f, y0 + 0.54f, z1 - 0.1f, 0.3f)
                metals.box(x0 + 0.1f, y0 + 0.95f, z0 + 0.1f, x1 - 0.1f, y0 + 1.06f, z1 - 0.1f, 0.3f)
            }
        }
    }

    private fun sandbags(prop: PropBox) {
        val x0 = prop.minX / 1000f
        val z0 = prop.minY / 1000f
        val y0 = prop.minZ / 1000f
        walls.box(x0 + 0.15f, y0, z0 + 0.45f, x0 + 0.85f, y0 + 0.55f, z0 + 1.15f, 0.4f)
        walls.box(x0 + 0.7f, y0, z0 + 0.7f, x0 + 1.45f, y0 + 0.7f, z0 + 1.4f, 0.4f)
        walls.box(x0 + 1.2f, y0, z0 + 0.4f, x0 + 1.9f, y0 + 0.5f, z0 + 1.05f, 0.4f)
        walls.box(x0 + 0.4f, y0 + 0.55f, z0 + 0.6f, x0 + 1.1f, y0 + 0.95f, z0 + 1.2f, 0.35f)
    }

    /** Render-only dressing. Does not move a sim cell, so the golden trace stays put. */
    private fun dressSlice() {
        val map = session.sim.map
        if (map.id == MapId.WERKHOF) {
            dressWerkhof()
            return
        }
        if (map.id != MapId.LANGHOF) return
        val rows = digital.lumvero.strike.core.gen.MapLibrary.langhof.rows
        for (row in rows.indices) {
            val line = rows[row]
            for (col in line.indices) {
                val ch = line[col]
                if (ch == '#' || ch == 'c' || ch == 'w') continue
                val floor = map.cells[row * map.width + col].floor / 1000f
                val x0 = col * 2f
                val z0 = row * 2f
                val y = floor + 0.03f
                if (col == 2 || col == 8 || col == 14) {
                    guides.box(x0 + 0.82f, y, z0 + 0.15f, x0 + 1.18f, y + 0.012f, z0 + 1.85f, 1f)
                }
                if (row == 4 || row == 10) {
                    paint.box(x0 + 0.1f, y + 0.01f, z0 + 0.55f, x0 + 1.9f, y + 0.03f, z0 + 0.75f, 1f)
                    paint.box(x0 + 0.1f, y + 0.01f, z0 + 1.25f, x0 + 1.9f, y + 0.03f, z0 + 1.45f, 1f)
                }
                val cx = x0 + 1f
                val cz = z0 + 1f
                when (ch) {
                    '+' -> {
                        metals.box(cx - 0.08f, floor, cz - 0.08f, cx + 0.08f, floor + 2.6f, cz + 0.08f, 1f)
                        paint.box(cx - 0.28f, floor + 2.25f, cz - 0.04f, cx + 0.28f, floor + 2.7f, cz + 0.06f, 1f)
                    }
                    'a', 'b' -> paint.box(cx - 0.45f, floor + 1.1f, cz - 0.04f, cx + 0.45f, floor + 1.7f, cz + 0.06f, 1f)
                    'K' -> {
                        metals.box(x0, floor + 0.95f, z0, x0 + 2f, floor + 1.02f, z0 + 0.08f, 1f)
                        metals.box(x0, floor + 0.55f, z0, x0 + 2f, floor + 0.62f, z0 + 0.08f, 1f)
                        metals.box(x0 + 0.1f, floor, z0, x0 + 0.2f, floor + 1.02f, z0 + 0.1f, 1f)
                        metals.box(x0 + 1.7f, floor, z0, x0 + 1.85f, floor + 1.02f, z0 + 0.1f, 1f)
                    }
                    '1', '2', '3', '4', '5', '6' -> {
                        paint.box(x0 + 0.15f, y, z0 + 1.7f, x0 + 1.85f, y + 0.02f, z0 + 1.9f, 1f)
                        metals.box(x0, floor + 0.9f, z0 + 1.85f, x0 + 0.08f, floor + 0.96f, z0 + 2f, 1f)
                    }
                }
            }
        }
        metals.box(10.15f, 3.2f, 10.15f, 12.15f, 6.1f, 12.2f, 1.2f)
        metals.box(10.4f, 6.1f, 10.4f, 11.9f, 6.45f, 11.95f, 1f)
        metals.box(11.0f, 6.45f, 11.0f, 11.2f, 7.4f, 11.25f, 0.3f)
    }

    /** Render-only marks for Werkhof. The boxes that stop a bullet come from the sim. */
    private fun dressWerkhof() {
        val map = session.sim.map
        val rows = digital.lumvero.strike.core.gen.MapLibrary.werkhof.rows
        for (row in rows.indices) {
            val line = rows[row]
            for (col in line.indices) {
                val ch = line[col]
                val floor = map.cells[row * map.width + col].floor / 1000f
                val x0 = col * 2f
                val z0 = row * 2f
                val y = floor + 0.004f
                val cx = x0 + 1f
                val cz = z0 + 1f
                if (ch !in "#cwMH" && (col == 3 || col == 8 || col == 13)) {
                    guides.box(x0 + 0.88f, y, z0 + 0.25f, x0 + 1.12f, y + 0.006f, z0 + 1.75f, 1f)
                }
                if ((row == 6 || row == 11) && ch !in "#cwMH") {
                    paint.box(x0 + 0.15f, y, z0 + 0.48f, x0 + 1.85f, y + 0.006f, z0 + 0.62f, 1f)
                    paint.box(x0 + 0.15f, y, z0 + 1.38f, x0 + 1.85f, y + 0.006f, z0 + 1.52f, 1f)
                }
                if (ch !in "#cwMH" && (col * 5 + row * 3) % 11 == 0) {
                    shade.box(x0 + 0.45f, y, z0 + 0.55f, x0 + 0.95f, y + 0.004f, z0 + 0.95f, 1f)
                }
                if (ch !in "#cwMH" && (col * 2 + row) % 9 == 2) {
                    shade.box(x0 + 0.7f, y, z0 + 0.25f, x0 + 0.76f, y + 0.004f, z0 + 1.2f, 1f)
                }
                when (ch) {
                    '+' -> {
                        metals.box(cx - 0.08f, floor, cz - 0.08f, cx + 0.08f, floor + 3.1f, cz + 0.08f, 1f)
                        paint.box(cx - 0.42f, floor + 2.55f, cz - 0.05f, cx + 0.42f, floor + 3.05f, cz + 0.05f, 1f)
                        guides.box(cx - 0.05f, floor + 2.55f, cz - 0.42f, cx + 0.05f, floor + 3.05f, cz + 0.42f, 1f)
                    }
                    'H' -> {
                        metals.box(x0, 1.02f, z0, x0 + 0.1f, 2.2f, z0 + 2f, 0.3f)
                        metals.box(x0 + 1.9f, 1.02f, z0, x0 + 2f, 2.2f, z0 + 2f, 0.3f)
                        metals.box(x0, 1.0f, z0, x0 + 2f, 1.1f, z0 + 2f, 0.3f)
                        metals.box(x0, 2.12f, z0, x0 + 2f, 2.28f, z0 + 2f, 0.3f)
                    }
                    'd' -> {
                        metals.box(x0 - 0.04f, 0f, z0 - 0.04f, x0 + 0.1f, 2.35f, z0 + 2.04f, 0.3f)
                        metals.box(x0 + 1.9f, 0f, z0 - 0.04f, x0 + 2.04f, 2.35f, z0 + 2.04f, 0.3f)
                        metals.box(x0, 2.2f, z0 - 0.04f, x0 + 2f, 2.4f, z0 + 2.04f, 0.3f)
                    }
                    'K' -> {
                        metals.box(x0, floor + 0.9f, z0, x0 + 2f, floor + 0.98f, z0 + 0.08f, 1f)
                        metals.box(x0, floor + 0.48f, z0, x0 + 2f, floor + 0.56f, z0 + 0.08f, 1f)
                        metals.box(x0 + 0.08f, floor, z0, x0 + 0.16f, floor + 0.98f, z0 + 0.1f, 1f)
                        metals.box(x0 + 1.84f, floor, z0, x0 + 1.92f, floor + 0.98f, z0 + 0.1f, 1f)
                    }
                    '1', '2', '3', '4', '5', '6' -> {
                        paint.box(x0 + 0.2f, y, z0 + 1.6f, x0 + 1.8f, y + 0.006f, z0 + 1.74f, 1f)
                    }
                }
            }
        }
        lampPost(11.2f, 15.6f, 0f)
        lampPost(19.4f, 15.2f, 0f)
        lampPost(27f, 23f, 0f)
        lampPost(17f, 23.2f, 0f)
        spool(5.3f, 16.6f, 0f)
        spool(22.4f, 18.7f, 0f)
        metals.box(12.15f, 2.6f, 6.15f, 14.35f, 4.35f, 8.35f, 1.1f)
        metals.box(12.5f, 4.35f, 6.5f, 14.0f, 4.7f, 8.0f, 0.8f)
        metals.box(13.05f, 4.7f, 7.1f, 13.3f, 5.55f, 7.35f, 0.3f)
    }

    private fun lampPost(x: Float, z: Float, floor: Float) {
        metals.box(x - 0.05f, floor, z - 0.05f, x + 0.05f, floor + 3.15f, z + 0.05f, 0.2f)
        metals.box(x - 0.04f, floor + 3.02f, z - 0.04f, x + 0.48f, floor + 3.1f, z + 0.04f, 0.2f)
        lamps.box(x + 0.22f, floor + 2.9f, z - 0.1f, x + 0.48f, floor + 3.02f, z + 0.1f, 0.3f)
    }

    private fun spool(x: Float, z: Float, floor: Float) {
        olive.box(x, floor, z, x + 0.7f, floor + 0.7f, z + 0.28f, 0.3f)
        metals.box(x - 0.06f, floor + 0.08f, z - 0.04f, x + 0.76f, floor + 0.62f, z + 0.32f, 0.25f)
    }

    private fun drawActors(draw: DrawState) {
        val palette = PaletteId.from(session.settings.palette)
        val nord = PaletteTable.nord(palette)
        val sued = PaletteTable.sued(palette)
        val shadows = draw.quality != "low"
        for (index in draw.actors.indices) {
            val actor = draw.actors[index]
            if (actor.human && actor.alive) continue
            val moving = index < lastPos.size && distance(lastPos[index], actor) > 0.012f
            if (index < walk.size) {
                walk[index] = if (moving && actor.alive) walk[index] + 0.22f else walk[index] * 0.85f
            }
            val rgb = when {
                actor.horde != null -> Triple(90, 130, 70)
                actor.team == Team.NORDLICHT -> Triple(nord.r, nord.g, nord.b)
                else -> Triple(sued.r, sued.g, sued.b)
            }
            dynamic.clear()
            if (shadows && actor.alive) {
                val y = actor.feet + 0.03f
                dynamic.box(actor.x - 0.42f, y, actor.y - 0.3f, actor.x + 0.42f, y + 0.025f, actor.y + 0.3f, 1f)
            }
            soldier(actor, if (index < walk.size) walk[index] else 0f)
            dynamic.upload()
            bind(cloth)
            tint(rgb.first / 255f, rgb.second / 255f, rgb.third / 255f, 0f, if (shadows && actor.alive) 1f else 1f)
            dynamic.draw(mvpLoc, modelLoc, mvp, ident)
        }
        remember(draw.actors)
        if (sparkLife > 0.25f) {
            dynamic.clear()
            dynamic.box(spark[0] - 0.06f, spark[1] - 0.04f, spark[2] - 0.06f, spark[0] + 0.06f, spark[1] + 0.12f, spark[2] + 0.06f, 1f)
            dynamic.upload()
            bind(metal)
            tint(1f, 0.8f, 0.35f, 2f, 1f)
            dynamic.draw(mvpLoc, modelLoc, mvp, ident)
        }
    }

    private val lastPos = ArrayList<DrawActor>()

    private fun remember(actors: List<DrawActor>) {
        lastPos.clear()
        lastPos.addAll(actors)
    }

    private fun distance(a: DrawActor, b: DrawActor): Float {
        val dx = a.x - b.x
        val dz = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dz * dz)
    }

    private fun soldier(actor: DrawActor, phase: Float) {
        val yaw = Math.toRadians(actor.yaw.toDouble())
        val fx = cos(yaw).toFloat()
        val fz = sin(yaw).toFloat()
        val rx = -fz
        val rz = fx
        val baseY = if (actor.alive) actor.feet else actor.feet + 0.2f
        val stand = if (actor.crouch || !actor.alive) 0.62f else 1f
        val swing = if (actor.alive) sin(phase) else 0f
        fun put(lx: Float, ly: Float, lz: Float, sx: Float, sy: Float, sz: Float, uScale: Float) {
            val ox = actor.x + rx * lx + fx * lz
            val oy = baseY + ly * stand
            val oz = actor.y + rz * lx + fz * lz
            val hx = sx
            val hy = sy * stand
            val hz = sz
            // axis-aligned in world after yaw: approximate by expanding along right/forward
            val minX = ox - kotlin.math.abs(rx) * hx - kotlin.math.abs(fx) * hz
            val maxX = ox + kotlin.math.abs(rx) * hx + kotlin.math.abs(fx) * hz
            val minZ = oz - kotlin.math.abs(rz) * hx - kotlin.math.abs(fz) * hz
            val maxZ = oz + kotlin.math.abs(rz) * hx + kotlin.math.abs(fz) * hz
            dynamic.box(minX, oy - hy, minZ, maxX, oy + hy, maxZ, uScale)
        }
        if (!actor.alive) {
            put(0f, 0.15f, 0.35f, 0.22f, 0.12f, 0.7f, 1f)
            return
        }
        val leg = swing * 0.16f
        put(-0.09f, 0.42f, leg, 0.07f, 0.42f, 0.07f, 1f)
        put(0.09f, 0.42f, -leg, 0.07f, 0.42f, 0.07f, 1f)
        put(0f, 0.98f, 0f, 0.2f, 0.28f, 0.12f, 1f)
        put(0f, 1.32f, 0.02f, 0.11f, 0.12f, 0.11f, 0.5f)
        // helmet
        val helm = if (actor.team == Team.NORDLICHT) 0.13f else 0.15f
        put(0f, 1.46f, 0f, helm, 0.08f, helm, 1f)
        // eyes
        put(0.05f, 1.34f, 0.1f, 0.02f, 0.015f, 0.01f, 0.2f)
        put(-0.05f, 1.34f, 0.1f, 0.02f, 0.015f, 0.01f, 0.2f)
        // arms
        put(-0.28f, 1.05f, swing * 0.08f, 0.06f, 0.22f, 0.06f, 1f)
        put(0.28f, 1.02f, 0.12f, 0.06f, 0.2f, 0.06f, 1f)
        // rifle
        put(0.16f, 1.05f, 0.28f, 0.04f, 0.04f, 0.28f, 0.4f)
        put(0f, 1.05f, 0.13f, 0.1f, 0.08f, 0.03f, 1f)
    }

    private fun camera(draw: DrawState) {
        val pose = FrameGrab.pose()
        if (pose != null) {
            val yaw = Math.toRadians(pose.yaw.toDouble())
            val pitch = Math.toRadians(pose.pitch.toDouble())
            val fx = cos(yaw).toFloat() * cos(pitch).toFloat()
            val fz = sin(yaw).toFloat() * cos(pitch).toFloat()
            val fy = sin(pitch).toFloat()
            eyeX = pose.x
            eyeY = pose.eyeY
            eyeZ = pose.z
            Matrix.setLookAtM(view, 0, pose.x, pose.eyeY, pose.z, pose.x + fx, pose.eyeY + fy, pose.z + fz, 0f, 1f, 0f)
            return
        }
        val eye = draw.actors.getOrNull(draw.eyeActor)
        val yawDeg = eye?.yaw ?: 0f
        val pitchDeg = (draw.pitch / 65536f) * 360f
        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble())
        val cosP = cos(pitch).toFloat()
        val fx = cos(yaw).toFloat() * cosP
        val fy = sin(yaw).toFloat() * cosP
        val fz = sin(pitch).toFloat()
        val lean = ((eye?.lean ?: 0) / 1000f).coerceIn(-1f, 1f) * 0.28f
        val rx = -sin(yaw).toFloat()
        val rz = cos(yaw).toFloat()
        val ex = (eye?.x ?: 2f) + rx * lean
        val ez = (eye?.y ?: 2f) + rz * lean
        val stand = if (eye?.crouch == true) Tuning.crouchEye else Tuning.standEye
        val ey = (eye?.feet ?: 0f) + stand / 1000f + if (eye?.alive == false) 0.9f else 0f
        eyeX = ex
        eyeY = ey
        eyeZ = ez
        Matrix.setLookAtM(view, 0, ex, ey, ez, ex + fx, ey + fz, ez + fy, 0f, 1f, 0f)
    }

    private fun grabFrame() {
        val dir = FrameGrab.dir ?: return
        if (FrameGrab.poses.isEmpty()) FrameGrab.fill(session.sim.map)
        val pose = FrameGrab.pose() ?: run {
            if (!File(dir, "done").exists()) File(dir, "done").writeText("ok")
            return
        }
        if (FrameGrab.hold < 12) {
            FrameGrab.hold++
            return
        }
        val vp = IntArray(4)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, vp, 0)
        val w = vp[2]
        val h = vp[3]
        if (w < 32 || h < 32) return
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = ((h - 1 - y) * w + x)
                val s = (y * w + x) * 4
                val r = buf.get(s).toInt() and 255
                val g = buf.get(s + 1).toInt() and 255
                val b = buf.get(s + 2).toInt() and 255
                val a = buf.get(s + 3).toInt() and 255
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val bmp = android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888)
        File(dir, pose.name + ".png").outputStream().use {
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        bmp.recycle()
        FrameGrab.index++
        FrameGrab.hold = 0
        if (FrameGrab.pose() == null) File(dir, "done").writeText("ok")
    }

    private fun aspect(): Float {
        val viewport = IntArray(4)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, viewport, 0)
        return viewport[2].toFloat() / viewport[3].coerceAtLeast(1).toFloat()
    }

    private fun bind(tex: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
    }

    private fun tint(r: Float, g: Float, b: Float, emit: Float, alpha: Float) {
        GLES20.glUniform3f(tintLoc, r, g, b)
        GLES20.glUniform1f(emitLoc, emit)
        GLES20.glUniform1f(alphaLoc, alpha)
    }

    private fun cap(value: Float) {
        GLES20.glUniform1f(capLoc, value)
    }

    private fun loadTex(path: String): Int {
        val bmp = android.graphics.BitmapFactory.decodeStream(context.assets.open(path)) ?: return 0
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bmp.recycle()
        return ids[0]
    }

    private fun readAsset(path: String): ByteArray = context.assets.open(path).use { it.readBytes() }

    private class StreamMesh {
        private var data = FloatArray(8192)
        private var countFloats = 0
        private var vbo = 0
        var tris = 0
            private set
        private var direct: FloatBuffer = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fun create() {
            val ids = IntArray(1)
            GLES20.glGenBuffers(1, ids, 0)
            vbo = ids[0]
        }

        fun delete() {
            if (vbo != 0) GLES20.glDeleteBuffers(1, intArrayOf(vbo), 0)
            vbo = 0
        }

        fun clear() { countFloats = 0 }

        private fun add(v: Float) {
            if (countFloats == data.size) data = data.copyOf(data.size * 2)
            data[countFloats++] = v
        }

        fun box(minX: Float, minY: Float, minZ: Float, maxX: Float, maxY: Float, maxZ: Float, tile: Float) {
            val s = tile.coerceAtLeast(0.05f)
            quad(minX, maxY, minZ, minX / s, minZ / s, maxX, maxY, minZ, maxX / s, minZ / s, maxX, maxY, maxZ, maxX / s, maxZ / s, minX, maxY, maxZ, minX / s, maxZ / s, 0f, 1f, 0f)
            quad(minX, minY, maxZ, minX / s, maxZ / s, maxX, minY, maxZ, maxX / s, maxZ / s, maxX, minY, minZ, maxX / s, minZ / s, minX, minY, minZ, minX / s, minZ / s, 0f, -1f, 0f)
            quad(minX, minY, maxZ, minX / s, minY / s, maxX, minY, maxZ, maxX / s, minY / s, maxX, maxY, maxZ, maxX / s, maxY / s, minX, maxY, maxZ, minX / s, maxY / s, 0f, 0f, 1f)
            quad(maxX, minY, minZ, maxX / s, minY / s, minX, minY, minZ, minX / s, minY / s, minX, maxY, minZ, minX / s, maxY / s, maxX, maxY, minZ, maxX / s, maxY / s, 0f, 0f, -1f)
            quad(maxX, minY, maxZ, maxZ / s, minY / s, maxX, minY, minZ, minZ / s, minY / s, maxX, maxY, minZ, minZ / s, maxY / s, maxX, maxY, maxZ, maxZ / s, maxY / s, 1f, 0f, 0f)
            quad(minX, minY, minZ, minZ / s, minY / s, minX, minY, maxZ, maxZ / s, minY / s, minX, maxY, maxZ, maxZ / s, maxY / s, minX, maxY, minZ, minZ / s, maxY / s, -1f, 0f, 0f)
        }

        fun screen() {
            clear()
            vert(-1f, -1f, 0f, 0f, 0f, 1f, 0f, 1f)
            vert(1f, -1f, 0f, 0f, 0f, 1f, 1f, 1f)
            vert(1f, 1f, 0f, 0f, 0f, 1f, 1f, 0f)
            vert(-1f, -1f, 0f, 0f, 0f, 1f, 0f, 1f)
            vert(1f, 1f, 0f, 0f, 0f, 1f, 1f, 0f)
            vert(-1f, 1f, 0f, 0f, 0f, 1f, 0f, 0f)
        }

        fun dome() {
            val rings = 14
            val segs = 28
            val radius = 90f
            val cx = 20f
            val cy = 6f
            val cz = 16f
            for (lat in 0 until rings) {
                val t0 = -0.15f + lat / rings.toFloat() * 1.15f
                val t1 = -0.15f + (lat + 1) / rings.toFloat() * 1.15f
                val y0 = kotlin.math.sin(t0 * Math.PI.toFloat() / 2f)
                val y1 = kotlin.math.sin(t1 * Math.PI.toFloat() / 2f)
                val r0 = kotlin.math.cos(t0 * Math.PI.toFloat() / 2f)
                val r1 = kotlin.math.cos(t1 * Math.PI.toFloat() / 2f)
                for (s in 0 until segs) {
                    val a0 = s / segs.toFloat() * Math.PI.toFloat() * 2f
                    val a1 = (s + 1) / segs.toFloat() * Math.PI.toFloat() * 2f
                    fun place(rad: Float, y: Float, a: Float): FloatArray {
                        val nx = kotlin.math.cos(a) * rad
                        val ny = y
                        val nz = kotlin.math.sin(a) * rad
                        return floatArrayOf(cx + nx * radius, cy + ny * radius, cz + nz * radius, nx, ny, nz)
                    }
                    val p00 = place(r0, y0, a0)
                    val p10 = place(r0, y0, a1)
                    val p01 = place(r1, y1, a0)
                    val p11 = place(r1, y1, a1)
                    vert(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5], 0f, 0f)
                    vert(p10[0], p10[1], p10[2], p10[3], p10[4], p10[5], 0f, 0f)
                    vert(p11[0], p11[1], p11[2], p11[3], p11[4], p11[5], 0f, 0f)
                    vert(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5], 0f, 0f)
                    vert(p11[0], p11[1], p11[2], p11[3], p11[4], p11[5], 0f, 0f)
                    vert(p01[0], p01[1], p01[2], p01[3], p01[4], p01[5], 0f, 0f)
                }
            }
        }

        fun boxMm(prop: PropBox) {
            box(
                prop.minX / 1000f, prop.minZ / 1000f, prop.minY / 1000f,
                prop.maxX / 1000f, prop.maxZ / 1000f, prop.maxY / 1000f,
                2f
            )
        }

        private fun quad(
            x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
            x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
            x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
            x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            vert(x0, y0, z0, nx, ny, nz, u0, v0)
            vert(x1, y1, z1, nx, ny, nz, u1, v1)
            vert(x2, y2, z2, nx, ny, nz, u2, v2)
            vert(x0, y0, z0, nx, ny, nz, u0, v0)
            vert(x2, y2, z2, nx, ny, nz, u2, v2)
            vert(x3, y3, z3, nx, ny, nz, u3, v3)
        }

        private fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
            add(x); add(y); add(z); add(nx); add(ny); add(nz); add(u); add(v)
        }

        fun upload() {
            tris = countFloats / 8
            if (tris == 0) return
            if (direct.capacity() < countFloats) {
                direct = ByteBuffer.allocateDirect(countFloats * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            }
            direct.clear()
            direct.put(data, 0, countFloats)
            direct.position(0)
            direct.limit(countFloats)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, countFloats * 4, direct, GLES20.GL_DYNAMIC_DRAW)
            direct.limit(direct.capacity())
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }

        fun draw(mvpLoc: Int, modelLoc: Int, mvp: FloatArray, model: FloatArray) {
            if (tris == 0 || vbo == 0) return
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
            GLES20.glUniformMatrix4fv(modelLoc, 1, false, model, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 32, 0)
            GLES20.glEnableVertexAttribArray(1)
            GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 32, 12)
            GLES20.glEnableVertexAttribArray(2)
            GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 32, 24)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, tris)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
    }

    private class IndexedMesh {
        var count = 0
        private var vbo = 0
        private var ibo = 0

        fun load(bytes: ByteArray?) {
            if (bytes == null || bytes.size < 12) return
            if (bytes[0] != 'L'.code.toByte()) return
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bb.position(4)
            val vc = bb.int
            val ic = bb.int
            val fb = ByteBuffer.allocateDirect(vc * 8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            for (i in 0 until vc * 8) fb.put(bb.float)
            fb.position(0)
            val sb = ByteBuffer.allocateDirect(ic * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
            for (i in 0 until ic) sb.put(bb.short)
            sb.position(0)
            val ids = IntArray(2)
            GLES20.glGenBuffers(2, ids, 0)
            vbo = ids[0]
            ibo = ids[1]
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vc * 8 * 4, fb, GLES20.GL_STATIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, ic * 2, sb, GLES20.GL_STATIC_DRAW)
            count = ic
        }

        fun draw(mvpLoc: Int, modelLoc: Int, mvp: FloatArray, model: FloatArray) {
            if (count == 0) return
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
            GLES20.glUniformMatrix4fv(modelLoc, 1, false, model, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 32, 0)
            GLES20.glEnableVertexAttribArray(1)
            GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 32, 12)
            GLES20.glEnableVertexAttribArray(2)
            GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 32, 24)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        }
    }

    companion object {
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
            val vs = compile(GLES20.GL_VERTEX_SHADER, if (es3) VERT_300 else VERT_100)
            val fs = compile(GLES20.GL_FRAGMENT_SHADER, if (es3) FRAG_300 else FRAG_100)
            if (vs == 0 || fs == 0) return 0
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vs)
            GLES20.glAttachShader(program, fs)
            GLES20.glBindAttribLocation(program, 0, "aPos")
            GLES20.glBindAttribLocation(program, 1, "aNrm")
            GLES20.glBindAttribLocation(program, 2, "aUv")
            GLES20.glLinkProgram(program)
            val status = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                Log.e("LumveroGL", GLES20.glGetProgramInfoLog(program))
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
                Log.e("LumveroGL", GLES20.glGetShaderInfoLog(shader))
                return 0
            }
            return shader
        }

        private val VERT_300 = """
            #version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNrm;
            layout(location = 2) in vec2 aUv;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            uniform vec3 uCam;
            out vec3 vN;
            out vec2 vUv;
            out float vDist;
            void main() {
                vec4 world = uModel * vec4(aPos, 1.0);
                vN = mat3(uModel) * aNrm;
                vUv = aUv;
                gl_Position = uMvp * world;
                vDist = length(world.xyz - uCam);
            }
        """.trimIndent()

        private val FRAG_300 = """
            #version 300 es
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uTint;
            uniform float uEmit;
            uniform float uAlpha;
            uniform float uCap;
            uniform float uSky;
            in vec3 vN;
            in vec2 vUv;
            in float vDist;
            out vec4 fragColor;
            void main() {
                vec3 n = normalize(vN);
                if (uEmit > 3.0) {
                    vec4 texel = texture(uTex, vUv);
                    fragColor = vec4(texel.rgb * uTint, texel.a * uAlpha);
                    return;
                }
                if (uSky > 0.5) {
                    float h = clamp(n.y * 0.5 + 0.5, 0.0, 1.0);
                    vec3 horizon = vec3(0.98, 0.72, 0.46);
                    vec3 zenith = vec3(0.32, 0.58, 0.92);
                    vec3 skyCol = mix(horizon, zenith, smoothstep(0.42, 0.82, h));
                    vec3 sunDir = normalize(vec3(0.22, 0.72, 0.42));
                    float sunDot = max(dot(n, sunDir), 0.0);
                    float disc = clamp((sunDot - 0.992) * 90.0, 0.0, 1.0);
                    skyCol += vec3(1.0, 0.97, 0.85) * disc;
                    skyCol += vec3(1.0, 0.72, 0.40) * pow(sunDot, 28.0) * 0.35;
                    fragColor = vec4(skyCol, 1.0);
                    return;
                }
                vec3 sun = normalize(vec3(0.45, 0.82, 0.28));
                float ndl = max(dot(n, sun), 0.0);
                float hemi = n.y * 0.5 + 0.5;
                vec3 albedo = min(texture(uTex, vUv).rgb * uTint, vec3(uCap));
                vec3 ambient = mix(vec3(0.50, 0.42, 0.32), vec3(0.42, 0.50, 0.60), hemi) * 0.46;
                vec3 lit = albedo * (ambient + vec3(1.25, 1.05, 0.74) * ndl);
                float peak = max(lit.r, max(lit.g, lit.b));
                if (peak > 1.0) lit *= (1.0 + (peak - 1.0) * 0.28) / peak;
                lit += albedo * uEmit;
                float fog = clamp((vDist - 20.0) / 50.0, 0.0, 0.16);
                fragColor = vec4(mix(lit, vec3(0.76, 0.82, 0.88), fog * (1.0 - uEmit)), uAlpha);
            }
        """.trimIndent()

        private val VERT_100 = """
            attribute vec3 aPos;
            attribute vec3 aNrm;
            attribute vec2 aUv;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            uniform vec3 uCam;
            varying vec3 vN;
            varying vec2 vUv;
            varying float vDist;
            void main() {
                vec4 world = uModel * vec4(aPos, 1.0);
                vN = mat3(uModel) * aNrm;
                vUv = aUv;
                gl_Position = uMvp * world;
                vDist = length(world.xyz - uCam);
            }
        """.trimIndent()

        private val FRAG_100 = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uTint;
            uniform float uEmit;
            uniform float uAlpha;
            uniform float uCap;
            uniform float uSky;
            varying vec3 vN;
            varying vec2 vUv;
            varying float vDist;
            void main() {
                vec3 n = normalize(vN);
                if (uEmit > 3.0) {
                    vec4 texel = texture2D(uTex, vUv);
                    gl_FragColor = vec4(texel.rgb * uTint, texel.a * uAlpha);
                    return;
                }
                if (uSky > 0.5) {
                    float h = clamp(n.y * 0.5 + 0.5, 0.0, 1.0);
                    vec3 skyCol = mix(vec3(0.98, 0.72, 0.46), vec3(0.32, 0.58, 0.92), smoothstep(0.42, 0.82, h));
                    float sunDot = max(dot(n, normalize(vec3(0.22, 0.72, 0.42))), 0.0);
                    float disc = clamp((sunDot - 0.992) * 90.0, 0.0, 1.0);
                    skyCol += vec3(1.0, 0.97, 0.85) * disc;
                    skyCol += vec3(1.0, 0.72, 0.40) * pow(sunDot, 28.0) * 0.35;
                    gl_FragColor = vec4(skyCol, 1.0);
                    return;
                }
                float ndl = max(dot(n, normalize(vec3(0.45, 0.82, 0.28))), 0.0);
                float hemi = n.y * 0.5 + 0.5;
                vec3 albedo = min(texture2D(uTex, vUv).rgb * uTint, vec3(uCap));
                vec3 ambient = mix(vec3(0.50, 0.42, 0.32), vec3(0.42, 0.50, 0.60), hemi) * 0.46;
                vec3 lit = albedo * (ambient + vec3(1.25, 1.05, 0.74) * ndl);
                float peak = max(lit.r, max(lit.g, lit.b));
                if (peak > 1.0) lit *= (1.0 + (peak - 1.0) * 0.28) / peak;
                lit += albedo * uEmit;
                float fog = clamp((vDist - 20.0) / 50.0, 0.0, 0.16);
                gl_FragColor = vec4(mix(lit, vec3(0.76, 0.82, 0.88), fog * (1.0 - uEmit)), uAlpha);
            }
        """.trimIndent()
    }
}
