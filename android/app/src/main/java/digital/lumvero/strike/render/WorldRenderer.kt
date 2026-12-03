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
    val present: Boolean = false,
    val gun: String = "",
    val reloadPose: Float = -1f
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
        fun shot(col: Int, row: Int, name: String, gun: String, reload: Float): GrabPose {
            val floor = map.cells[row * map.width + col].floor / 1000f
            return GrabPose(name, (col + 0.5f) * 2f, floor + 1.56f, (row + 0.5f) * 2f, 22f, -4f, true, gun, reload)
        }
        poses = if (map.id == MapId.WERKHOF) {
            listOf(
                eye(3, 6, 14f, -5f, "spawn"),
                eye(6, 8, 22f, -6f, "mid"),
                eye(17, 9, 214f, -24f, "catwalk"),
                GrabPose("overview", 16f, 26f, 10f, 62f, -70f),
                shot(6, 8, "hip-ar", "ar", 0f),
                shot(6, 8, "hip-smg", "smg", 0f),
                shot(6, 8, "hip-pistol", "pistol", 0f),
                shot(6, 8, "ads-ar", "ar", 0f),
                shot(6, 8, "reload-out", "ar", 0.28f),
                shot(6, 8, "reload-in", "ar", 0.78f),
                shot(6, 8, "hud", "ar", 0f),
                eye(4, 6, 18f, -2f, "enemy", true),
                eye(4, 6, 18f, -2f, "shot", true),
                eye(6, 8, 22f, -4f, "board", true)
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
    private var vmLoc = 0
    private var flashLoc = 0
    private var actorLoc = 0
    private lateinit var figures: List<FigurePose>
    private lateinit var carried: IndexedMesh
    private lateinit var vestMesh: IndexedMesh
    private lateinit var helmMesh: IndexedMesh
    private var handPt = FloatArray(3)
    private var headPt = FloatArray(3)
    private var chestPt = FloatArray(3)
    private var hitFlash = 0
    private var hitUntil = 0L
    private var scriptedKill = false
    private val death = FloatArray(16)
    private var seenHealth = 100
    private var hurt = 0f
    private var hurtSide = 0f
    private var marker = 0f
    private var markerKill = false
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
    private val vmGun = StreamMesh()
    private val vmPoly = StreamMesh()
    private val vmMag = StreamMesh()
    private val vmHand = StreamMesh()
    private val vmSleeve = StreamMesh()
    private val vmGlow = StreamMesh()
    private lateinit var rifleGun: GunView
    private lateinit var smgGun: GunView
    private lateinit var pistolGun: GunView
    private var handsFor = ""
    private val gun = IndexedMesh()
    private val pistol = IndexedMesh()
    private var wall = 0
    private var floor = 0
    private var crate = 0
    private var metal = 0
    private var whiteTex = 0
    private var starTex = 0
    private lateinit var starQuad: IndexedMesh
    private var perfStart = 0L
    private var perfNs = 0L
    private var perfFrames = 0
    private var perfLogged = false
    private var lastFrameNs = 0L
    private val durations = ArrayList<Long>()
    private val intervals = ArrayList<Long>()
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
        vmLoc = GLES20.glGetUniformLocation(program, "uVm")
        flashLoc = GLES20.glGetUniformLocation(program, "uFlash")
        actorLoc = GLES20.glGetUniformLocation(program, "uActor")
        camLoc = GLES20.glGetUniformLocation(program, "uCam")
        texLoc = GLES20.glGetUniformLocation(program, "uTex")
        Matrix.setIdentityM(ident, 0)
        GLES20.glClearColor(0.36f, 0.62f, 0.92f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        floors.create(); walls.create(); crates.create(); olive.create(); blue.create(); metals.create(); lamps.create()
        paint.create(); guides.create(); shade.create(); far.create(); skyMesh.create()
        dynamic.create(); hudMesh.create()
        vmGun.create(); vmPoly.create(); vmMag.create(); vmHand.create(); vmSleeve.create(); vmGlow.create()
        rifleGun = prepareGun(MeshIO.obj(readAsset("models/view-rifle.obj")), 0, true, 1, true, 0.04f, 0.12f, 0.40f, 0.16f, -0.145f, -0.46f)
        smgGun = prepareGun(MeshIO.obj(readAsset("models/view-smg.obj")), 2, false, 1, false, 0.04f, 0.08f, 0.36f, 0.15f, -0.11f, -0.44f)
        pistolGun = prepareGun(MeshIO.glb(readAsset("models/view-pistol.glb")), 0, true, 1, false, 0.05f, 0.08f, 0.22f, 0.14f, -0.12f, -0.48f)
        loadFigure(readAsset("models/figure.lfig"))
        carried = carryRifle(MeshIO.obj(readAsset("models/view-rifle.obj")))
        whiteTex = solidTex()
        starTex = makeStar()
        starQuad = unitQuad()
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
        val frameStart = System.nanoTime()
        val upcoming = FrameGrab.pose()
        if (upcoming?.name == "board" && !scriptedKill) {
            session.scriptKill()
            scriptedKill = true
        }
        session.onFrameTime(System.nanoTime())
        val draw = session.drawState()
        clock += 0.016f
        if (draw.shotSerial != seenShot) {
            seenShot = draw.shotSerial
            recoil = 1f
            flash = 1f
            hitUntil = System.nanoTime() + 60_000_000L
            if (draw.spark != null) {
                spark = draw.spark
                sparkLife = 1f
            }
        }
        if (hitFlash > 0) hitFlash -= 1
        if (FrameGrab.pose()?.name == "shot") {
            flash = 1f
            marker = 1f
        }
        recoil *= 0.84f
        flash *= 0.72f
        sparkLife *= 0.9f
        val aspect = aspect()
        val poseNow = FrameGrab.pose()
        if (poseNow?.name == "shot") flash = 1f
        if (draw.marker > 0 || poseNow?.name == "shot") {
            marker = 1f
            markerKill = draw.marker == 2
        } else marker *= 0.9f
        if (draw.health < seenHealth) {
            hurt = 1f
            hurtSide = draw.hurtSide
        }
        seenHealth = draw.health
        if (FrameGrab.pose()?.name == "board") hurt = 1f
        else hurt *= 0.94f
        val aim = when {
            poseNow?.name?.startsWith("ads") == true -> 1f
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
        GLES20.glUniform1f(vmLoc, 0f)
        GLES20.glUniform1f(actorLoc, 0f)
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
        if (poseNow?.present == true) drawHud(draw, viewGun(draw, poseNow))
        grabFrame()
        if (perfStart == 0L) perfStart = frameStart
        perfNs += System.nanoTime() - frameStart
        perfFrames += 1
        if (FrameGrab.dir == null) {
            if (lastFrameNs != 0L) intervals.add(frameStart - lastFrameNs)
            durations.add(System.nanoTime() - frameStart)
            if (!perfLogged && frameStart - perfStart > 30_000_000_000L && durations.size > 20) {
                fun stats(samples: List<Long>): String {
                    val sorted = samples.sorted()
                    val avg = samples.average() / 1_000_000.0
                    val p95 = sorted[(sorted.size * 95 / 100).coerceAtMost(sorted.lastIndex)] / 1_000_000.0
                    return "avg %.2f ms p95 %.2f ms".format(avg, p95)
                }
                val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "unknown"
                android.util.Log.i(
                    "LumveroPerf",
                    "no-readback onDrawFrame ${stats(durations)} interval ${stats(intervals)} frames ${durations.size} renderer $renderer"
                )
                perfLogged = true
            }
        }
        lastFrameNs = frameStart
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
        val target = draw.spark ?: return
        if (flash < 0.15f) return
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

    private fun drawHud(draw: DrawState, gunKind: String) {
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
        text.textSize = h * 0.034f
        canvas.drawText("${draw.scoreNord}    ${draw.clock}    ${draw.scoreSud}", w * 0.5f, h * 0.085f, text)
        fill.style = android.graphics.Paint.Style.STROKE
        fill.strokeWidth = h * 0.0035f
        fill.color = android.graphics.Color.argb(230, 232, 228, 218)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val poseName = FrameGrab.pose()?.name
        if (poseName == "shot") {
            val mx = w * 0.66f
            val my = h * 0.70f
            val radius = h * 0.07f
            val bloom = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            bloom.shader = android.graphics.RadialGradient(
                mx, my, radius,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFF1A8.toInt(), 0x00FFB020),
                floatArrayOf(0f, 0.28f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawCircle(mx, my, radius, bloom)
        }
        val ads = poseName?.startsWith("ads") == true
        if (ads) {
            val ring = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            ring.style = android.graphics.Paint.Style.STROKE
            ring.strokeWidth = h * 0.012f
            ring.color = android.graphics.Color.rgb(18, 18, 20)
            canvas.drawCircle(cx, cy, h * 0.055f, ring)
            ring.strokeWidth = h * 0.004f
            canvas.drawCircle(cx, cy, h * 0.028f, ring)
            val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            dot.color = android.graphics.Color.rgb(226, 48, 36)
            canvas.drawCircle(cx, cy, h * 0.007f, dot)
        }
        if (!ads) {
        val gap = h * 0.012f
        val arm = h * 0.02f
        canvas.drawLine(cx - arm - gap, cy, cx - gap, cy, fill)
        canvas.drawLine(cx + gap, cy, cx + arm + gap, cy, fill)
        canvas.drawLine(cx, cy - arm - gap, cx, cy - gap, fill)
        canvas.drawLine(cx, cy + gap, cx, cy + arm + gap, fill)
        }
        val icon = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        icon.style = android.graphics.Paint.Style.STROKE
        icon.strokeWidth = h * 0.004f
        icon.color = android.graphics.Color.argb(100, 232, 228, 218)
        icon.strokeCap = android.graphics.Paint.Cap.ROUND
        val kinds = arrayOf("cross", "chevron", "hand", "mag", "bullet")
        for (i in kinds.indices) {
            val by = h * (0.38f + i * 0.105f)
            val rad = if (i == 4) h * 0.055f else h * 0.034f
            fill.style = android.graphics.Paint.Style.FILL
            fill.color = android.graphics.Color.argb(if (i == 4) 110 else 90, 16, 17, 20)
            canvas.drawCircle(w * 0.93f, by, rad, fill)
            glyph(canvas, kinds[i], w * 0.93f, by, rad * 0.62f, icon)
        }
        fill.color = android.graphics.Color.argb(80, 16, 17, 20)
        canvas.drawCircle(w * 0.08f, h * 0.78f, h * 0.055f, fill)
        fill.color = android.graphics.Color.argb(90, 16, 17, 20)
        canvas.drawCircle(w * 0.08f, h * 0.64f, h * 0.038f, fill)
        glyph(canvas, "bullet", w * 0.08f, h * 0.64f, h * 0.022f, icon)
        text.textSize = h * 0.04f
        text.textAlign = android.graphics.Paint.Align.RIGHT
        canvas.drawText("${draw.health}", w * 0.62f, h * 0.90f, text)
        text.textAlign = android.graphics.Paint.Align.LEFT
        canvas.drawText("${draw.ammo}  ${draw.reserve}", w * 0.66f, h * 0.90f, text)
        glyph(canvas, gunKind, w * 0.78f, h * 0.875f, h * 0.028f, icon)
        if (marker > 0.05f || poseName == "shot") {
            val mk = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            mk.style = android.graphics.Paint.Style.STROKE
            mk.strokeWidth = h * 0.004f
            mk.color = if (markerKill) android.graphics.Color.rgb(226, 70, 48) else android.graphics.Color.rgb(236, 232, 220)
            val m = h * 0.018f
            val g = h * 0.008f
            canvas.drawLine(cx - g - m, cy - g - m, cx - g, cy - g, mk)
            canvas.drawLine(cx + g, cy - g, cx + g + m, cy - g - m, mk)
            canvas.drawLine(cx - g - m, cy + g + m, cx - g, cy + g, mk)
            canvas.drawLine(cx + g, cy + g, cx + g + m, cy + g + m, mk)
        }
        if (hurt > 0.05f) {
            val arc = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            arc.style = android.graphics.Paint.Style.STROKE
            arc.strokeWidth = h * 0.03f
            arc.color = android.graphics.Color.argb((160 * hurt).toInt(), 180, 40, 28)
            val rect = android.graphics.RectF(w * 0.08f, h * 0.12f, w * 0.92f, h * 0.88f)
            val start = if (hurtSide < 0f) 140f else if (hurtSide > 0f) -40f else 250f
            canvas.drawArc(rect, start, 70f, false, arc)
        }
        text.textAlign = android.graphics.Paint.Align.LEFT
        text.textSize = h * 0.028f
        var feedY = h * 0.16f
        for (line in draw.feed.take(4)) {
            canvas.drawText(line, w * 0.72f, feedY, text)
            feedY += h * 0.04f
        }
        if (poseName == "board") {
            fill.style = android.graphics.Paint.Style.FILL
            fill.color = android.graphics.Color.argb(170, 16, 17, 20)
            val board = android.graphics.RectF(w * 0.28f, h * 0.18f, w * 0.72f, h * 0.62f)
            canvas.drawRoundRect(board, 18f, 18f, fill)
            text.textAlign = android.graphics.Paint.Align.CENTER
            text.textSize = h * 0.04f
            canvas.drawText("Nordlicht  ${draw.scoreNord}    Südwall  ${draw.scoreSud}", w * 0.5f, h * 0.28f, text)
            text.textSize = h * 0.03f
            var row = h * 0.36f
            val lines = if (draw.feed.isEmpty()) listOf("Nordlicht  —", "Südwall  —") else draw.feed
            for (line in lines) {
                canvas.drawText(line, w * 0.5f, row, text)
                row += h * 0.05f
            }
        }
        if (FrameGrab.pose()?.name?.startsWith("ads") == true) {
            val shade = android.graphics.Paint()
            shade.shader = android.graphics.RadialGradient(
                w * 0.5f, h * 0.5f, h * 0.75f,
                intArrayOf(0x00000000, 0x00000000, 0x99101114.toInt()),
                floatArrayOf(0f, 0.42f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shade)
        }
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

    private class GpuPart(val mesh: IndexedMesh, val color: FloatArray, val magazine: Boolean, val glow: Boolean)
    private class GunView(
        val parts: List<GpuPart>,
        val sightX: Float,
        val sightY: Float,
        val muzzle: FloatArray,
        val grip: FloatArray,
        val guardPt: FloatArray
    )

    private fun prepareGun(
        partsIn: List<MeshPart>, barrelAxis: Int, muzzleHigh: Boolean, upAxis: Int, optic: Boolean,
        yaw: Float, pitch: Float, length: Float, px: Float, py: Float, pz: Float
    ): GunView {
        val split = splitMag(MeshIO.orient(partsIn, barrelAxis, muzzleHigh, upAxis))
        var minX = 1e9f; var minY = 1e9f; var minZ = 1e9f
        var maxX = -1e9f; var maxY = -1e9f; var maxZ = -1e9f
        for (part in split) {
            var i = 0
            while (i < part.positions.size) {
                val x = part.positions[i]; val y = part.positions[i + 1]; val z = part.positions[i + 2]
                if (x < minX) minX = x; if (y < minY) minY = y; if (z < minZ) minZ = z
                if (x > maxX) maxX = x; if (y > maxY) maxY = y; if (z > maxZ) maxZ = z
                i += 3
            }
        }
        val scale = length / (maxZ - minZ).coerceAtLeast(0.001f)
        val midX = (minX + maxX) * 0.5f
        val midY = (minY + maxY) * 0.5f
        val midZ = (minZ + maxZ) * 0.5f
        val cy = kotlin.math.cos(yaw); val sy = kotlin.math.sin(yaw)
        val cp = kotlin.math.cos(pitch); val sp = kotlin.math.sin(pitch)
        fun pose(x: Float, y: Float, z: Float): FloatArray {
            val lx = (x - midX) * scale
            val ly = (y - midY) * scale
            val lz = (z - midZ) * scale
            val x2 = lx * cy + lz * sy
            val z2 = -lx * sy + lz * cy
            val y2 = ly * cp - z2 * sp
            val z3 = ly * sp + z2 * cp
            return floatArrayOf(x2 + px, y2 + py, z3 + pz)
        }
        val zRear = minZ + (maxZ - minZ) * 0.72f
        val zFront = minZ + (maxZ - minZ) * 0.38f
        val zSight0 = minZ + (maxZ - minZ) * 0.06f
        val zSight1 = minZ + (maxZ - minZ) * 0.20f
        var rawSight = floatArrayOf(midX, maxY, midZ)
        var rawGrip = floatArrayOf(midX, minY, maxZ)
        var rawGuard = floatArrayOf(midX, minY, midZ)
        var rawMuzzle = floatArrayOf(midX, midY, minZ)
        var bestTop = -1e9f
        var gripY = 1e9f
        var guardY = 1e9f
        for (part in split) {
            if (part.magazine) continue
            var i = 0
            while (i < part.positions.size) {
                val x = part.positions[i]; val y = part.positions[i + 1]; val z = part.positions[i + 2]
                if (z > zSight0 && z < zSight1 && y > bestTop) {
                    bestTop = y; rawSight = floatArrayOf(x, y, z)
                }
                if (z > zRear && y < gripY) {
                    gripY = y; rawGrip = floatArrayOf(x, y, z)
                }
                if (z > zFront && z < zRear && y < guardY) {
                    guardY = y; rawGuard = floatArrayOf(x, y, z)
                }
                if (z < rawMuzzle[2]) rawMuzzle = floatArrayOf(x, y, z)
                i += 3
            }
        }
        val sightP = pose(rawSight[0], rawSight[1] + (maxY - minY) * 0.04f, rawSight[2])
        val grip = pose(rawGrip[0], rawGrip[1], rawGrip[2])
        val guard = pose(rawGuard[0], rawGuard[1], rawGuard[2])
        val muzzle = pose(rawMuzzle[0], rawMuzzle[1], rawMuzzle[2])
        val receiver = floatArrayOf(0.169f, 0.180f, 0.200f)
        val handguard = floatArrayOf(0.26f, 0.28f, 0.30f)
        val stock = floatArrayOf(0.10f, 0.10f, 0.11f)
        val baked = ArrayList<MeshPart>()
        for (part in split) {
            val pos = FloatArray(part.positions.size)
            var i = 0
            while (i < part.positions.size) {
                val p = pose(part.positions[i], part.positions[i + 1], part.positions[i + 2])
                pos[i] = p[0]; pos[i + 1] = p[1]; pos[i + 2] = p[2]
                i += 3
            }
            val nrm = faceNormals(pos, part.indices)
            if (part.magazine) {
                baked.add(MeshPart(part.name, pos, nrm, part.indices, stock, true))
                continue
            }
            var zLo = 1e9f
            var zHi = -1e9f
            i = 2
            while (i < pos.size) {
                if (pos[i] < zLo) zLo = pos[i]
                if (pos[i] > zHi) zHi = pos[i]
                i += 3
            }
            val span = (zHi - zLo).coerceAtLeast(0.001f)
            val front = IntArray(part.indices.size)
            val mid = IntArray(part.indices.size)
            val rear = IntArray(part.indices.size)
            var nf = 0
            var nm = 0
            var nr = 0
            var t = 0
            while (t + 2 < part.indices.size) {
                val a = part.indices[t]
                val b = part.indices[t + 1]
                val c = part.indices[t + 2]
                val z = (pos[a * 3 + 2] + pos[b * 3 + 2] + pos[c * 3 + 2]) / 3f
                val band = when {
                    z < zLo + span * 0.38f -> front
                    z > zLo + span * 0.62f -> rear
                    else -> mid
                }
                val n = when (band) {
                    front -> nf
                    rear -> nr
                    else -> nm
                }
                band[n] = a
                band[n + 1] = b
                band[n + 2] = c
                when (band) {
                    front -> nf = n + 3
                    rear -> nr = n + 3
                    else -> nm = n + 3
                }
                t += 3
            }
            if (nf > 0) baked.add(MeshPart("handguard", pos, nrm, front.copyOf(nf), handguard, false))
            if (nm > 0) baked.add(MeshPart("receiver", pos, nrm, mid.copyOf(nm), receiver, false))
            if (nr > 0) baked.add(MeshPart("stock", pos, nrm, rear.copyOf(nr), stock, false))
        }
        val parts = baked.map { toGpu(it) }.toMutableList()
        var sightX = sightP[0]
        var sightY = sightP[1]
        if (optic) {
            val ox = (muzzle[0] + grip[0]) * 0.45f
            val oy = maxOf(muzzle[1], sightP[1]) + 0.012f
            val oz = (muzzle[2] + grip[2]) * 0.45f
            parts.add(boxGpu(ox, oy, oz, 0.016f, 0.012f, 0.026f, floatArrayOf(0.05f, 0.05f, 0.055f), false, false))
            parts.add(ringGpu(sightP[0], sightP[1], sightP[2], 0.011f, 0.0035f))
            parts.add(boxGpu(sightP[0], sightP[1], sightP[2], 0.0035f, 0.0035f, 0.002f, floatArrayOf(1f, 0.16f, 0.12f), false, true))
        }
        return GunView(parts, sightX, sightY, muzzle, grip, guard)
    }

    private fun splitMag(parts: List<MeshPart>): List<MeshPart> {
        if (parts.any { it.magazine }) return parts
        var minY = 1e9f; var maxY = -1e9f; var minZ = 1e9f; var maxZ = -1e9f
        for (part in parts) {
            var i = 0
            while (i < part.positions.size) {
                val y = part.positions[i + 1]; val z = part.positions[i + 2]
                if (y < minY) minY = y; if (y > maxY) maxY = y
                if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
                i += 3
            }
        }
        val yCut = minY + (maxY - minY) * 0.34f
        val z0 = minZ + (maxZ - minZ) * 0.25f
        val z1 = minZ + (maxZ - minZ) * 0.62f
        val out = ArrayList<MeshPart>()
        for (part in parts) {
            val body = ArrayList<Int>()
            val mag = ArrayList<Int>()
            var t = 0
            while (t + 2 < part.indices.size) {
                val a = part.indices[t]; val b = part.indices[t + 1]; val c = part.indices[t + 2]
                val y = (part.positions[a * 3 + 1] + part.positions[b * 3 + 1] + part.positions[c * 3 + 1]) / 3f
                val z = (part.positions[a * 3 + 2] + part.positions[b * 3 + 2] + part.positions[c * 3 + 2]) / 3f
                val dest = if (y < yCut && z > z0 && z < z1) mag else body
                dest.add(a); dest.add(b); dest.add(c)
                t += 3
            }
            if (body.isNotEmpty()) out.add(MeshPart(part.name, part.positions, part.normals, body.toIntArray(), part.color, false))
            if (mag.isNotEmpty()) out.add(MeshPart("magazine", part.positions, part.normals, mag.toIntArray(), floatArrayOf(0.2f, 0.2f, 0.22f), true))
        }
        return out
    }

    private fun faceNormals(pos: FloatArray, idx: IntArray): FloatArray {
        val nrm = FloatArray(pos.size)
        var t = 0
        while (t + 2 < idx.size) {
            val ia = idx[t] * 3
            val ib = idx[t + 1] * 3
            val ic = idx[t + 2] * 3
            val ux = pos[ib] - pos[ia]
            val uy = pos[ib + 1] - pos[ia + 1]
            val uz = pos[ib + 2] - pos[ia + 2]
            val vx = pos[ic] - pos[ia]
            val vy = pos[ic + 1] - pos[ia + 1]
            val vz = pos[ic + 2] - pos[ia + 2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-8f)
            nx /= len; ny /= len; nz /= len
            for (k in intArrayOf(ia, ib, ic)) {
                nrm[k] += nx
                nrm[k + 1] += ny
                nrm[k + 2] += nz
            }
            t += 3
        }
        var i = 0
        while (i < nrm.size) {
            val len = kotlin.math.sqrt(nrm[i] * nrm[i] + nrm[i + 1] * nrm[i + 1] + nrm[i + 2] * nrm[i + 2])
            if (len > 1e-6f) {
                nrm[i] /= len
                nrm[i + 1] /= len
                nrm[i + 2] /= len
            }
            i += 3
        }
        return nrm
    }

    private fun toGpu(part: MeshPart): GpuPart {
        val mesh = IndexedMesh()
        val interleaved = FloatArray(part.positions.size / 3 * 8)
        var i = 0
        var o = 0
        while (i < part.positions.size) {
            interleaved[o++] = part.positions[i]
            interleaved[o++] = part.positions[i + 1]
            interleaved[o++] = part.positions[i + 2]
            interleaved[o++] = part.normals[i]
            interleaved[o++] = part.normals[i + 1]
            interleaved[o++] = part.normals[i + 2]
            interleaved[o++] = 0f
            interleaved[o++] = 0f
            i += 3
        }
        mesh.upload(interleaved, part.indices)
        return GpuPart(mesh, part.color, part.magazine, false)
    }

    private fun boxGpu(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, color: FloatArray, magazine: Boolean, glow: Boolean): GpuPart {
        val mesh = IndexedMesh()
        val p = floatArrayOf(
            cx - sx, cy - sy, cz - sz, cx + sx, cy - sy, cz - sz, cx + sx, cy + sy, cz - sz, cx - sx, cy + sy, cz - sz,
            cx - sx, cy - sy, cz + sz, cx + sx, cy - sy, cz + sz, cx + sx, cy + sy, cz + sz, cx - sx, cy + sy, cz + sz
        )
        val n = floatArrayOf(0f, 0f, -1f, 0f, 0f, 1f, -1f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, -1f, 0f)
        val faces = arrayOf(
            intArrayOf(0, 1, 2, 0, 2, 3), intArrayOf(4, 6, 5, 4, 7, 6),
            intArrayOf(0, 3, 7, 0, 7, 4), intArrayOf(1, 5, 6, 1, 6, 2),
            intArrayOf(3, 2, 6, 3, 6, 7), intArrayOf(0, 4, 5, 0, 5, 1)
        )
        val interleaved = FloatArray(6 * 4 * 8)
        val indices = IntArray(36)
        var v = 0
        var ii = 0
        for (f in faces.indices) {
            val face = faces[f]
            val nx = n[f * 3]; val ny = n[f * 3 + 1]; val nz = n[f * 3 + 2]
            val base = v
            for (k in 0 until 4) {
                val vi = face[if (k < 3) k else 0]
                // four corners: 0,1,2,3 of the quad, face array is two tris. Use unique corners.
            }
            val corners = intArrayOf(face[0], face[1], face[2], face[5])
            for (c in corners) {
                val o = v * 8
                interleaved[o] = p[c * 3]; interleaved[o + 1] = p[c * 3 + 1]; interleaved[o + 2] = p[c * 3 + 2]
                interleaved[o + 3] = nx; interleaved[o + 4] = ny; interleaved[o + 5] = nz
                v += 1
            }
            indices[ii++] = base; indices[ii++] = base + 1; indices[ii++] = base + 2
            indices[ii++] = base; indices[ii++] = base + 2; indices[ii++] = base + 3
        }
        mesh.upload(interleaved, indices.copyOf(ii))
        return GpuPart(mesh, color, magazine, glow)
    }

    private fun ringGpu(cx: Float, cy: Float, cz: Float, radius: Float, tube: Float): GpuPart {
        val segs = 18
        val mesh = IndexedMesh()
        val verts = FloatArray(segs * 2 * 8)
        val idx = IntArray(segs * 6)
        for (s in 0 until segs) {
            val a = s / segs.toFloat() * (Math.PI.toFloat() * 2f)
            val c = kotlin.math.cos(a)
            val si = kotlin.math.sin(a)
            fun put(slot: Int, r: Float) {
                val o = slot * 8
                verts[o] = cx + c * r
                verts[o + 1] = cy + si * r
                verts[o + 2] = cz
                verts[o + 3] = 0f
                verts[o + 4] = 0f
                verts[o + 5] = 1f
            }
            put(s * 2, radius - tube)
            put(s * 2 + 1, radius + tube)
        }
        var ii = 0
        for (s in 0 until segs) {
            val n = (s + 1) % segs
            val i0 = s * 2
            val o0 = i0 + 1
            val i1 = n * 2
            val o1 = i1 + 1
            idx[ii++] = i0; idx[ii++] = o0; idx[ii++] = o1
            idx[ii++] = i0; idx[ii++] = o1; idx[ii++] = i1
        }
        mesh.upload(verts, idx)
        return GpuPart(mesh, floatArrayOf(0.05f, 0.05f, 0.055f), false, false)
    }

    private fun ensureHands(gun: GunView, kind: String) {
        if (handsFor == kind && vmHand.tris > 0) return
        vmHand.clear(); vmSleeve.clear()
        val g = gun.grip
        val h = if (kind == "pistol") floatArrayOf(g[0] + 0.01f, g[1] + 0.01f, g[2] + 0.03f) else gun.guardPt
        vmHand.box(g[0] - 0.02f, g[1] - 0.03f, g[2] + 0.01f, g[0] + 0.03f, g[1] + 0.02f, g[2] + 0.045f, 1f)
        vmHand.box(h[0] - 0.025f, h[1] - 0.03f, h[2] + 0.005f, h[0] + 0.025f, h[1] + 0.012f, h[2] + 0.04f, 1f)
        vmSleeve.limb(g[0] + 0.02f, g[1] - 0.02f, g[2] + 0.04f, 0.55f, -0.48f, -0.08f, 0.022f, 0.034f)
        vmHand.upload(); vmSleeve.upload()
        handsFor = kind
    }

    private fun viewGun(draw: DrawState, pose: GrabPose?): String {
        if (pose != null && pose.gun.isNotEmpty()) return pose.gun
        val klass = WeaponTable.stats(digital.lumvero.strike.core.weapons.WeaponId.from(draw.weaponRaw)).klass
        return when (klass) {
            WeaponClass.PISTOL, WeaponClass.KNIFE -> "pistol"
            WeaponClass.SMG -> "smg"
            else -> "ar"
        }
    }

    private fun drawWeapon(draw: DrawState, aspect: Float, aim: Float) {
        val eye = draw.actors.getOrNull(0)
        if (eye != null && !eye.alive && FrameGrab.pose() == null) return
        val pose = FrameGrab.pose()
        val kind = viewGun(draw, pose)
        val reloadT = if (pose != null && pose.reloadPose >= 0f) pose.reloadPose
            else if (draw.reloadTicks <= 0 || draw.reload <= 0) 0f
            else 1f - draw.reload.toFloat() / draw.reloadTicks.toFloat()
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        val vmProj = FloatArray(16)
        val vmView = FloatArray(16)
        val vmMvp = FloatArray(16)
        Matrix.perspectiveM(vmProj, 0, 55f, aspect, 0.02f, 8f)
        Matrix.setLookAtM(vmView, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
        val gun = when (kind) {
            "smg" -> smgGun
            "pistol" -> pistolGun
            else -> rifleGun
        }
        val kick = recoil * 0.02f
        val sway = if (draw.reduced) 0f else sin(clock * 1.6f) * 0.006f
        val drop = when {
            reloadT <= 0f -> 0f
            reloadT < 0.34f -> reloadT / 0.34f * 0.11f
            reloadT < 0.67f -> (1f - (reloadT - 0.34f) / 0.33f) * 0.11f
            else -> 0f
        }
        val charge = if (reloadT > 0.67f) kotlin.math.sin((reloadT - 0.67f) / 0.33f * Math.PI.toFloat()) * 0.035f else 0f
        val model = FloatArray(16)
        val magModel = FloatArray(16)
        val mvpGun = FloatArray(16)
        val mvpMag = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        val aimX = if (aim > 0f) -gun.muzzle[0] * aim else sway
        val aimY = if (aim > 0f) (-gun.muzzle[1] - 0.07f) * aim else -kick
        Matrix.translateM(model, 0, aimX, aimY, charge)
        Matrix.translateM(magModel, 0, 0f, -drop, -drop * 0.25f)
        val tmp = FloatArray(16)
        Matrix.multiplyMM(tmp, 0, model, 0, magModel, 0)
        Matrix.multiplyMM(mvpGun, 0, vmProj, 0, vmView, 0)
        val viewModel = FloatArray(16)
        Matrix.multiplyMM(viewModel, 0, vmView, 0, model, 0)
        Matrix.multiplyMM(mvpGun, 0, vmProj, 0, viewModel, 0)
        val viewMag = FloatArray(16)
        Matrix.multiplyMM(viewMag, 0, vmView, 0, tmp, 0)
        Matrix.multiplyMM(mvpMag, 0, vmProj, 0, viewMag, 0)
        GLES20.glUniform1f(vmLoc, 1f)
        GLES20.glUniform1f(flashLoc, flash)
        bind(whiteTex)
        ensureHands(gun, kind)
        tint(0.30f, 0.50f, 0.66f, 0f, 1f)
        vmSleeve.draw(mvpLoc, modelLoc, mvpGun, model)
        for (part in gun.parts) {
            tint(part.color[0], part.color[1], part.color[2], if (part.glow) 1.8f else 0f, 1f)
            if (part.magazine) part.mesh.draw(mvpLoc, modelLoc, mvpMag, tmp)
            else part.mesh.draw(mvpLoc, modelLoc, mvpGun, model)
        }
        tint(0.10f, 0.08f, 0.07f, 0f, 1f)
        vmHand.draw(mvpLoc, modelLoc, mvpGun, model)
        GLES20.glUniform1f(flashLoc, 0f)
        GLES20.glUniform1f(vmLoc, 0f)
        if (flash > 0.12f) drawMuzzleStar(gun.muzzle, model, flash)
    }

    private class Pt(val x: Float, val y: Float, val z: Float)

    private fun mixPt(a: Pt, b: Pt, t: Float) = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)

    private fun cube(mesh: StreamMesh, p: Pt, sx: Float, sy: Float, sz: Float) {
        mesh.box(p.x - sx, p.y - sy, p.z - sz, p.x + sx, p.y + sy, p.z + sz, 0.12f)
    }

    private fun buildViewmodel(kind: String, aim: Float, reloadT: Float, kick: Float, sway: Float) {
        vmGun.clear(); vmPoly.clear(); vmMag.clear(); vmHand.clear(); vmGlow.clear()
        val rear = if (kind == "pistol") Pt(0.20f, -0.07f, -0.42f) else if (kind == "smg") Pt(0.22f, -0.07f, -0.40f) else Pt(0.24f, -0.07f, -0.40f)
        val front = if (kind == "pistol") Pt(0.05f, -0.03f, -0.58f) else if (kind == "smg") Pt(0.04f, -0.03f, -0.66f) else Pt(0.03f, -0.025f, -0.74f)
        fun axis(t: Float) = mixPt(rear, front, t)
        val sight = axis(if (kind == "pistol") 0.25f else 0.34f).let { Pt(it.x, it.y + 0.045f, it.z) }
        val shiftX = -sight.x * aim + sway
        val shiftY = -sight.y * aim - kick
        fun place(p: Pt) = Pt(p.x + shiftX, p.y + shiftY, p.z)
        fun part(mesh: StreamMesh, t: Float, sx: Float, sy: Float, sz: Float, lift: Float) {
            val p = axis(t)
            cube(mesh, place(Pt(p.x, p.y + lift, p.z)), sx, sy, sz)
        }
        val magDrop = if (reloadT <= 0f) 0f else kotlin.math.sin(reloadT * Math.PI.toFloat()) * 0.09f
        if (kind == "pistol") {
            part(vmGun, 0.35f, 0.018f, 0.02f, 0.055f, 0.01f)
            part(vmGun, 0.7f, 0.01f, 0.01f, 0.04f, 0.008f)
            part(vmPoly, 0.2f, 0.016f, 0.045f, 0.02f, -0.03f)
            part(vmGun, 0.18f, 0.008f, 0.01f, 0.01f, 0.035f)
            part(vmGun, 0.85f, 0.004f, 0.016f, 0.004f, 0.02f)
            val grip = place(axis(0.22f))
            cube(vmMag, Pt(grip.x, grip.y - 0.055f - magDrop, grip.z), 0.012f, 0.028f, 0.014f)
            glove(place(Pt(grip.x + 0.02f, grip.y - 0.03f, grip.z + 0.01f)), place(Pt(0.30f, -0.16f, -0.28f)), true)
            glove(place(Pt(grip.x - 0.01f, grip.y - 0.02f, grip.z - 0.03f)), place(Pt(0.18f, -0.16f, -0.36f)), false)
        } else if (kind == "smg") {
            part(vmGun, 0.25f, 0.022f, 0.02f, 0.05f, 0.008f)
            part(vmGun, 0.55f, 0.016f, 0.016f, 0.06f, 0.006f)
            part(vmGun, 0.85f, 0.012f, 0.012f, 0.025f, 0.004f)
            part(vmPoly, 0.18f, 0.014f, 0.04f, 0.016f, -0.035f)
            part(vmGun, 0.22f, 0.006f, 0.012f, 0.008f, 0.032f)
            val well = place(axis(0.32f))
            cube(vmMag, Pt(well.x, well.y - 0.07f - magDrop, well.z), 0.014f, 0.05f, 0.016f)
            glove(place(axis(0.18f).let { Pt(it.x + 0.02f, it.y - 0.04f, it.z) }), place(Pt(0.30f, -0.17f, -0.26f)), true)
            glove(place(axis(0.6f).let { Pt(it.x, it.y - 0.015f, it.z) }), place(Pt(0.16f, -0.16f, -0.48f)), false)
        } else {
            part(vmPoly, 0.06f, 0.02f, 0.028f, 0.045f, -0.005f)
            part(vmGun, 0.28f, 0.022f, 0.02f, 0.07f, 0.01f)
            part(vmPoly, 0.22f, 0.012f, 0.04f, 0.014f, -0.04f)
            part(vmGun, 0.55f, 0.018f, 0.016f, 0.07f, 0.006f)
            part(vmGun, 0.82f, 0.01f, 0.01f, 0.045f, 0.004f)
            part(vmGun, 0.96f, 0.014f, 0.014f, 0.012f, 0.002f)
            part(vmGun, 0.34f, 0.008f, 0.006f, 0.06f, 0.034f)
            part(vmGun, 0.4f, 0.016f, 0.012f, 0.02f, 0.05f)
            part(vmGlow, 0.4f, 0.005f, 0.005f, 0.004f, 0.05f)
            val well = place(axis(0.3f))
            cube(vmMag, Pt(well.x, well.y - 0.065f - magDrop, well.z), 0.013f, 0.045f, 0.016f)
            glove(place(axis(0.2f).let { Pt(it.x + 0.018f, it.y - 0.045f, it.z) }), place(Pt(0.32f, -0.18f, -0.24f)), true)
            glove(place(axis(0.58f).let { Pt(it.x, it.y - 0.012f, it.z) }), place(Pt(0.18f, -0.17f, -0.5f)), false)
        }
    }

    private fun glove(palm: Pt, elbow: Pt, primary: Boolean) {
        cube(vmHand, palm, 0.02f, 0.018f, 0.022f)
        cube(vmHand, Pt(palm.x, palm.y + 0.012f, palm.z - 0.03f), 0.016f, 0.01f, 0.012f)
        if (primary) cube(vmHand, Pt(palm.x + 0.02f, palm.y + 0.01f, palm.z), 0.01f, 0.012f, 0.01f)
        val steps = 4
        for (i in 1..steps) {
            val t = i / steps.toFloat()
            val p = mixPt(palm, elbow, t)
            val r = 0.016f + t * 0.008f
            cube(vmHand, p, r, r, r * 1.15f)
        }
    }

    private fun glyph(canvas: android.graphics.Canvas, kind: String, x: Float, y: Float, s: Float, paint: android.graphics.Paint) {
        when (kind) {
            "cross" -> {
                canvas.drawCircle(x, y, s * 0.55f, paint)
                canvas.drawLine(x - s, y, x - s * 0.25f, y, paint)
                canvas.drawLine(x + s * 0.25f, y, x + s, y, paint)
                canvas.drawLine(x, y - s, x, y - s * 0.25f, paint)
                canvas.drawLine(x, y + s * 0.25f, x, y + s, paint)
            }
            "chevron" -> {
                canvas.drawLine(x - s, y - s * 0.35f, x, y + s * 0.45f, paint)
                canvas.drawLine(x, y + s * 0.45f, x + s, y - s * 0.35f, paint)
            }
            "hand" -> {
                canvas.drawRoundRect(x - s * 0.35f, y - s * 0.2f, x + s * 0.45f, y + s * 0.55f, 6f, 6f, paint)
                canvas.drawLine(x - s * 0.2f, y - s * 0.2f, x - s * 0.2f, y - s * 0.7f, paint)
                canvas.drawLine(x, y - s * 0.2f, x, y - s * 0.85f, paint)
                canvas.drawLine(x + s * 0.2f, y - s * 0.2f, x + s * 0.2f, y - s * 0.7f, paint)
            }
            "mag" -> canvas.drawRoundRect(x - s * 0.38f, y - s * 0.7f, x + s * 0.38f, y + s * 0.7f, 4f, 4f, paint)
            "bullet" -> {
                canvas.drawCircle(x, y - s * 0.35f, s * 0.28f, paint)
                canvas.drawRect(x - s * 0.16f, y - s * 0.2f, x + s * 0.16f, y + s * 0.7f, paint)
            }
            "smg" -> {
                canvas.drawLine(x - s, y, x + s * 0.9f, y - s * 0.15f, paint)
                canvas.drawLine(x - s * 0.2f, y, x - s * 0.05f, y + s * 0.7f, paint)
            }
            "pistol" -> {
                canvas.drawLine(x - s * 0.2f, y - s * 0.2f, x + s, y - s * 0.2f, paint)
                canvas.drawLine(x, y - s * 0.2f, x - s * 0.15f, y + s * 0.75f, paint)
            }
            else -> {
                canvas.drawLine(x - s, y + s * 0.1f, x + s, y - s * 0.15f, paint)
                canvas.drawLine(x - s * 0.7f, y + s * 0.1f, x - s * 0.85f, y + s * 0.45f, paint)
                canvas.drawLine(x - s * 0.15f, y, x - s * 0.05f, y + s * 0.65f, paint)
            }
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
        val shadows = draw.quality != "low"
        val poseName = FrameGrab.pose()?.name
        var nearest = -1
        var nearestD = 1e9f
        for (i in draw.actors.indices) {
            val actor = draw.actors[i]
            if (actor.human || !actor.alive) continue
            val dx = actor.x - eyeX
            val dz = actor.y - eyeZ
            val d = dx * dx + dz * dz
            if (d < nearestD) { nearestD = d; nearest = i }
        }
        for (index in draw.actors.indices) {
            val actor = draw.actors[index]
            if (actor.human && actor.alive) continue
            val moving = index < lastPos.size && distance(lastPos[index], actor) > 0.012f
            if (index < walk.size) {
                walk[index] = if (moving && actor.alive) walk[index] + 0.22f else walk[index] * 0.85f
            }
            val team = if (actor.horde != null) floatArrayOf(0.45f, 0.85f, 0.25f)
                else if (actor.team == Team.NORDLICHT) floatArrayOf(0.15f, 0.45f, 1f)
                else floatArrayOf(1f, 0.38f, 0.05f)
            val hit = System.nanoTime() < hitUntil && kotlin.math.abs(actor.x - spark[0]) < 1.4f && kotlin.math.abs(actor.y - spark[2]) < 1.4f
            val wash = if (hit) 0.5f else 0f
            if (index < death.size) {
                death[index] = if (actor.alive) death[index] * 0.8f else (death[index] + 0.032f).coerceAtMost(1f)
            }
            val model = FloatArray(16)
            val mvpA = FloatArray(16)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, actor.x, actor.feet + if (index < death.size) death[index] * 0.15f else 0f, actor.y)
            Matrix.rotateM(model, 0, -actor.yaw - 90f, 0f, 1f, 0f)
            if (index < death.size && death[index] > 0.02f) {
                Matrix.rotateM(model, 0, death[index] * 80f, 1f, 0f, 0f)
            }
            val bob = if (actor.alive && index < walk.size) sin(walk[index]) * 0.03f else 0f
            Matrix.translateM(model, 0, 0f, bob, 0f)
            Matrix.multiplyMM(mvpA, 0, mvp, 0, model, 0)
            val running = actor.alive && index < walk.size && walk[index] > 0.35f && figures.size > 2
            val body: IndexedMesh
            val pants: IndexedMesh
            val head: IndexedMesh
            if (running) {
                val runN = figures.size - 1
                val cycle = walk[index] * 1.2f
                val wrapped = cycle % runN
                val i0 = wrapped.toInt()
                val u = wrapped - i0
                val a = figures[1 + i0]
                val b = figures[1 + (i0 + 1) % runN]
                mixPart(mixBody, a.body, b.body, u)
                mixPart(mixPants, a.pants, b.pants, u)
                mixPart(mixHead, a.head, b.head, u)
                body = mixBody
                pants = mixPants
                head = mixHead
            } else {
                val fig = figures[0]
                body = fig.body.mesh
                pants = fig.pants.mesh
                head = fig.head.mesh
            }
            GLES20.glUniform1f(actorLoc, 1f)
            bind(whiteTex)
            fun mix(c: Float) = c * (1f - wash) + wash
            tint(mix(team[0]), mix(team[1]), mix(team[2]), 0.4f, 1f)
            body.draw(mvpLoc, modelLoc, mvpA, model)
            vestMesh.draw(mvpLoc, modelLoc, mvpA, model)
            helmMesh.draw(mvpLoc, modelLoc, mvpA, model)
            tint(0.08f, 0.08f, 0.09f, 0f, 1f)
            pants.draw(mvpLoc, modelLoc, mvpA, model)
            tint(0.62f, 0.48f, 0.38f, 0f, 1f)
            head.draw(mvpLoc, modelLoc, mvpA, model)
            tint(0.169f, 0.176f, 0.192f, 0f, 1f)
            carried.draw(mvpLoc, modelLoc, mvpA, model)
            GLES20.glUniform1f(actorLoc, 0f)
            if (shadows && actor.alive) {
                dynamic.clear()
                val y = actor.feet + 0.03f
                dynamic.box(actor.x - 0.35f, y, actor.y - 0.22f, actor.x + 0.35f, y + 0.02f, actor.y + 0.22f, 1f)
                dynamic.upload()
                bind(floor)
                tint(0.15f, 0.15f, 0.16f, 0f, 0.7f)
                dynamic.draw(mvpLoc, modelLoc, mvp, ident)
            }
        }
        val showTracer = poseName == "shot" || (flash > 0.25f && sparkLife > 0.2f)
        if (showTracer) {
            var tx = spark[0]; var ty = spark[1]; var tz = spark[2]
            if (poseName == "shot") {
                var best = 1e9f
                for (actor in draw.actors) {
                    if (actor.human) continue
                    val dx = actor.x - eyeX; val dz = actor.y - eyeZ
                    val d = dx * dx + dz * dz
                    if (d < best) { best = d; tx = actor.x; ty = actor.feet + 1.2f; tz = actor.y }
                }
            }
            dynamic.clear()
            val steps = 8
            for (s in 1 until steps) {
                val t = s / steps.toFloat()
                val x = eyeX + (tx - eyeX) * t
                val y = eyeY + (ty - eyeY) * t
                val z = eyeZ + (tz - eyeZ) * t
                dynamic.box(x - 0.02f, y - 0.02f, z - 0.02f, x + 0.02f, y + 0.02f, z + 0.02f, 1f)
            }
            dynamic.upload()
            bind(whiteTex)
            tint(1f, 0.82f, 0.4f, 2.4f, 1f)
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

    private class PartBuf(val mesh: IndexedMesh, val vert: FloatArray, val index: IntArray)
    private class FigurePose(val body: PartBuf, val pants: PartBuf, val head: PartBuf)
    private val mixBody = IndexedMesh()
    private val mixPants = IndexedMesh()
    private val mixHead = IndexedMesh()

    private fun loadFigure(bytes: ByteArray) {
        val bb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val magic = bb.int
        if (magic != 0x4749464C) return
        val poseCount = bb.int
        val built = ArrayList<FigurePose>()
        repeat(poseCount) {
            val vc = bb.int
            val ic = bb.int
            val pos = FloatArray(vc * 3)
            val nrm = FloatArray(vc * 3)
            for (v in 0 until vc) {
                pos[v * 3] = bb.float
                pos[v * 3 + 1] = bb.float
                pos[v * 3 + 2] = bb.float
                nrm[v * 3] = bb.float
                nrm[v * 3 + 1] = bb.float
                nrm[v * 3 + 2] = bb.float
            }
            val part = ByteArray(vc)
            bb.get(part)
            val idx = IntArray(ic)
            for (i in 0 until ic) idx[i] = bb.short.toInt() and 0xFFFF
            built.add(FigurePose(sliceMesh(pos, nrm, idx, part, 0), sliceMesh(pos, nrm, idx, part, 1), sliceMesh(pos, nrm, idx, part, 2)))
        }
        figures = built
        fun vec() = floatArrayOf(bb.float, bb.float, bb.float)
        val left = vec()
        val right = vec()
        headPt = vec()
        chestPt = vec()
        handPt = floatArrayOf((left[0] + right[0]) * 0.5f, (left[1] + right[1]) * 0.5f, (left[2] + right[2]) * 0.5f)
        vestMesh = boxGpu(chestPt[0], chestPt[1], chestPt[2], 0.2f, 0.2f, 0.14f, floatArrayOf(1f, 1f, 1f), false, false).mesh
        helmMesh = boxGpu(headPt[0], headPt[1] + 0.02f, headPt[2], 0.13f, 0.09f, 0.14f, floatArrayOf(1f, 1f, 1f), false, false).mesh
    }

    private fun mixPart(dst: IndexedMesh, a: PartBuf, b: PartBuf, u: Float) {
        val out = FloatArray(a.vert.size)
        val k = 1f - u
        var i = 0
        while (i < out.size) {
            out[i] = a.vert[i] * k + b.vert[i] * u
            i++
        }
        dst.upload(out, a.index)
    }

    private fun sliceMesh(pos: FloatArray, nrm: FloatArray, idx: IntArray, part: ByteArray, want: Int): PartBuf {
        val map = HashMap<Int, Int>()
        val keep = ArrayList<Int>()
        var t = 0
        while (t + 2 < idx.size) {
            val a = idx[t]
            val b = idx[t + 1]
            val c = idx[t + 2]
            val pa = part[a].toInt()
            val pb = part[b].toInt()
            val pc = part[c].toInt()
            if (pa == want || pb == want || pc == want) {
                keep.add(a); keep.add(b); keep.add(c)
            }
            t += 3
        }
        val interleaved = FloatArray(keep.size * 8)
        val index = IntArray(keep.size)
        var o = 0
        for (i in keep.indices) {
            val src = keep[i]
            val id = map.getOrPut(src) {
                val at = map.size
                val p = src * 3
                val b = at * 8
                interleaved[b] = pos[p]
                interleaved[b + 1] = pos[p + 1]
                interleaved[b + 2] = pos[p + 2]
                interleaved[b + 3] = nrm[p]
                interleaved[b + 4] = nrm[p + 1]
                interleaved[b + 5] = nrm[p + 2]
                at
            }
            index[i] = id
            o++
        }
        val mesh = IndexedMesh()
        val packed = interleaved.copyOf(map.size * 8)
        val packedIndex = index.copyOf(keep.size)
        mesh.upload(packed, packedIndex)
        return PartBuf(mesh, packed, packedIndex)
    }

    private fun carryRifle(parts: List<MeshPart>): IndexedMesh {
        var minX = 1e9f; var maxX = -1e9f; var minY = 1e9f; var maxY = -1e9f; var minZ = 1e9f; var maxZ = -1e9f
        for (part in parts) {
            var i = 0
            while (i < part.positions.size) {
                val x = part.positions[i]; val y = part.positions[i + 1]; val z = part.positions[i + 2]
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
                i += 3
            }
        }
        val scale = 0.62f / (maxX - minX).coerceAtLeast(0.001f)
        val midY = (minY + maxY) * 0.5f
        val midZ = (minZ + maxZ) * 0.5f
        var count = 0
        for (part in parts) count += part.indices.size
        val interleaved = FloatArray(count * 8)
        val index = IntArray(count)
        var v = 0
        var ii = 0
        for (part in parts) {
            val base = v
            var i = 0
            while (i < part.positions.size) {
                val o = v * 8
                interleaved[o] = (part.positions[i] - minX) * scale + handPt[0] - 0.05f
                interleaved[o + 1] = (part.positions[i + 1] - midY) * scale + handPt[1] + 0.04f
                interleaved[o + 2] = (part.positions[i + 2] - midZ) * scale + handPt[2]
                interleaved[o + 3] = 0f
                interleaved[o + 4] = 1f
                interleaved[o + 5] = 0f
                v += 1
                i += 3
            }
            for (id in part.indices) index[ii++] = base + id
        }
        val mesh = IndexedMesh()
        mesh.upload(interleaved, index)
        return mesh
    }

    private fun unitQuad(): IndexedMesh {
        val v = floatArrayOf(
            -1f, -1f, 0f, 0f, 0f, 1f, 0f, 1f,
            1f, -1f, 0f, 0f, 0f, 1f, 1f, 1f,
            1f, 1f, 0f, 0f, 0f, 1f, 1f, 0f,
            -1f, 1f, 0f, 0f, 0f, 1f, 0f, 0f
        )
        val mesh = IndexedMesh()
        mesh.upload(v, intArrayOf(0, 1, 2, 0, 2, 3))
        return mesh
    }

    private fun makeStar(): Int {
        val s = 64
        val bmp = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888)
        val pix = IntArray(s * s)
        for (y in 0 until s) {
            for (x in 0 until s) {
                val dx = (x + 0.5f) / s * 2f - 1f
                val dy = (y + 0.5f) / s * 2f - 1f
                val r = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtMost(1f)
                val bar = if (kotlin.math.abs(dx) < 0.11f || kotlin.math.abs(dy) < 0.11f) (1f - r) else 0f
                val diag = if (kotlin.math.abs(kotlin.math.abs(dx) - kotlin.math.abs(dy)) < 0.09f) (1f - r) * 0.7f else 0f
                val core = kotlin.math.exp(-r * r * 8.0).toFloat()
                val v = (bar + diag + core).coerceIn(0f, 1f)
                val c = (v * 255f).toInt()
                pix[y * s + x] = (255 shl 24) or (c shl 16) or (c shl 8) or c
            }
        }
        bmp.setPixels(pix, 0, s, 0, 0, s, s)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return ids[0]
    }

    private fun drawMuzzleStar(muzzle: FloatArray, gunModel: FloatArray, strength: Float) {
        val vmProj = FloatArray(16)
        val vmView = FloatArray(16)
        val vp = IntArray(4)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, vp, 0)
        val aspect = vp[2].toFloat() / vp[3].coerceAtLeast(1)
        Matrix.perspectiveM(vmProj, 0, 55f, aspect, 0.02f, 8f)
        Matrix.setLookAtM(vmView, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        bind(starTex)
        tint(1f, 0.78f, 0.32f, 4f, strength)
        val local = FloatArray(16)
        val placed = FloatArray(16)
        val mvpStar = FloatArray(16)
        val viewModel = FloatArray(16)
        val angles = floatArrayOf(18f, 63f, 121f)
        val scales = floatArrayOf(0.22f, 0.15f, 0.10f)
        for (i in angles.indices) {
            Matrix.setIdentityM(local, 0)
            Matrix.translateM(local, 0, muzzle[0], muzzle[1], muzzle[2])
            Matrix.rotateM(local, 0, angles[i], 0f, 0f, 1f)
            Matrix.scaleM(local, 0, scales[i], scales[i], 1f)
            Matrix.multiplyMM(placed, 0, gunModel, 0, local, 0)
            Matrix.multiplyMM(viewModel, 0, vmView, 0, placed, 0)
            Matrix.multiplyMM(mvpStar, 0, vmProj, 0, viewModel, 0)
            starQuad.draw(mvpLoc, modelLoc, mvpStar, placed)
        }
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun solidTex(): Int {
        val bmp = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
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

        fun limb(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float) {
            val segs = 14
            val dx = bx - ax
            val dy = by - ay
            val dz = bz - az
            val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
            val ux = dx / len
            val uy = dy / len
            val uz = dz / len
            val hx = if (kotlin.math.abs(uy) < 0.9f) 0f else 1f
            val hy = if (kotlin.math.abs(uy) < 0.9f) 1f else 0f
            var sx = uy * 0f - uz * hy
            var sy = uz * hx - ux * 0f
            var sz = ux * hy - uy * hx
            val sl = kotlin.math.sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-4f)
            sx /= sl; sy /= sl; sz /= sl
            val tx = uy * sz - uz * sy
            val ty = uz * sx - ux * sz
            val tz = ux * sy - uy * sx
            val rings = Array(2) { FloatArray(segs * 3) }
            val radii = floatArrayOf(r0, r1)
            val origins = arrayOf(floatArrayOf(ax, ay, az), floatArrayOf(bx, by, bz))
            for (ring in 0..1) {
                for (s in 0 until segs) {
                    val a = s / segs.toFloat() * (Math.PI.toFloat() * 2f)
                    val c = kotlin.math.cos(a) * radii[ring]
                    val si = kotlin.math.sin(a) * radii[ring]
                    rings[ring][s * 3] = origins[ring][0] + sx * c + tx * si
                    rings[ring][s * 3 + 1] = origins[ring][1] + sy * c + ty * si
                    rings[ring][s * 3 + 2] = origins[ring][2] + sz * c + tz * si
                }
            }
            for (s in 0 until segs) {
                val n = (s + 1) % segs
                fun put(ring: Int, i: Int) {
                    val px = rings[ring][i * 3]
                    val py = rings[ring][i * 3 + 1]
                    val pz = rings[ring][i * 3 + 2]
                    val ox = origins[ring][0]
                    val oy = origins[ring][1]
                    val oz = origins[ring][2]
                    vert(px, py, pz, px - ox, py - oy, pz - oz, 0f, 0f)
                }
                put(0, s); put(1, s); put(1, n)
                put(0, s); put(1, n); put(0, n)
            }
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

        fun upload(interleaved: FloatArray, index: IntArray) {
            if (interleaved.isEmpty() || index.isEmpty()) return
            val fb = ByteBuffer.allocateDirect(interleaved.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            fb.put(interleaved)
            fb.position(0)
            val sb = ByteBuffer.allocateDirect(index.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
            for (i in index) sb.put(i.toShort())
            sb.position(0)
            if (vbo == 0) {
                val ids = IntArray(2)
                GLES20.glGenBuffers(2, ids, 0)
                vbo = ids[0]
                ibo = ids[1]
            }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, interleaved.size * 4, fb, GLES20.GL_STATIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, index.size * 2, sb, GLES20.GL_STATIC_DRAW)
            count = index.size
        }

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
            uniform float uVm;
            uniform float uFlash;
            uniform float uActor;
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
                if (uVm > 0.5) {
                    vec3 key = normalize(vec3(0.25, 0.85, 0.45));
                    float ndk = max(dot(n, key), 0.0);
                    vec3 albedoVm = texture(uTex, vUv).rgb * uTint;
                    vec3 litVm = albedoVm * (vec3(0.22, 0.22, 0.22) + vec3(0.85, 0.84, 0.80) * ndk);
                    float edge = pow(1.0 - max(dot(n, normalize(vec3(0.0, 0.15, 0.99))), 0.0), 1.5);
                    litVm *= mix(1.0, 0.22, edge);
                    float spec = pow(max(dot(n, normalize(vec3(0.2, 0.45, 0.87))), 0.0), 22.0);
                    litVm += vec3(0.85, 0.84, 0.80) * spec * 0.45;
                    float muzzle = max(dot(n, normalize(vec3(0.05, 0.0, -1.0))), 0.0);
                    litVm += vec3(1.0, 0.86, 0.45) * uFlash * muzzle;
                    litVm += albedoVm * uEmit;
                    fragColor = vec4(litVm, uAlpha);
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
                if (uActor > 0.5) {
                    float rim = pow(1.0 - abs(dot(n, normalize(vec3(0.2, 0.45, 0.85)))), 2.0);
                    lit += vec3(0.92, 0.95, 1.0) * rim * 0.45;
                }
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
            uniform float uVm;
            uniform float uFlash;
            uniform float uActor;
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
                if (uVm > 0.5) {
                    vec3 key = normalize(vec3(0.25, 0.85, 0.45));
                    float ndk = max(dot(n, key), 0.0);
                    vec3 albedoVm = texture2D(uTex, vUv).rgb * uTint;
                    vec3 litVm = albedoVm * (vec3(0.22, 0.22, 0.22) + vec3(0.85, 0.84, 0.80) * ndk);
                    float edge = pow(1.0 - max(dot(n, normalize(vec3(0.0, 0.15, 0.99))), 0.0), 1.5);
                    litVm *= mix(1.0, 0.22, edge);
                    float spec = pow(max(dot(n, normalize(vec3(0.2, 0.45, 0.87))), 0.0), 22.0);
                    litVm += vec3(0.85, 0.84, 0.80) * spec * 0.45;
                    float muzzle = max(dot(n, normalize(vec3(0.05, 0.0, -1.0))), 0.0);
                    litVm += vec3(1.0, 0.86, 0.45) * uFlash * muzzle;
                    litVm += albedoVm * uEmit;
                    gl_FragColor = vec4(litVm, uAlpha);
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
                if (uActor > 0.5) {
                    float rim = pow(1.0 - abs(dot(n, normalize(vec3(0.2, 0.45, 0.85)))), 2.0);
                    lit += vec3(0.92, 0.95, 1.0) * rim * 0.45;
                }
                float fog = clamp((vDist - 20.0) / 50.0, 0.0, 0.16);
                gl_FragColor = vec4(mix(lit, vec3(0.76, 0.82, 0.88), fog * (1.0 - uEmit)), uAlpha);
            }
        """.trimIndent()
    }
}
