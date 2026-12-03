package digital.lumvero.strike

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import digital.lumvero.strike.audio.ToneSynth
import digital.lumvero.strike.core.math.Angle
import digital.lumvero.strike.core.math.Trig
import digital.lumvero.strike.core.math.isqrt
import digital.lumvero.strike.core.progress.Progress
import digital.lumvero.strike.core.save.ProfileSnapshot
import digital.lumvero.strike.core.sim.Hitscan
import digital.lumvero.strike.core.sim.MatchConfig
import digital.lumvero.strike.core.sim.MatchSim
import digital.lumvero.strike.core.sim.PlayerInput
import digital.lumvero.strike.core.sim.SimEvent
import digital.lumvero.strike.core.weapons.AttachmentId
import digital.lumvero.strike.core.weapons.Callout
import digital.lumvero.strike.core.weapons.CamoId
import digital.lumvero.strike.core.weapons.HordeKind
import digital.lumvero.strike.core.weapons.MapId
import digital.lumvero.strike.core.weapons.Mode
import digital.lumvero.strike.core.weapons.Phase
import digital.lumvero.strike.core.weapons.Team
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.WeaponId
import digital.lumvero.strike.core.weapons.WeaponTable
import kotlin.math.abs

data class Frame(
    val health: Int,
    val armor: Int,
    val phase: Phase,
    val phaseTick: Int,
    val scoreNord: Int,
    val scoreSud: Int,
    val round: Int,
    val hot: Boolean,
    val ammo: Int,
    val reserve: Int,
    val slot: Int,
    val callout: Callout?,
    val ended: Boolean,
    val tutorialDone: Boolean,
    val kills: Int,
    val wave: Int,
    val weapon: WeaponId,
    val feed: List<String> = emptyList()
)

data class Reward(
    val xp: Int,
    val kills: Int,
    val deaths: Int,
    val plants: Int,
    val defuses: Int,
    val wins: Int,
    val weaponXp: Map<String, Int>,
    val tutorialDone: Boolean
) {
    companion object {
        val empty = Reward(0, 0, 0, 0, 0, 0, emptyMap(), false)
    }
}

data class DrawActor(
    val x: Float,
    val y: Float,
    val feet: Float,
    val yaw: Float,
    val alive: Boolean,
    val team: Team,
    val horde: HordeKind?,
    val crouch: Boolean,
    val lean: Int,
    val human: Boolean
)

data class DrawState(
    val actors: List<DrawActor>,
    val alpha: Float,
    val openDoors: Set<Int>,
    val fov: Int,
    val reduced: Boolean,
    val camo: CamoId,
    val pitch: Int,
    val eyeActor: Int,
    val quality: String,
    val shotSerial: Int,
    val spark: FloatArray?,
    val weaponRaw: String,
    val ads: Int = 0,
    val adsTicks: Int = 14,
    val reload: Int = 0,
    val reloadTicks: Int = 90,
    val ammo: Int = 30,
    val reserve: Int = 90,
    val health: Int = 100,
    val scoreNord: Int = 0,
    val scoreSud: Int = 0,
    val clock: String = "0:00",
    val feed: List<String> = emptyList(),
    val marker: Int = 0,
    val hurtSide: Float = 0f
)

/**
 * Shell around the sim. The 60 Hz step runs on the GL thread.
 * [ASSUMPTION] Aim assist scales the human look delta here, because the Swift
 * sim file does not apply it and the golden trace must stay untouched.
 */
