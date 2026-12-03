package digital.lumvero.strike.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLSurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import digital.lumvero.strike.Frame
import digital.lumvero.strike.MatchSession
import digital.lumvero.strike.R
import digital.lumvero.strike.core.save.LoadoutPreset
import digital.lumvero.strike.core.save.ProfileSnapshot
import digital.lumvero.strike.core.weapons.AttachmentId
import digital.lumvero.strike.core.weapons.Callout
import digital.lumvero.strike.core.weapons.CamoId
import digital.lumvero.strike.core.weapons.MapId
import digital.lumvero.strike.core.weapons.Mode
import digital.lumvero.strike.core.weapons.Phase
import digital.lumvero.strike.core.weapons.RankTable
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.UnlockTable
import digital.lumvero.strike.core.weapons.WeaponClass
import digital.lumvero.strike.core.weapons.WeaponId
import digital.lumvero.strike.core.weapons.WeaponTable
import digital.lumvero.strike.render.WorldRenderer
import kotlin.math.abs
import kotlin.math.PI

val Ink = Color(0xFF101114)
val Bone = Color(0xFFE8E4DA)
val Hazard = Color(0xFFE2571E)
val Cold = Color(0xFF4C7FA8)

@Composable
fun StrikeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Ink,
            surface = Ink,
            primary = Bone,
            onPrimary = Ink,
            secondary = Hazard,
            tertiary = Cold,
            onBackground = Bone,
            onSurface = Bone
        ),
        content = content
    )
}

sealed interface Screen {
    data object Home : Screen
    data class Maps(val mode: Mode) : Screen
    data class Match(val mode: Mode, val map: MapId, val tutorial: Boolean) : Screen
    data object Loadout : Screen
    data object Profile : Screen
    data object Settings : Screen
    data object About : Screen
}

@Composable
fun HomeScreen(refused: Boolean, open: (Screen) -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChevronMark()
            Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = Bone)
        }
        Text(stringResource(R.string.home_tagline), color = Bone.copy(alpha = 0.75f))
        if (refused) Text(stringResource(R.string.profile_refused), color = Hazard)
        ModeButton(R.string.home_gefecht) {
            open(Screen.Match(Mode.GEFECHT, MapId.WERKHOF, false))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Link(R.string.home_loadout) { open(Screen.Loadout) }
            Link(R.string.home_profile) { open(Screen.Profile) }
            Link(R.string.home_settings) { open(Screen.Settings) }
            Link(R.string.home_about) { open(Screen.About) }
        }
    }
}

@Composable
fun MapScreen(mode: Mode, back: () -> Unit, open: (MapId) -> Unit) {
    Menu(stringResource(R.string.map_pick), back) {
        Text(modeTitle(mode), color = Cold)
        MapChip(MapId.WERKHOF, true, Modifier.fillMaxWidth()) { open(MapId.WERKHOF) }
    }
}

