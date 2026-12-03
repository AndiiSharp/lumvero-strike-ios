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
data class GrabPose(val name: String, val x: Float, val eyeY: Float, val z: Float, val yaw: Float, val pitch: Float)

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
        fun eye(col: Int, row: Int, yaw: Float, pitch: Float, name: String): GrabPose {
            val floor = map.cells[row * map.width + col].floor / 1000f
            return GrabPose(name, (col + 0.5f) * 2f, floor + 1.56f, (row + 0.5f) * 2f, yaw, pitch)
        }
        poses = if (map.id == MapId.WERKHOF) {
            listOf(
                eye(3, 6, 14f, -5f, "spawn"),
                eye(6, 8, 22f, -6f, "mid"),
                eye(17, 9, 214f, -24f, "catwalk"),
                GrabPose("overview", 16f, 26f, 10f, 62f, -70f)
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
    private var texLoc = 0
    private val view = FloatArray(16)
    private val proj = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val ident = FloatArray(16)
    private var doorKey = "\u0000"
    private var lastFov = -1f
    private val floors = StreamMesh()
    private val walls = StreamMesh()
    private val crates = StreamMesh()
    private val metals = StreamMesh()
    private val lamps = StreamMesh()
    private val paint = StreamMesh()
    private val guides = StreamMesh()
    private val shade = StreamMesh()
    private val far = StreamMesh()
    private val skyMesh = StreamMesh()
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
        texLoc = GLES20.glGetUniformLocation(program, "uTex")
        Matrix.setIdentityM(ident, 0)
        GLES20.glClearColor(0.28f, 0.34f, 0.40f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        floors.create(); walls.create(); crates.create(); metals.create(); lamps.create()
        paint.create(); guides.create(); shade.create(); far.create()
        dynamic.create()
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
        if (draw.fov.toFloat() != lastFov) {
            lastFov = draw.fov.toFloat()
            Matrix.perspectiveM(proj, 0, lastFov, aspect, 0.06f, 90f)
        }
        val doors = draw.openDoors.joinToString(",")
        if (doors != doorKey) {
            doorKey = doors
            rebuildWorld(draw)
        }
        camera(draw)
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        GLES20.glClearColor(0.55f, 0.70f, 0.86f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (program == 0) return
        GLES20.glUseProgram(program)
        GLES20.glUniform1i(texLoc, 0)
        cap(1f)
        tint(0.22f, 0.26f, 0.32f, 0.35f, 1f)
        bind(wall); far.draw(mvpLoc, modelLoc, mvp, ident)
        tint(1f, 1f, 1f, 0f, 1f)
        cap(0.42f)
        bind(floor); floors.draw(mvpLoc, modelLoc, mvp, ident)
        cap(1f)
        tint(0.18f, 0.18f, 0.2f, 0f, 1f)
        bind(floor); shade.draw(mvpLoc, modelLoc, mvp, ident)
        tint(1f, 1f, 1f, 0f, 1f)
        bind(wall); walls.draw(mvpLoc, modelLoc, mvp, ident)
        bind(crate); crates.draw(mvpLoc, modelLoc, mvp, ident)
        bind(metal); metals.draw(mvpLoc, modelLoc, mvp, ident)
        tint(0.91f, 0.89f, 0.84f, 0.05f, 1f)
        bind(metal); guides.draw(mvpLoc, modelLoc, mvp, ident)
        tint(0.886f, 0.341f, 0.118f, 0.25f, 1f)
        bind(metal); paint.draw(mvpLoc, modelLoc, mvp, ident)
        tint(1f, 1f, 1f, 0f, 1f)
        if (draw.quality != "low") {
            tint(1f, 0.62f, 0.28f, 1.4f, 1f)
            bind(metal); lamps.draw(mvpLoc, modelLoc, mvp, ident)
            tint(1f, 1f, 1f, 0f, 1f)
        }
        drawActors(draw)
        if (FrameGrab.pose() == null) drawWeapon(draw, aspect)
        grabFrame()
    }

    private fun drawSky() {
        if (skyMesh.tris == 0) {
            skyMesh.box(-48f, -4f, -48f, 48f, 32f, 48f, 160f)
            skyMesh.upload()
        }
        bind(sky)
        tint(1f, 1f, 1f, 1f, 1f)
        GLES20.glDepthMask(false)
        skyMesh.draw(mvpLoc, modelLoc, mvp, ident)
        GLES20.glDepthMask(true)
    }

    private fun drawWeapon(draw: DrawState, aspect: Float) {
        val eye = draw.actors.getOrNull(0) ?: return
        if (!eye.alive) return
        val klass = WeaponTable.stats(digital.lumvero.strike.core.weapons.WeaponId.from(draw.weaponRaw)).klass
        val mesh = if (klass == WeaponClass.PISTOL || klass == WeaponClass.KNIFE) pistol else gun
        if (mesh.count == 0) return
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        val vmProj = FloatArray(16)
        val vmView = FloatArray(16)
        val vmModel = FloatArray(16)
        val vmMvp = FloatArray(16)
        Matrix.perspectiveM(vmProj, 0, 42f, aspect, 0.02f, 8f)
        Matrix.setLookAtM(vmView, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
        val kick = recoil
        val sway = if (draw.reduced) 0f else sin(clock * 2.2f) * 0.008f
        Matrix.setIdentityM(vmModel, 0)
        Matrix.translateM(vmModel, 0, 0.16f + sway, -0.18f - kick * 0.03f, -0.42f + kick * 0.05f)
        Matrix.rotateM(vmModel, 0, -8f - kick * 14f, 1f, 0f, 0f)
        Matrix.rotateM(vmModel, 0, 180f, 0f, 1f, 0f)
        val scale = if (klass == WeaponClass.PISTOL) 0.22f else 0.26f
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
        floors.clear(); walls.clear(); crates.clear(); metals.clear(); lamps.clear()
        paint.clear(); guides.clear(); shade.clear(); far.clear()
        skyline()
        for (prop in session.sim.map.props) {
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
        if (draw.quality != "low") {
            val map = session.sim.map
            for (index in map.cells.indices) {
                if (!map.cells[index].walkable || index % 9 != 0) continue
                val col = index % map.width
                val row = index / map.width
                val x = col * 2f + 0.2f
                val z = row * 2f + 0.2f
                lamps.box(x, 2.35f, z, x + 0.16f, 2.55f, z + 0.16f, 1f)
            }
        }
        dressSlice()
        floors.upload(); walls.upload(); crates.upload(); metals.upload(); lamps.upload()
        paint.upload(); guides.upload(); shade.upload(); far.upload()
    }

    private fun skyline() {
        val blocks = arrayOf(
            floatArrayOf(-18f, 0f, 8f, -6f, 7f, 22f),
            floatArrayOf(-14f, 0f, 24f, -4f, 11f, 34f),
            floatArrayOf(4f, 0f, -12f, 16f, 6f, -2f),
            floatArrayOf(22f, 0f, -14f, 36f, 9f, -3f),
            floatArrayOf(40f, 0f, 6f, 52f, 8f, 18f),
            floatArrayOf(38f, 0f, 22f, 50f, 13f, 36f),
            floatArrayOf(6f, 0f, 36f, 20f, 5f, 46f),
            floatArrayOf(-8f, 0f, 40f, 8f, 4f, 52f)
        )
        for (b in blocks) far.box(b[0], b[1], b[2], b[3], b[4], b[5], 8f)
        far.box(-24f, 0f, -8f, 58f, 2.2f, 56f, 12f)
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
        if (y0 < 0.25f) {
            shade.box(x0 - 0.45f, y0, z0 - 0.45f, x1 + 0.45f, y0 + 0.03f, z1 + 0.45f, 1f)
        }
        val band = !partial && (x0.toInt() + z0.toInt()) % 3 == 0
        if (band) {
            metals.box(x0 - 0.04f, y0 + 1.15f, z0 - 0.04f, x1 + 0.04f, y0 + 1.55f, z1 + 0.04f, 0.6f)
        }
        if (!partial || y0 > 1.5f) {
            val south = z0 > 16f
            val stripe = if (south) paint else guides
            stripe.box(x0 - 0.02f, y1 - 0.22f, z0 - 0.02f, x1 + 0.02f, y1 - 0.06f, z1 + 0.02f, 1f)
        }
    }

    private fun cover(prop: PropBox) {
        val x0 = prop.minX / 1000f
        val z0 = prop.minY / 1000f
        val x1 = prop.maxX / 1000f
        val z1 = prop.maxY / 1000f
        val y0 = prop.minZ / 1000f
        val kind = ((x0.toInt() * 3) + z0.toInt()) % 5
        shade.box(x0 - 0.15f, y0, z0 - 0.15f, x1 + 0.15f, y0 + 0.035f, z1 + 0.15f, 1f)
        when (kind) {
            0 -> {
                paint.box(x0 + 0.08f, y0, z0 + 0.12f, x1 - 0.08f, y0 + 1.45f, z1 - 0.12f, 1f)
                metals.box(x0 + 0.08f, y0 + 0.35f, z0 + 0.08f, x1 - 0.08f, y0 + 0.48f, z1 - 0.08f, 0.4f)
                metals.box(x0 + 0.08f, y0 + 0.9f, z0 + 0.08f, x1 - 0.08f, y0 + 1.02f, z1 - 0.08f, 0.4f)
            }
            1 -> {
                crates.box(x0 + 0.15f, y0, z0 + 0.2f, x1 - 0.15f, y0 + 0.72f, z1 - 0.15f, 0.7f)
                crates.box(x0 + 0.4f, y0 + 0.72f, z0 + 0.45f, x1 - 0.35f, y0 + 1.28f, z1 - 0.4f, 0.55f)
                metals.box(x0 + 0.12f, y0, z0 + 0.16f, x0 + 0.22f, y0 + 0.72f, z0 + 0.28f, 0.2f)
                metals.box(x1 - 0.22f, y0, z1 - 0.28f, x1 - 0.12f, y0 + 0.72f, z1 - 0.16f, 0.2f)
            }
            2 -> {
                crates.box(x0 + 0.25f, y0, z0 + 0.35f, x0 + 0.85f, y0 + 0.95f, z0 + 0.95f, 0.4f)
                crates.box(x0 + 1.05f, y0, z0 + 0.5f, x1 - 0.2f, y0 + 1.05f, z0 + 1.15f, 0.4f)
                crates.box(x0 + 0.55f, y0, z0 + 1.15f, x0 + 1.2f, y0 + 0.8f, z1 - 0.2f, 0.4f)
            }
            3 -> {
                walls.box(x0 + 0.15f, y0, z0 + 0.35f, x1 - 0.15f, y0 + 1.05f, z1 - 0.25f, 0.8f)
                walls.box(x0 + 0.35f, y0 + 1.05f, z0 + 0.55f, x0 + 1.15f, y0 + 1.35f, z0 + 1.2f, 0.5f)
            }
            else -> {
                crates.box(x0 + 0.18f, y0, z0 + 0.22f, x1 - 0.18f, y0 + 1.15f, z1 - 0.22f, 0.65f)
                metals.box(x0 + 0.12f, y0, z0 + 0.16f, x0 + 0.28f, y0 + 1.15f, z0 + 0.32f, 0.2f)
                metals.box(x1 - 0.28f, y0, z0 + 0.16f, x1 - 0.12f, y0 + 1.15f, z0 + 0.32f, 0.2f)
                metals.box(x0 + 0.12f, y0, z1 - 0.32f, x0 + 0.28f, y0 + 1.15f, z1 - 0.16f, 0.2f)
                metals.box(x1 - 0.28f, y0, z1 - 0.32f, x1 - 0.12f, y0 + 1.15f, z1 - 0.16f, 0.2f)
            }
        }
    }

    private fun sandbags(prop: PropBox) {
        val x0 = prop.minX / 1000f
        val z0 = prop.minY / 1000f
        val y0 = prop.minZ / 1000f
        shade.box(x0 - 0.05f, y0, z0 - 0.05f, x0 + 2.05f, y0 + 0.03f, z0 + 2.05f, 1f)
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
                val y = floor + 0.03f
                val cx = x0 + 1f
                val cz = z0 + 1f
                if (ch !in "#cwMH" && (col == 3 || col == 8 || col == 13)) {
                    guides.box(x0 + 0.86f, y, z0 + 0.2f, x0 + 1.14f, y + 0.012f, z0 + 1.8f, 1f)
                }
                if ((row == 6 || row == 11) && ch !in "#cwMH") {
                    paint.box(x0 + 0.12f, y + 0.012f, z0 + 0.42f, x0 + 1.88f, y + 0.03f, z0 + 0.62f, 1f)
                    paint.box(x0 + 0.12f, y + 0.012f, z0 + 1.38f, x0 + 1.88f, y + 0.03f, z0 + 1.58f, 1f)
                }
                when (ch) {
                    '+' -> {
                        metals.box(cx - 0.08f, floor, cz - 0.08f, cx + 0.08f, floor + 3.1f, cz + 0.08f, 1f)
                        paint.box(cx - 0.42f, floor + 2.55f, cz - 0.05f, cx + 0.42f, floor + 3.05f, cz + 0.05f, 1f)
                        guides.box(cx - 0.05f, floor + 2.55f, cz - 0.42f, cx + 0.05f, floor + 3.05f, cz + 0.42f, 1f)
                    }
                    'H' -> {
                        metals.box(x0, 1.0f, z0, x0 + 2f, 1.05f, z0 + 2f, 0.4f)
                        metals.box(x0, 2.15f, z0, x0 + 2f, 2.28f, z0 + 2f, 0.4f)
                    }
                    'K' -> {
                        metals.box(x0, floor + 0.9f, z0, x0 + 2f, floor + 0.98f, z0 + 0.08f, 1f)
                        metals.box(x0, floor + 0.48f, z0, x0 + 2f, floor + 0.56f, z0 + 0.08f, 1f)
                        metals.box(x0 + 0.08f, floor, z0, x0 + 0.16f, floor + 0.98f, z0 + 0.1f, 1f)
                        metals.box(x0 + 1.84f, floor, z0, x0 + 1.92f, floor + 0.98f, z0 + 0.1f, 1f)
                    }
                    '1', '2', '3', '4', '5', '6' -> {
                        paint.box(x0 + 0.15f, y, z0 + 1.55f, x0 + 1.85f, y + 0.02f, z0 + 1.78f, 1f)
                    }
                    'm' -> metals.box(x0 + 0.25f, y, z0 + 0.25f, x0 + 1.75f, y + 0.02f, z0 + 1.75f, 0.8f)
                }
            }
        }
        metals.box(12.2f, 2.6f, 6.2f, 14.3f, 4.5f, 8.4f, 1.1f)
        metals.box(12.55f, 4.5f, 6.55f, 13.95f, 4.85f, 8.05f, 0.8f)
        metals.box(13.1f, 4.85f, 7.15f, 13.35f, 5.7f, 7.4f, 0.3f)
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
            out vec3 vN;
            out vec2 vUv;
            out float vDist;
            void main() {
                vec4 world = uModel * vec4(aPos, 1.0);
                vN = mat3(uModel) * aNrm;
                vUv = aUv;
                gl_Position = uMvp * world;
                vDist = length(world.xyz);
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
            in vec3 vN;
            in vec2 vUv;
            in float vDist;
            out vec4 fragColor;
            void main() {
                vec3 n = normalize(vN);
                vec3 sun = normalize(vec3(0.45, 0.82, 0.28));
                float ndl = max(dot(n, sun), 0.0);
                float wrap = max(dot(n, sun) * 0.5 + 0.5, 0.0);
                float hemi = n.y * 0.5 + 0.5;
                vec3 albedo = min(texture(uTex, vUv).rgb * uTint, vec3(uCap));
                vec3 ambient = vec3(0.34, 0.40, 0.50) * mix(0.55, 1.05, hemi);
                vec3 lit = albedo * (ambient + vec3(1.28, 1.02, 0.78) * (ndl * 1.05 + wrap * 0.22));
                vec3 mapped = lit / (vec3(1.0) + lit);
                mapped += albedo * uEmit;
                float fog = clamp((vDist - 11.0) / 20.0, 0.0, 0.5);
                vec3 fogCol = vec3(0.55, 0.66, 0.78);
                fragColor = vec4(mix(mapped, fogCol, fog * (1.0 - uEmit)), uAlpha);
            }
        """.trimIndent()

        private val VERT_100 = """
            attribute vec3 aPos;
            attribute vec3 aNrm;
            attribute vec2 aUv;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            varying vec3 vN;
            varying vec2 vUv;
            varying float vDist;
            void main() {
                vec4 world = uModel * vec4(aPos, 1.0);
                vN = mat3(uModel) * aNrm;
                vUv = aUv;
                gl_Position = uMvp * world;
                vDist = length(world.xyz);
            }
        """.trimIndent()

        private val FRAG_100 = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uTint;
            uniform float uEmit;
            uniform float uAlpha;
            uniform float uCap;
            varying vec3 vN;
            varying vec2 vUv;
            varying float vDist;
            void main() {
                vec3 n = normalize(vN);
                vec3 sun = normalize(vec3(0.45, 0.82, 0.28));
                float ndl = max(dot(n, sun), 0.0);
                float hemi = n.y * 0.5 + 0.5;
                vec3 albedo = min(texture2D(uTex, vUv).rgb * uTint, vec3(uCap));
                vec3 ambient = vec3(0.34, 0.40, 0.50) * mix(0.55, 1.05, hemi);
                vec3 lit = albedo * (ambient + vec3(1.28, 1.02, 0.78) * ndl);
                vec3 mapped = lit / (vec3(1.0) + lit);
                mapped += albedo * uEmit;
                float fog = clamp((vDist - 11.0) / 20.0, 0.0, 0.5);
                gl_FragColor = vec4(mix(mapped, vec3(0.55, 0.66, 0.78), fog * (1.0 - uEmit)), uAlpha);
            }
        """.trimIndent()
    }
}