class MatchSession(
    mode: Mode,
    map: MapId,
    profile: ProfileSnapshot,
    primary: WeaponId,
    attachments: List<AttachmentId>,
    val camo: CamoId,
    val tutorial: Boolean,
    private val context: Context
) {
    val sim = MatchSim(
        MatchConfig(
            mode = mode,
            map = map,
            tier = profile.settings.tier.coerceIn(1, 5),
            seed = profile.seed,
            human = true,
            xp = profile.xp,
            primary = primary
        )
    )
    val settings = profile.settings
    val lock = Any()

    @Volatile var paused: Boolean = false

    private val input = PlayerInput(0, 0, 0, 0, false, false, false, false, false, 0, 0)
    private val main = Handler(Looper.getMainLooper())
    private var listener: ((Frame) -> Unit)? = null
    private var paid = false
    private var deaths = 0
    private var plants = 0
    private var defuses = 0
    private var roundWins = 0
    private val dealt = HashMap<String, Int>()
    private val feed = ArrayDeque<String>()
    private var shotSerial = 0
    private var markerKind = 0
    private var markerAge = 99
    private var hurtAge = 99
    private var hurtX = 0
    private var hurtY = 0
    private var hasSpark = false
    private var spark = FloatArray(3)
    private var lastCallout: Callout? = null
    private var accumulator = 0L
    private var lastNs = 0L
    private val previous = ArrayList<DrawActor>()
    private val current = ArrayList<DrawActor>()

    init {
        val actor = sim.actors.firstOrNull()
        if (actor != null) {
            actor.attachments = attachments.toMutableList()
            val tuned = WeaponTable.with(WeaponTable.stats(primary), attachments)
            actor.mag[0] = maxOf(tuned.mag, 1)
        }
        if (tutorial) sim.tutorial.skipped = false
        digital.lumvero.strike.audio.ToneSynth.attach(context)
        capture(current)
        capture(previous)
    }

    private fun matchClock(phase: Phase, phaseTick: Int): String {
        val budget = when (phase) {
            Phase.FREEZE -> Tuning.freezeTicks
            Phase.LIVE -> Tuning.liveTicks
            Phase.RESOLVE -> Tuning.resolveTicks
            Phase.INTERMISSION -> Tuning.intermissionTicks
        }
        val remain = (budget - phaseTick).coerceAtLeast(0) / 60
        return "%d:%02d".format(remain / 60, remain % 60)
    }

    fun setListener(block: (Frame) -> Unit) {
        listener = block
    }

    fun setMove(x: Int, y: Int) = synchronized(lock) {
        input.moveX = x.coerceIn(-1000, 1000)
        input.moveY = y.coerceIn(-1000, 1000)
    }

    fun addLook(yaw: Int, pitch: Int, lean: Int) = synchronized(lock) {
        input.lookYaw += shape(yaw)
        input.lookPitch += shape(pitch)
        if (lean != 0) input.lean = lean.coerceIn(-1000, 1000)
    }

    fun setHeld(fire: Boolean? = null, ads: Boolean? = null, crouch: Boolean? = null, use: Boolean? = null) =
        synchronized(lock) {
            if (fire != null) input.fire = fire
            if (ads != null) input.ads = ads
            if (crouch != null) input.crouch = crouch
            if (use != null) input.use = use
        }

    fun tapReload() = synchronized(lock) { input.reload = true }

    fun setSlot(slot: Int) = synchronized(lock) { input.slot = slot }

    fun skipTutorial() = synchronized(lock) { sim.tutorial.skipped = true }

    fun choosePrimary(id: WeaponId): Boolean = synchronized(lock) { sim.selectPrimary(id) }

    fun onFrameTime(nowNs: Long) {
        if (lastNs == 0L) lastNs = nowNs
        val dt = (nowNs - lastNs).coerceAtMost(100_000_000L)
        lastNs = nowNs
        if (!paused) {
            accumulator += dt
            var steps = 0
            while (accumulator >= STEP_NS && steps < 4 && !sim.ended) {
                tick()
                accumulator -= STEP_NS
                steps += 1
            }
            if (sim.ended) accumulator = 0
        }
        publish()
    }

    fun drawState(): DrawState = synchronized(lock) {
        val alpha = if (sim.ended) 1f else (accumulator.toFloat() / STEP_NS.toFloat()).coerceIn(0f, 1f)
        val human = sim.actors.firstOrNull()
        val stats = human?.let { WeaponTable.stats(it.weapons.getOrNull(it.slot) ?: WeaponId.LEISTE) }
        DrawState(
            actors = mix(alpha),
            alpha = alpha,
            openDoors = sim.openDoors.toSet(),
            fov = settings.fov.coerceIn(Tuning.fovMin, Tuning.fovMax),
            reduced = settings.reducedMotion,
            camo = camo,
            pitch = human?.pitch ?: 0,
            eyeActor = 0,
            quality = settings.graphics,
            shotSerial = shotSerial,
            spark = if (hasSpark) spark.copyOf() else null,
            weaponRaw = human?.let { it.weapons.getOrNull(it.slot)?.raw } ?: "leiste",
            ads = human?.ads ?: 0,
            adsTicks = stats?.adsTicks ?: 14,
            reload = human?.reload ?: 0,
            reloadTicks = stats?.reload ?: 90,
            ammo = human?.mag?.getOrNull(human.slot) ?: 0,
            reserve = human?.reserve?.getOrNull(human.slot) ?: 0,
            health = human?.health ?: 0,
            scoreNord = sim.scoreNord,
            scoreSud = sim.scoreSud,
            clock = matchClock(sim.phase, sim.phaseTick),
            feed = feed.toList(),
            marker = if (markerAge < 18) markerKind else 0,
            hurtSide = hurtSide(human)
        )
    }

    fun consumeReward(): Reward = synchronized(lock) {
        if (paid) return Reward.empty
        paid = true
        var wins = roundWins
        if (sim.config.mode == Mode.DEATHMATCH) {
            val mine = sim.actors.firstOrNull()?.kills ?: 0
            val bestOther = sim.actors.drop(1).maxOfOrNull { it.kills } ?: 0
            if (mine > bestOther && mine > 0) wins += 1
        }
        if (sim.defendersWin) wins += 1
        val xp = sim.actors.firstOrNull()?.kills.let { kills ->
            (kills ?: 0) * Progress.awardKill() +
                plants * Progress.awardPlant() +
                defuses * Progress.awardDefuse() +
                wins * Progress.awardWin()
        }
        val weaponXp = dealt.mapValues { (_, damage) -> Progress.weaponXp(damage) }.filterValues { it > 0 }
        return Reward(
            xp = xp + weaponXp.values.sum(),
            kills = sim.actors.firstOrNull()?.kills ?: 0,
            deaths = deaths,
            plants = plants,
            defuses = defuses,
            wins = wins,
            weaponXp = weaponXp,
            tutorialDone = tutorial && sim.tutorial.done
        )
    }

    fun scriptKill() {
        synchronized(lock) {
            val victim = sim.actors.indices.firstOrNull { i ->
                i != 0 && sim.actors[i].alive && sim.hostile(0, i)
            } ?: return
            sim.kill(0, victim)
            feed.addFirst("Nordlicht  Ausschaltung")
            while (feed.size > 4) feed.removeLast()
            markerKind = 1
            markerAge = 0
            val other = sim.actors.indices.firstOrNull { it != 0 && it != victim } ?: victim
            hurtAge = 0
            hurtX = sim.actors[other].x
            hurtY = sim.actors[other].y
        }
    }

    private fun hurtSide(human: digital.lumvero.strike.core.sim.Actor?): Float {
        if (human == null || hurtAge >= 28) return 0f
        val dx = hurtX - human.x
        val dy = hurtY - human.y
        val aim = Trig.atan2(dy, dx)
        val delta = Angle(human.yaw).delta(Angle(aim))
        return if (delta < 0) -1f else 1f
    }

    private fun tick() {
        markerAge += 1
        hurtAge += 1
        val shot = synchronized(lock) {
            val human = sim.actors.firstOrNull()
            if (human != null) {
                val assisted = assist(human.yaw, input.lookYaw, input.lookPitch)
                input.lookYaw = assisted.first
                input.lookPitch = assisted.second
            }
            val copy = input.copy()
            input.lookYaw = 0
            input.lookPitch = 0
            input.lean = 0
            input.reload = false
            copy
        }
        capture(previous)
        sim.step(shot)
        capture(current)
        harvest()
    }

    private fun harvest() {
        val human = sim.actors.firstOrNull() ?: return
        for (event in sim.events) {
            when (event) {
                is SimEvent.Hit -> {
                    if (event.shooter == 0) {
                        val id = human.weapons[human.slot].raw
                        dealt[id] = (dealt[id] ?: 0) + event.amount
                        markerKind = if (event.head) 2 else 1
                        markerAge = 0
                    }
                    if (event.victim == 0) {
                        val from = sim.actors.getOrNull(event.shooter)
                        if (from != null) {
                            hurtAge = 0
                            hurtX = from.x
                            hurtY = from.y
                        }
                    }
                }
                is SimEvent.Killed -> {
                    if (event.victim == 0) deaths += 1
                    if (event.killer == 0) {
                        markerKind = 2
                        markerAge = 0
                    }
                    val who = sim.actors.getOrNull(event.killer)
                    val name = if (who?.team == Team.NORDLICHT) "Nordlicht" else "Südwall"
                    feed.addFirst("$name  Ausschaltung")
                    while (feed.size > 4) feed.removeLast()
                }
                is SimEvent.Fired -> if (event.actor == 0) {
                    shotSerial += 1
                    val hit = Hitscan.trace(
                        sim.map, sim.actors, 0, human.yaw, human.pitch, 70000, sim.openDoors
                    ) { sim.hostile(0, it) }
                    if (hit != null) {
                        spark[0] = hit.x / 1000f
                        spark[1] = hit.z / 1000f
                        spark[2] = hit.y / 1000f
                        hasSpark = true
                    }
                }
                is SimEvent.CalloutEv -> {
                    lastCallout = event.callout
                    if (event.actor == 0 && event.callout == Callout.PLANTED) plants += 1
                    if (event.actor == 0 && event.callout == Callout.DEFUSING) defuses += 1
                }
                is SimEvent.RoundWon -> if (event.team == Team.NORDLICHT) roundWins += 1
                else -> Unit
            }
        }
        pulse(sim.events)
    }

    private fun pulse(events: List<SimEvent>) {
        if (!settings.haptics && events.isEmpty()) return
        val vibrator = context.getSystemService(Vibrator::class.java)
        var tone: String? = null
        var haptic = 0
        for (event in events) {
            when (event) {
                is SimEvent.Fired -> if (event.actor == 0) {
                    tone = WeaponTable.stats(sim.actors[0].weapons[sim.actors[0].slot]).klass.raw
                    haptic = 18
                }
                is SimEvent.Hit -> if (event.shooter == 0) {
                    haptic = 12
                    tone = if (event.head) "head" else "hit"
                }
                is SimEvent.ReloadDone -> if (event.actor == 0) {
                    tone = "knife"
                    haptic = 24
                }
                is SimEvent.Threw -> if (event.actor == 0) {
                    tone = "frag"
                    haptic = 30
                }
                is SimEvent.RoundWon -> {
                    tone = "round"
                    haptic = 40
                }
                else -> Unit
            }
        }
        val volume = when (sim.phase) {
            Phase.FREEZE -> 0.25f
            Phase.RESOLVE -> 0.45f
            else -> 0.85f
        }
        if (tone != null) ToneSynth.play(tone, volume)
        if (settings.haptics && haptic > 0 && vibrator != null) {
            main.post {
                vibrator.vibrate(VibrationEffect.createOneShot(haptic.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    private fun publish() {
        val frame = synchronized(lock) {
            val human = sim.actors.firstOrNull()
            val slot = human?.slot ?: 0
            Frame(
                health = human?.health ?: 0,
                armor = human?.armor ?: 0,
                phase = sim.phase,
                phaseTick = sim.phaseTick,
                scoreNord = sim.scoreNord,
                scoreSud = sim.scoreSud,
                round = sim.round,
                hot = if (human == null) false else sim.reticleHot(0),
                ammo = human?.mag?.getOrNull(slot) ?: 0,
                reserve = human?.reserve?.getOrNull(slot) ?: 0,
                slot = slot,
                callout = lastCallout,
                ended = sim.ended,
                tutorialDone = sim.tutorial.done,
                kills = human?.kills ?: 0,
                wave = sim.wave,
                weapon = human?.weapons?.getOrNull(slot) ?: WeaponId.LEISTE,
                feed = feed.toList()
            )
        }
        val callback = listener ?: return
        main.post { callback(frame) }
    }

    private fun assist(yaw: Int, yawDelta: Int, pitchDelta: Int): Pair<Int, Int> {
        val tier = settings.aimAssist.coerceIn(0, 3)
        if (tier == 0 || (yawDelta == 0 && pitchDelta == 0)) return yawDelta to pitchDelta
        var best = 0
        var found = false
        val me = sim.actors.firstOrNull() ?: return yawDelta to pitchDelta
        for (other in sim.actors.indices) {
            if (!sim.hostile(0, other)) continue
            val dx = sim.actors[other].x - me.x
            val dy = sim.actors[other].y - me.y
            val dist = isqrt(dx.toLong() * dx + dy.toLong() * dy)
            if (dist == 0 || dist > Tuning.assistRange) continue
            val aim = Trig.atan2(dy, dx)
            val gap = Angle(yaw).delta(Angle(aim))
            if (abs(gap) > Tuning.assistCones[tier]) continue
            if (!found || abs(gap) < abs(best)) {
                best = gap
                found = true
            }
        }
        if (!found) return yawDelta to pitchDelta
        val pull = Tuning.assistPull[tier]
        val toward = if (best > 0) 1 else if (best < 0) -1 else 0
        val yawOut = yawDelta + (toward * abs(yawDelta) - yawDelta) * pull / 100
        return yawOut to pitchDelta
    }

    private fun shape(delta: Int): Int {
        if (settings.curve == "linear" || delta == 0) return delta
        val mag = abs(delta)
        val sign = if (delta < 0) -1 else 1
        val curved = if (settings.curve == "strong") mag * mag / 10 else mag * mag / 20
        val mixed = if (settings.curve == "strong") mag / 2 + curved else mag * 3 / 4 + curved / 4
        return sign * mixed.coerceAtMost(8000)
    }

    private fun capture(into: MutableList<DrawActor>) {
        into.clear()
        for (actor in sim.actors) {
            into.add(
                DrawActor(
                    x = actor.x / 1000f,
                    y = actor.y / 1000f,
                    feet = actor.feet / 1000f,
                    yaw = actor.yaw / 65536f * 360f,
                    alive = actor.alive,
                    team = actor.team,
                    horde = actor.horde,
                    crouch = actor.crouch,
                    lean = actor.lean,
                    human = actor.human
                )
            )
        }
    }

    private fun mix(alpha: Float): List<DrawActor> {
        if (previous.size != current.size) return current.toList()
        return current.mapIndexed { index, now ->
            val was = previous[index]
            now.copy(
                x = was.x + (now.x - was.x) * alpha,
                y = was.y + (now.y - was.y) * alpha,
                feet = was.feet + (now.feet - was.feet) * alpha,
                yaw = lerpYaw(was.yaw, now.yaw, alpha)
            )
        }
    }

    private fun lerpYaw(a: Float, b: Float, alpha: Float): Float {
        var gap = b - a
        while (gap > 180f) gap -= 360f
        while (gap < -180f) gap += 360f
        return a + gap * alpha
    }

    companion object {
        private const val STEP_NS = 1_000_000_000L / 60L
    }
}