@Composable
fun LoadoutScreen(profile: ProfileSnapshot, back: () -> Unit, edit: (ProfileSnapshot) -> Unit) {
    Menu(stringResource(R.string.home_loadout), back) {
        Text(stringResource(R.string.loadout_note), color = Bone.copy(alpha = 0.7f))
        profile.presets.forEachIndexed { index, preset ->
            Text("${index + 1}  ${weaponName(WeaponId.from(preset.primary))}", color = Bone, fontWeight = FontWeight.Bold)
            FlowChips {
                UnlockTable.primaries(profile.xp).forEach { id ->
                    Mini(weaponName(id), id.raw == preset.primary) {
                        edit(profile.copy(presets = profile.presets.replace(index, preset.copy(primary = id.raw))))
                    }
                }
            }
            val level = UnlockTable.level(profile.weaponXp[preset.primary] ?: 0)
            FlowChips {
                UnlockTable.camos(level).forEach { camo ->
                    Mini(camoName(camo), camo.raw == preset.camo) {
                        edit(profile.copy(presets = profile.presets.replace(index, preset.copy(camo = camo.raw))))
                    }
                }
                UnlockTable.attachments(level).forEach { item ->
                    val on = preset.left == item.raw || preset.right == item.raw
                    Mini(attachName(item), on) {
                        val next = if (preset.left == item.raw) preset.copy(left = preset.right, right = item.raw)
                        else preset.copy(left = item.raw)
                        edit(profile.copy(presets = profile.presets.replace(index, next)))
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(profile: ProfileSnapshot, back: () -> Unit) {
    Menu(stringResource(R.string.home_profile), back) {
        Text(rankName(profile.xp), color = Hazard, style = MaterialTheme.typography.headlineSmall)
        Text("${stringResource(R.string.profile_xp)} ${profile.xp}", color = Bone)
        Text("${stringResource(R.string.profile_kills)} ${profile.kills}", color = Bone)
        Text("${stringResource(R.string.profile_deaths)} ${profile.deaths}", color = Bone)
        Text("${stringResource(R.string.profile_plants)} ${profile.plants}", color = Bone)
        Text("${stringResource(R.string.profile_defuses)} ${profile.defuses}", color = Bone)
        Text("${stringResource(R.string.profile_wins)} ${profile.wins}", color = Bone)
    }
}

@Composable
fun SettingsScreen(profile: ProfileSnapshot, back: () -> Unit, edit: (ProfileSnapshot) -> Unit) {
    val settings = profile.settings
    Menu(stringResource(R.string.home_settings), back) {
        ToggleRow(R.string.settings_haptics, settings.haptics) { edit(profile.copy(settings = settings.copy(haptics = it))) }
        ToggleRow(R.string.settings_subtitles, settings.subtitles) { edit(profile.copy(settings = settings.copy(subtitles = it))) }
        ToggleRow(R.string.settings_motion, settings.reducedMotion) { edit(profile.copy(settings = settings.copy(reducedMotion = it))) }
        ToggleRow(R.string.settings_mirror, settings.leftHand) { edit(profile.copy(settings = settings.copy(leftHand = it))) }
        ToggleRow(R.string.settings_gyro, settings.gyro) { edit(profile.copy(settings = settings.copy(gyro = it))) }
        Text("${stringResource(R.string.settings_fov)} ${settings.fov}", color = Bone)
        Slider(
            value = settings.fov.toFloat(),
            onValueChange = { edit(profile.copy(settings = settings.copy(fov = it.toInt().coerceIn(Tuning.fovMin, Tuning.fovMax)))) },
            valueRange = Tuning.fovMin.toFloat()..Tuning.fovMax.toFloat()
        )
        Text("${stringResource(R.string.settings_tier)} ${settings.tier}", color = Bone)
        Slider(
            value = settings.tier.toFloat(),
            onValueChange = { edit(profile.copy(settings = settings.copy(tier = it.toInt().coerceIn(1, 5)))) },
            valueRange = 1f..5f,
            steps = 3
        )
        Text("${stringResource(R.string.settings_aim)} ${settings.aimAssist}", color = Bone)
        Slider(
            value = settings.aimAssist.toFloat(),
            onValueChange = { edit(profile.copy(settings = settings.copy(aimAssist = it.toInt().coerceIn(0, 3)))) },
            valueRange = 0f..3f,
            steps = 2
        )
        Text(stringResource(R.string.settings_curve), color = Bone)
        FlowChips {
            listOf("linear" to R.string.curve_linear, "mild" to R.string.curve_mild, "strong" to R.string.curve_strong).forEach { (id, label) ->
                Mini(stringResource(label), settings.curve == id) {
                    edit(profile.copy(settings = settings.copy(curve = id)))
                }
            }
        }
        Text(stringResource(R.string.settings_graphics), color = Bone)
        FlowChips {
            listOf("low" to R.string.graphics_low, "medium" to R.string.graphics_medium, "high" to R.string.graphics_high).forEach { (id, label) ->
                Mini(stringResource(label), settings.graphics == id) {
                    edit(profile.copy(settings = settings.copy(graphics = id)))
                }
            }
        }
        Text(stringResource(R.string.settings_palette), color = Bone)
        FlowChips {
            listOf(
                "standard" to R.string.palette_standard,
                "deuteranopia" to R.string.palette_deuteranopia,
                "protanopia" to R.string.palette_protanopia,
                "tritanopia" to R.string.palette_tritanopia
            ).forEach { (id, label) ->
                Mini(stringResource(label), settings.palette == id) {
                    edit(profile.copy(settings = settings.copy(palette = id)))
                }
            }
        }
    }
}

@Composable
fun AboutScreen(back: () -> Unit) {
    Menu(stringResource(R.string.home_about), back) {
        Text(stringResource(R.string.about_body), color = Bone)
        Text(stringResource(R.string.about_offline), color = Bone.copy(alpha = 0.75f))
    }
}

@Composable
fun MatchScreen(
    mode: Mode,
    map: MapId,
    tutorial: Boolean,
    profile: ProfileSnapshot,
    back: (MatchSession) -> Unit
) {
    val context = LocalContext.current
    val preset = profile.presets.firstOrNull() ?: LoadoutPreset.standard
    val session = remember(mode, map, tutorial, profile.seed) {
        MatchSession(
            mode = mode,
            map = map,
            profile = profile,
            primary = WeaponId.from(preset.primary),
            attachments = listOf(AttachmentId.from(preset.left), AttachmentId.from(preset.right)).distinct(),
            camo = CamoId.from(preset.camo),
            tutorial = tutorial,
            context = context.applicationContext
        )
    }
    var frame by remember {
        mutableStateOf(
            Frame(100, 40, Phase.FREEZE, 0, 0, 0, 0, false, 30, 90, 0, null, false, false, 0, 0, WeaponId.LEISTE)
        )
    }
    DisposableEffect(session) {
        session.setListener { frame = it }
        onDispose { }
    }
    DisposableEffect(session, profile.settings.gyro) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyro = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (!profile.settings.gyro || gyro == null) {
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val scale = 65536f / (2f * PI.toFloat()) / 4f
                    session.addLook((-event.values[1] * scale).toInt(), (event.values[0] * scale).toInt(), 0)
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_GAME)
            onDispose { manager.unregisterListener(listener) }
        }
    }
    Box(Modifier.fillMaxSize().background(Ink)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextFactory(WorldRenderer.contextFactory())
                    setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                    setRenderer(WorldRenderer(session, ctx.applicationContext))
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                }
            },
            onRelease = { view ->
                view.onPause()
                session.paused = true
            }
        )
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var last = down.position
                drag(down.id) { change ->
                    val dx = change.position.x - last.x
                    val dy = change.position.y - last.y
                    last = change.position
                    val lean = if (abs(dx) > abs(dy) && abs(dx) < 18f) (dx * 28f).toInt() else 0
                    session.addLook((dx * 7.2f).toInt(), (-dy * 7.2f).toInt(), lean)
                    change.consume()
                }
            }
        })
        Crosshair()
        MatchChrome(frame, tutorial, profile, session) { back(session) }
    }
}

@Composable
private fun MatchChrome(
    frame: Frame,
    tutorial: Boolean,
    profile: ProfileSnapshot,
    session: MatchSession,
    back: () -> Unit
) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp)) {
        Row(
            Modifier.align(Alignment.TopCenter).background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${frame.scoreNord}", color = Cold, fontWeight = FontWeight.Bold)
            Text("   ${clock(frame.phase, frame.phaseTick)}   ", color = Bone)
            Text("${frame.scoreSud}", color = Hazard, fontWeight = FontWeight.Bold)
            if (frame.wave > 0) Text("  ${stringResource(R.string.match_wave)} ${frame.wave}", color = Bone)
        }
        Text(
            stringResource(R.string.common_back),
            color = Bone,
            modifier = Modifier.align(Alignment.TopStart).background(Color.Black.copy(alpha = 0.4f), CircleShape).padding(10.dp).pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    back()
                }
            }
        )
        Column(Modifier.align(Alignment.TopEnd)) {
            frame.feed.forEach { line ->
                Text(line, color = Bone, modifier = Modifier.padding(bottom = 2.dp).background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp))
            }
        }
        if (frame.ended) Text(stringResource(R.string.match_end), color = Hazard, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
        if (tutorial && !frame.tutorialDone) {
            Column(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) {
                Text(stringResource(R.string.tutorial_hint), color = Bone)
                Link(R.string.tutorial_skip) { session.skipTutorial() }
            }
        }
        val callout = frame.callout
        if (profile.settings.subtitles && callout != null) {
            Text(calloutName(callout), color = Bone, modifier = Modifier.align(Alignment.Center).padding(top = 80.dp))
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp, end = 92.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("${frame.health}", color = Bone, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("${frame.ammo}  ${frame.reserve}", color = Bone, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            IconHold(weaponGlyph(frame.weapon), 46.dp, stringResource(R.string.btn_switch)) {
                if (it) session.setSlot((frame.slot + 1) % 6)
            }
        }
        Joystick(Modifier.align(if (profile.settings.leftHand) Alignment.BottomEnd else Alignment.BottomStart)) { x, y -> session.setMove(x, y) }
        IconHold(
            "bullet",
            52.dp,
            stringResource(R.string.btn_fire_alt),
            Modifier.align(if (profile.settings.leftHand) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 18.dp)
        ) { session.setHeld(fire = it) }
        Column(
            Modifier.align(if (profile.settings.leftHand) Alignment.BottomStart else Alignment.BottomEnd),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconHold("cross", 48.dp, stringResource(R.string.btn_ads)) { session.setHeld(ads = it) }
            IconHold("chevron", 48.dp, stringResource(R.string.btn_crouch)) { session.setHeld(crouch = it) }
            IconHold("hand", 48.dp, stringResource(R.string.btn_use)) { session.setHeld(use = it) }
            IconHold("mag", 48.dp, stringResource(R.string.btn_reload)) { if (it) session.tapReload() }
            IconHold("bullet", 78.dp, stringResource(R.string.btn_fire)) { session.setHeld(fire = it) }
        }
    }
}

@Composable
private fun Joystick(modifier: Modifier, onChange: (Int, Int) -> Unit) {
    Box(
        modifier.size(112.dp).background(Color.Black.copy(alpha = 0.28f), CircleShape).border(2.dp, Bone.copy(alpha = 0.6f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val origin = down.position
                    drag(down.id) { change ->
                        onChange(clampStick(change.position.x - origin.x), clampStick(origin.y - change.position.y))
                        change.consume()
                    }
                    onChange(0, 0)
                }
            }
    )
}

private fun weaponGlyph(id: WeaponId): String = when (WeaponTable.stats(id).klass) {
    WeaponClass.PISTOL, WeaponClass.KNIFE -> "pistol"
    WeaponClass.SMG -> "smg"
    else -> "ar"
}

@Composable
private fun IconHold(
    kind: String,
    diameter: androidx.compose.ui.unit.Dp,
    description: String,
    modifier: Modifier = Modifier,
    onHold: (Boolean) -> Unit
) {
    Box(
        modifier
            .size(diameter)
            .semantics { contentDescription = description }
            .pointerInput(description) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onHold(true)
                    drag(down.id) { it.consume() }
                    onHold(false)
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.36f))
            val s = size.minDimension * 0.26f
            val color = Bone.copy(alpha = 0.85f)
            val stroke = Stroke(width = size.minDimension * 0.045f)
            val c = Offset(size.width / 2f, size.height / 2f)
            when (kind) {
                "cross" -> {
                    drawCircle(color, s * 0.45f, c, style = stroke)
                    drawLine(color, Offset(c.x - s, c.y), Offset(c.x - s * 0.25f, c.y), stroke.width)
                    drawLine(color, Offset(c.x + s * 0.25f, c.y), Offset(c.x + s, c.y), stroke.width)
                    drawLine(color, Offset(c.x, c.y - s), Offset(c.x, c.y - s * 0.25f), stroke.width)
                    drawLine(color, Offset(c.x, c.y + s * 0.25f), Offset(c.x, c.y + s), stroke.width)
                }
                "chevron" -> {
                    drawLine(color, Offset(c.x - s, c.y - s * 0.3f), Offset(c.x, c.y + s * 0.45f), stroke.width)
                    drawLine(color, Offset(c.x, c.y + s * 0.45f), Offset(c.x + s, c.y - s * 0.3f), stroke.width)
                }
                "hand" -> {
                    drawRoundRect(color, topLeft = Offset(c.x - s * 0.4f, c.y - s * 0.15f), size = androidx.compose.ui.geometry.Size(s * 0.9f, s * 0.7f), style = stroke)
                    drawLine(color, Offset(c.x - s * 0.2f, c.y - s * 0.15f), Offset(c.x - s * 0.2f, c.y - s * 0.7f), stroke.width)
                    drawLine(color, Offset(c.x, c.y - s * 0.15f), Offset(c.x, c.y - s * 0.85f), stroke.width)
                    drawLine(color, Offset(c.x + s * 0.2f, c.y - s * 0.15f), Offset(c.x + s * 0.2f, c.y - s * 0.7f), stroke.width)
                }
                "mag" -> drawRoundRect(color, topLeft = Offset(c.x - s * 0.32f, c.y - s * 0.7f), size = androidx.compose.ui.geometry.Size(s * 0.64f, s * 1.4f), style = stroke)
                "bullet" -> {
                    drawCircle(color, s * 0.22f, Offset(c.x, c.y - s * 0.35f), style = stroke)
                    drawLine(color, Offset(c.x, c.y - s * 0.1f), Offset(c.x, c.y + s * 0.7f), stroke.width * 1.6f)
                }
                "smg" -> {
                    drawLine(color, Offset(c.x - s, c.y), Offset(c.x + s, c.y - s * 0.1f), stroke.width)
                    drawLine(color, Offset(c.x - s * 0.1f, c.y), Offset(c.x, c.y + s * 0.7f), stroke.width)
                }
                "pistol" -> {
                    drawLine(color, Offset(c.x - s * 0.2f, c.y - s * 0.15f), Offset(c.x + s, c.y - s * 0.15f), stroke.width)
                    drawLine(color, Offset(c.x, c.y - s * 0.15f), Offset(c.x - s * 0.15f, c.y + s * 0.75f), stroke.width)
                }
                else -> {
                    drawLine(color, Offset(c.x - s, c.y + s * 0.05f), Offset(c.x + s, c.y - s * 0.15f), stroke.width)
                    drawLine(color, Offset(c.x - s * 0.15f, c.y), Offset(c.x - s * 0.05f, c.y + s * 0.65f), stroke.width)
                }
            }
        }
    }
}

@Composable
private fun RoundHold(label: String, diameter: androidx.compose.ui.unit.Dp = 50.dp, onHold: (Boolean) -> Unit) {
    Box(
        Modifier.size(diameter).background(Color.Black.copy(alpha = 0.4f), CircleShape).border(1.5.dp, Bone.copy(alpha = 0.85f), CircleShape)
            .pointerInput(label) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onHold(true)
                    drag(down.id) { it.consume() }
                    onHold(false)
                }
            },
        contentAlignment = Alignment.Center
    ) { Text(label, color = Bone, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 2) }
}

@Composable
private fun HudRetired(frame: Frame, tutorial: Boolean, skip: () -> Unit, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Link(R.string.common_back, back)
        Text(phaseName(frame.phase) + "  " + clock(frame.phase, frame.phaseTick), color = Bone)
        Text(stringResource(R.string.team_nord) + " ${frame.scoreNord}", color = Cold)
        Text(stringResource(R.string.team_sud) + " ${frame.scoreSud}", color = Hazard)
        Text("${frame.health} / ${frame.armor}", color = Hazard, fontWeight = FontWeight.Bold)
        Text(weaponName(frame.weapon) + " ${frame.ammo}", color = Bone)
        if (frame.wave > 0) Text("${stringResource(R.string.match_wave)} ${frame.wave}", color = Bone)
        if (frame.ended) Text(stringResource(R.string.match_end), color = Hazard)
        if (tutorial && !frame.tutorialDone) {
            Text(stringResource(R.string.tutorial_hint), color = Bone)
            Link(R.string.tutorial_skip, skip)
        }
    }
}

@Composable
private fun Controls(mirror: Boolean, frame: Frame, session: MatchSession) {
    val look = @Composable {
        LookPad(frame.hot, { yaw, pitch, lean -> session.addLook(yaw, pitch, lean) }) { held ->
            session.setHeld(fire = held)
        }
    }
    val stick = @Composable {
        StickPad { x, y -> session.setMove(x, y) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HoldChip(stringResource(R.string.control_crouch)) { session.setHeld(crouch = it) }
            HoldChip(stringResource(R.string.control_ads)) { session.setHeld(ads = it) }
            Mini(stringResource(R.string.control_reload), false) { session.tapReload() }
            HoldChip(stringResource(R.string.control_use)) { session.setHeld(use = it) }
            WeaponId.entries.take(6).forEachIndexed { index, id ->
                Mini(weaponName(id), frame.slot == index) { session.setSlot(index) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            if (mirror) {
                look(); Spacer(Modifier.weight(1f)); stick()
            } else {
                stick(); Spacer(Modifier.weight(1f)); look()
            }
        }
    }
}

@Composable
private fun StickPad(onChange: (Int, Int) -> Unit) {
    Box(
        Modifier
            .size(120.dp)
            .border(2.dp, Bone.copy(alpha = 0.8f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val origin = down.position
                    onChange(0, 0)
                    drag(down.id) { change ->
                        val dx = change.position.x - origin.x
                        val dy = origin.y - change.position.y
                        onChange(clampStick(dx), clampStick(dy))
                        change.consume()
                    }
                    onChange(0, 0)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(stringResource(R.string.control_stick), color = Bone)
    }
}

@Composable
private fun LookPad(showFire: Boolean, onLook: (Int, Int, Int) -> Unit, onFire: (Boolean) -> Unit) {
    Box(Modifier.width(220.dp).height(140.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Bone.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var last = down.position
                        drag(down.id) { change ->
                            val dx = change.position.x - last.x
                            val dy = change.position.y - last.y
                            last = change.position
                            val lean = if (abs(dx) > abs(dy) && abs(dx) < 24f) (dx * 40f).toInt() else 0
                            onLook((dx * 8f).toInt(), (-dy * 8f).toInt(), lean)
                            change.consume()
                        }
                    }
                }
        )
        if (showFire) {
            HoldChip(
                stringResource(R.string.control_fire),
                Modifier.align(Alignment.BottomEnd).padding(8.dp)
            ) { onFire(it) }
        }
    }
}

@Composable
private fun Crosshair() {
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width / 2f, size.height / 2f)
        drawLine(Bone, Offset(c.x - 10f, c.y), Offset(c.x + 10f, c.y), 2f)
        drawLine(Bone, Offset(c.x, c.y - 10f), Offset(c.x, c.y + 10f), 2f)
    }
}

@Composable
private fun ChevronMark() {
    Canvas(Modifier.size(48.dp, 36.dp)) {
        repeat(3) { index ->
            val shift = index * 14f
            val path = Path().apply {
                moveTo(4f + shift, size.height * 0.2f)
                lineTo(16f + shift, size.height * 0.5f)
                lineTo(4f + shift, size.height * 0.8f)
            }
            drawPath(path, if (index == 2) Hazard else Bone, style = Stroke(width = 3f))
        }
    }
}

@Composable
private fun ModeButton(label: Int, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Bone, contentColor = Ink)
    ) { Text(stringResource(label), fontWeight = FontWeight.Bold) }
}

@Composable
private fun Link(label: Int, onClick: () -> Unit) {
    Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Hazard)) {
        Text(stringResource(label), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MapChip(id: MapId, suggested: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 64.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (suggested) Hazard else Bone,
            contentColor = Ink
        )
    ) { Text(mapName(id), fontWeight = FontWeight.Bold) }
}

@Composable
private fun Menu(title: String, back: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Link(R.string.common_back, back)
        Text(title, color = Bone, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        content()
    }
}

@Composable
private fun HoldChip(label: String, modifier: Modifier = Modifier, onHold: (Boolean) -> Unit) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .background(Bone, RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onHold(true)
                    drag(down.id) { it.consume() }
                    onHold(false)
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Ink, fontWeight = FontWeight.Bold) }
}

@Composable
private fun Mini(label: String, on: Boolean, click: () -> Unit) {
    Button(
        onClick = click,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (on) Hazard else Bone,
            contentColor = Ink
        )
    ) { Text(label) }
}

@Composable
private fun ToggleRow(label: Int, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label), color = Bone, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

private fun clampStick(value: Float): Int = (value * 18f).toInt().coerceIn(-1000, 1000)

private fun <T> List<T>.replace(index: Int, value: T): List<T> = mapIndexed { i, item -> if (i == index) value else item }

@Composable private fun modeTitle(mode: Mode): String = when (mode) {
    Mode.GEFECHT -> stringResource(R.string.home_gefecht)
    Mode.OBJEKT -> stringResource(R.string.home_objekt)
    Mode.DEATHMATCH -> stringResource(R.string.home_freikampf)
    Mode.SCHWARM -> stringResource(R.string.home_schwarm)
    Mode.SCHARF -> stringResource(R.string.home_scharf)
}

@Composable private fun mapName(id: MapId): String = stringResource(when (id) {
    MapId.LANGHOF -> R.string.map_langhof
    MapId.RINGGASSE -> R.string.map_ringgasse
    MapId.TURMWERK -> R.string.map_turmwerk
    MapId.KERNHOF -> R.string.map_kernhof
    MapId.BRUCHHALLE -> R.string.map_bruchhalle
    MapId.FIRSTGRAT -> R.string.map_firstgrat
    MapId.WERKHOF -> R.string.map_werkhof
})

@Composable private fun weaponName(id: WeaponId): String = stringResource(when (id) {
    WeaponId.KANTE -> R.string.weapon_kante
    WeaponId.ZUNDER -> R.string.weapon_zunder
    WeaponId.RASPEL -> R.string.weapon_raspel
    WeaponId.TAKTELLE -> R.string.weapon_taktelle
    WeaponId.LEISTE -> R.string.weapon_leiste
    WeaponId.GRAT -> R.string.weapon_grat
    WeaponId.SAEULE -> R.string.weapon_saeule
    WeaponId.LOT -> R.string.weapon_lot
    WeaponId.KEIL -> R.string.weapon_keil
    WeaponId.WURFKERN -> R.string.weapon_wurfkern
    WeaponId.BLITZKAPSEL -> R.string.weapon_blitzkapsel
    WeaponId.NEBELMARKE -> R.string.weapon_nebelmarke
})

@Composable private fun camoName(id: CamoId): String = stringResource(when (id) {
    CamoId.FROST -> R.string.camo_frost
    CamoId.EMBER -> R.string.camo_ember
    CamoId.BONE -> R.string.camo_bone
    CamoId.HAZARD -> R.string.camo_hazard
})

@Composable private fun attachName(id: AttachmentId): String = stringResource(when (id) {
    AttachmentId.DAEMPFER -> R.string.attach_daempfer
    AttachmentId.STUETZE -> R.string.attach_stuetze
    AttachmentId.GLAS -> R.string.attach_glas
    AttachmentId.KASTEN -> R.string.attach_kasten
})

@Composable private fun calloutName(id: Callout): String = stringResource(when (id) {
    Callout.CONTACT -> R.string.callout_contact
    Callout.LOST -> R.string.callout_lost
    Callout.RELOADING -> R.string.callout_reloading
    Callout.PLANTED -> R.string.callout_planted
    Callout.DEFUSING -> R.string.callout_defusing
    Callout.FLASHED -> R.string.callout_flashed
    Callout.HOLDING -> R.string.callout_holding
})

@Composable private fun phaseName(phase: Phase): String = stringResource(when (phase) {
    Phase.FREEZE -> R.string.match_freeze
    Phase.LIVE -> R.string.match_live
    Phase.RESOLVE -> R.string.match_resolve
    Phase.INTERMISSION -> R.string.match_intermission
})

@Composable private fun rankName(xp: Int): String = stringResource(when (RankTable.names[RankTable.index(xp)]) {
    "Laeufer" -> R.string.rank_Laeufer
    "Spaeher" -> R.string.rank_Spaeher
    "Schuetze" -> R.string.rank_Schuetze
    "Kanten" -> R.string.rank_Kanten
    "Markeur" -> R.string.rank_Markeur
    "Riegel" -> R.string.rank_Riegel
    "Lotse" -> R.string.rank_Lotse
    "First" -> R.string.rank_First
    "Nordmark" -> R.string.rank_Nordmark
    else -> R.string.rank_Anwaerter
})

private fun clock(phase: Phase, phaseTick: Int): String {
    val budget = when (phase) {
        Phase.FREEZE -> Tuning.freezeTicks
        Phase.LIVE -> Tuning.liveTicks
        Phase.RESOLVE -> Tuning.resolveTicks
        Phase.INTERMISSION -> Tuning.intermissionTicks
    }
    val remain = (budget - phaseTick).coerceAtLeast(0) / 60
    return "%d:%02d".format(remain / 60, remain % 60)
}
