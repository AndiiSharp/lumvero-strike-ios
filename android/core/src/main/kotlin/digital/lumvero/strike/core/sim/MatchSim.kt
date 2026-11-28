package digital.lumvero.strike.core.sim

import digital.lumvero.strike.core.ai.Barricade
import digital.lumvero.strike.core.ai.BotBrain
import digital.lumvero.strike.core.ai.HordeSpawn
import digital.lumvero.strike.core.ai.HordeTable
import digital.lumvero.strike.core.ai.Sense
import digital.lumvero.strike.core.gen.MapCompile
import digital.lumvero.strike.core.gen.MapLibrary
import digital.lumvero.strike.core.math.Angle
import digital.lumvero.strike.core.math.PCG32
import digital.lumvero.strike.core.math.Trig
import digital.lumvero.strike.core.math.clampInt
import digital.lumvero.strike.core.math.isqrt
import digital.lumvero.strike.core.nav.AStar
import digital.lumvero.strike.core.weapons.BotState
import digital.lumvero.strike.core.weapons.Callout
import digital.lumvero.strike.core.weapons.DifficultyTable
import digital.lumvero.strike.core.weapons.HordeKind
import digital.lumvero.strike.core.weapons.Mode
import digital.lumvero.strike.core.weapons.Phase
import digital.lumvero.strike.core.weapons.Team
import digital.lumvero.strike.core.weapons.Tier
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.UnlockTable
import digital.lumvero.strike.core.weapons.WeaponClass
import digital.lumvero.strike.core.weapons.WeaponId
import digital.lumvero.strike.core.weapons.WeaponTable
import kotlin.math.abs

/**
 * Spec 2. Fixed 60 Hz match. Rendering never calls this from a draw frame.
 * Integer positions and the PCG stream are the whole of determinism.
 */
class MatchSim(var config: MatchConfig) {
    val map = MapCompile.build(MapLibrary.source(config.map))
    val actors = ArrayList<Actor>()
    var phase: Phase = if (config.mode == Mode.SCHWARM) Phase.LIVE else Phase.FREEZE
    var phaseTick: Int = 0
    var tick: Int = 0
    var round: Int = 0
    var scoreNord: Int = 0
    var scoreSud: Int = 0
    var roundNord: Int = 0
    var roundSud: Int = 0
    var rng: PCG32 = PCG32(config.seed, config.map.raw.length.toULong() + 1uL)
    val openDoors = HashSet<Int>()
    var doorLeft = LinkedHashMap<Int, Int>()
    var bombPlanted: Boolean = false
    var bombFuse: Int = 0
    var bombX: Int = 0
    var bombY: Int = 0
    var attackersNord: Boolean = true
    var noises = ArrayList<Noise>()
    var nextNoises = ArrayList<Noise>()
    val events = ArrayList<SimEvent>()
    val grenades = ArrayList<Flying>()
    var wave: Int = if (config.mode == Mode.SCHWARM) 1 else 0
    val queue = ArrayList<HordeKind>()
    val barricades = ArrayList<Barricade>()
    var defendersWin: Boolean = false
    var hordeWin: Boolean = false
    var ended: Boolean = false
    var trace: ULong = 14_695_981_039_346_656_037uL
    val tutorial = TutorialState()

    init {
        spawnRoster()
        if (config.mode == Mode.SCHWARM) {
            queue.addAll(HordeTable.kinds(1))
            barricades.addAll(connectorBarricades())
            pumpHorde()
        }
    }

    fun step(input: PlayerInput) {
        events.clear()
        sustainChannels()
        for (index in actors.indices) actors[index].hurt = false
        noises = nextNoises
        nextNoises = ArrayList()
        ageTimers()
        if (config.mode == Mode.SCHWARM && phase == Phase.LIVE) pumpHorde()
        val fighting = phase == Phase.LIVE
        for (index in actors.indices) {
            if (!actors[index].alive) continue
            if (actors[index].dummy) continue
            if (actors[index].horde != null) {
                if (fighting) stepHorde(index)
            } else if (actors[index].human) {
                applyHuman(index, input, fighting)
            } else if (fighting) {
                applyBot(index)
            }
        }
        if (fighting) {
            flyGrenades()
            resolveObjective()
        }
        closePhase()
        mixTrace()
    }

    fun selectPrimary(id: WeaponId): Boolean {
        if (phase != Phase.INTERMISSION) return false
        if (id !in UnlockTable.primaries(config.xp)) return false
        config.primary = id
        for (index in actors.indices) {
            if (actors[index].horde != null || actors[index].dummy) continue
            actors[index].weapons[0] = id
            val stats = WeaponTable.stats(id)
            actors[index].mag[0] = maxOf(stats.mag, 1)
            actors[index].reserve[0] = stats.reserve
        }
        return true
    }

    fun reticleHot(index: Int): Boolean {
        if (index !in actors.indices) return false
        return Hitscan.coneHasTarget(map, actors, index, openDoors) { hostile(index, it) }
    }

    private fun closePhase() {
        phaseTick += 1
        tick += 1
        when {
            phase == Phase.FREEZE && phaseTick >= Tuning.freezeTicks -> {
                phase = Phase.LIVE
                phaseTick = 0
            }
            phase == Phase.LIVE && phaseTick >= Tuning.liveTicks && config.mode != Mode.SCHWARM ->
                finishRound(roundWinner())
            phase == Phase.RESOLVE && phaseTick >= Tuning.resolveTicks -> advanceRound()
            phase == Phase.INTERMISSION && phaseTick >= Tuning.intermissionTicks -> beginWave(wave + 1)
        }
    }

    fun finishRound(winner: Team?) {
        phase = Phase.RESOLVE
        phaseTick = 0
        events.add(SimEvent.RoundWon(winner))
        if (winner == Team.NORDLICHT) scoreNord += 1
        if (winner == Team.SUEDWALL) scoreSud += 1
        if (scoreNord >= Tuning.roundsToWin || scoreSud >= Tuning.roundsToWin || round + 1 >= Tuning.maxRounds) {
            ended = true
        }
    }

    fun roundWinner(): Team? {
        if (config.mode == Mode.DEATHMATCH) return null
        if (roundNord > roundSud) return Team.NORDLICHT
        if (roundSud > roundNord) return Team.SUEDWALL
        return null
    }

    private fun advanceRound() {
        if (ended) return
        round += 1
        attackersNord = !attackersNord
        roundNord = 0
        roundSud = 0
        bombPlanted = false
        bombFuse = 0
        phase = Phase.FREEZE
        phaseTick = 0
        for (index in actors.indices) {
            if (actors[index].horde == null) revive(index)
        }
    }

    private fun mixTrace() {
        fun mix(value: Int) {
            trace = trace xor value.toUInt().toULong()
            trace *= 1_099_511_628_211uL
        }
        mix(tick)
        mix(phaseTick)
        mix(if (phase == Phase.LIVE) 1 else 0)
        mix(scoreNord)
        mix(roundNord)
        for (actor in actors) {
            mix(actor.x)
            mix(actor.y)
            mix(actor.feet)
            mix(actor.yaw)
            mix(actor.health)
            mix(if (actor.alive) 1 else 0)
        }
    }

    private fun spawnRoster() {
        val nord = map.spawnsNord
        val sud = map.spawnsSud
        if (nord.isEmpty()) return
        when (config.mode) {
            Mode.SCHARF -> {
                addFighter(Team.NORDLICHT, config.human, nord[0])
                for (wp in map.dummies) addDummy(wp)
            }
            Mode.SCHWARM -> {
                addFighter(Team.NORDLICHT, config.human, nord[0])
                addFighter(Team.NORDLICHT, false, nord[minOf(1, nord.size - 1)])
            }
            Mode.DEATHMATCH -> {
                for (index in 0 until Tuning.dmActors) {
                    val pool = if (index % 2 == 0) nord else if (sud.isEmpty()) nord else sud
                    val team = if (index < 4) Team.NORDLICHT else Team.SUEDWALL
                    addFighter(team, config.human && index == 0, pool[index % pool.size])
                }
            }
            Mode.GEFECHT, Mode.OBJEKT -> {
                for (index in 0 until 4) {
                    addFighter(Team.NORDLICHT, config.human && index == 0, nord[index % nord.size])
                }
                val other = if (sud.isEmpty()) nord else sud
                for (index in 0 until 4) {
                    addFighter(Team.SUEDWALL, false, other[index % other.size])
                }
            }
        }
    }

    private fun addFighter(team: Team, human: Boolean, spawn: Int) {
        val point = map.waypoints[spawn]
        val actor = blank(team, human, point.x, point.y, point.z)
        actor.weapons = mutableListOf(
            config.primary, WeaponId.ZUNDER, WeaponId.KANTE,
            WeaponId.WURFKERN, WeaponId.BLITZKAPSEL, WeaponId.NEBELMARKE
        )
        for ((slot, id) in actor.weapons.withIndex()) {
            val stats = WeaponTable.stats(id)
            actor.mag[slot] = if (stats.mag == 0) 1 else stats.mag
            actor.reserve[slot] = stats.reserve
        }
        actors.add(actor)
    }

    private fun addDummy(spawn: Int) {
        val point = map.waypoints[spawn]
        val actor = blank(Team.SUEDWALL, false, point.x, point.y, point.z)
        actor.dummy = true
        actors.add(actor)
    }

    private fun blank(team: Team, human: Boolean, x: Int, y: Int, feet: Int): Actor {
        return Actor(
            team = team, human = human, dummy = false, horde = null, alive = true,
            x = x, y = y, feet = feet, yaw = 0, pitch = 0, velX = 0, velY = 0, lean = 0,
            crouch = false, health = Tuning.healthStart, armor = Tuning.armorStart,
            slot = 0, mag = IntArray(6), reserve = IntArray(6),
            cooldown = 0, reload = 0, ads = 0, recoil = Recoil(), bandage = 0, bandageUsed = false,
            flash = 0, respawn = 0, plant = 0, reaction = 0, burst = 0, pause = 0, memory = 0,
            lastX = x, lastY = y, kills = 0, path = ArrayList(), pathAge = 0, hurt = false, using = false,
            weapons = mutableListOf(
                WeaponId.LEISTE, WeaponId.ZUNDER, WeaponId.KANTE,
                WeaponId.WURFKERN, WeaponId.BLITZKAPSEL, WeaponId.NEBELMARKE
            )
        )
    }

    fun revive(index: Int) {
        val pool = if (actors[index].team == Team.NORDLICHT) map.spawnsNord else map.spawnsSud
        val spawn = pool.firstOrNull() ?: return
        val point = map.waypoints[spawn]
        actors[index].x = point.x
        actors[index].y = point.y
        actors[index].feet = point.z
        actors[index].alive = true
        actors[index].health = Tuning.healthStart
        actors[index].armor = Tuning.armorStart
        actors[index].bandageUsed = false
        actors[index].respawn = 0
        val stats = weaponStats(index)
        if (stats.mag > 0) actors[index].mag[actors[index].slot] = stats.mag
    }

    fun hostile(lhs: Int, rhs: Int): Boolean {
        if (lhs == rhs || rhs !in actors.indices || !actors[rhs].alive) return false
        val leftHorde = actors[lhs].horde != null
        val rightHorde = actors[rhs].horde != null
        if (leftHorde || rightHorde) return leftHorde != rightHorde
        if (config.mode == Mode.DEATHMATCH) return true
        if (config.mode == Mode.SCHARF) return actors[rhs].dummy
        return actors[lhs].team != actors[rhs].team
    }

    private fun ageTimers() {
        val next = LinkedHashMap<Int, Int>()
        for ((cell, left) in doorLeft) {
            if (left > 1) next[cell] = left - 1 else openDoors.remove(cell)
        }
        doorLeft = next
        for (index in actors.indices) {
            if (actors[index].flash > 0) actors[index].flash -= 1
            if (actors[index].cooldown > 0) actors[index].cooldown -= 1
            if (!actors[index].alive && actors[index].respawn > 0) {
                actors[index].respawn -= 1
                if (actors[index].respawn == 0) revive(index)
            }
        }
    }

    private fun applyHuman(index: Int, input: PlayerInput, fighting: Boolean) {
        val actor = actors[index]
        actors[index].yaw = Angle(actor.yaw + input.lookYaw).raw
        actors[index].pitch = clampInt(actor.pitch + input.lookPitch, -Tuning.pitchLimit, Tuning.pitchLimit)
        actors[index].lean = input.lean
        tutorial.note(input.lookYaw, onPad(index), false, input.lean)
        if (phase == Phase.FREEZE) return
        actors[index].crouch = input.crouch
        if (input.ads) actors[index].ads += 1 else if (actors[index].ads > 0) actors[index].ads -= 1
        val speed = if (input.crouch) Tuning.crouchPerTick else speedFor(index, input.moveY, input.ads)
        val wish = if (phase == Phase.LIVE || phase == Phase.INTERMISSION) {
            Motion.wish(actors[index].yaw, input.moveX, input.moveY, speed)
        } else {
            0 to 0
        }
        slide(index, wish.first, wish.second)
        applyLean(index, input.lean)
        if (input.slot >= 0 && input.slot < actors[index].weapons.size) actors[index].slot = input.slot
        if (fighting) {
            actors[index].using = false
            if (input.reload) beginReload(index)
            if (input.fire) fire(index, 0)
            if (input.use) use(index)
        }
    }

    private fun applyLean(index: Int, leanInput: Int) {
        actors[index].lean = leanInput
        val target = leanInput.coerceIn(-1000, 1000).toLong() * Tuning.leanMaxMm / 1000L
        val current = actors[index].leanOffset
        if (target == current.toLong()) return
        val speed = isqrt(
            actors[index].velX.toLong() * actors[index].velX + actors[index].velY.toLong() * actors[index].velY
        )
        if (speed * Tuning.tickHz >= Tuning.leanMaxMmPerSec) return
        val maxStep = maxOf(1, Tuning.leanMaxMm / Tuning.leanBlendTicks)
        var delta = (target - current).toInt()
        if (delta > maxStep) delta = maxStep
        if (delta < -maxStep) delta = -maxStep
        val yaw = actors[index].yaw
        val rx = -Trig.sin(yaw)
        val ry = Trig.cos(yaw)
        val nx = actors[index].x + (rx.toLong() * delta / Trig.SCALE).toInt()
        val ny = actors[index].y + (ry.toLong() * delta / Trig.SCALE).toInt()
        if (Motion.blocked(map, nx, ny, openDoors)) return
        val cell = map.cell(nx, ny) ?: return
        if (!map.cells[cell].walkable) return
        actors[index].x = nx
        actors[index].y = ny
        actors[index].leanOffset = current + delta
    }

    private fun speedFor(index: Int, stick: Int, ads: Boolean): Int {
        if (actors[index].crouch) return Tuning.crouchPerTick
        if (abs(stick) >= Tuning.sprintStick && !ads) return Tuning.sprintPerTick
        return Tuning.walkPerTick
    }

    private fun slide(index: Int, wishX: Int, wishY: Int) {
        val x = intArrayOf(actors[index].x)
        val y = intArrayOf(actors[index].y)
        val feet = intArrayOf(actors[index].feet)
        val velX = intArrayOf(actors[index].velX)
        val velY = intArrayOf(actors[index].velY)
        Motion.move(map, x, y, feet, velX, velY, wishX, wishY, openDoors)
        actors[index].x = x[0]
        actors[index].y = y[0]
        actors[index].feet = feet[0]
        actors[index].velX = velX[0]
        actors[index].velY = velY[0]
    }

    private fun onPad(index: Int): Boolean {
        val cell = map.cell(actors[index].x, actors[index].y) ?: return false
        return map.pads.contains(map.cellWaypoint[cell])
    }

    private fun applyBot(index: Int) {
        val tier = DifficultyTable.tier(config.tier)
        val sense = buildSense(index, tier)
        if (sense.visibleEnemy && actors[index].memory == 0) {
            actors[index].reaction = tier.reaction
        }
        actors[index].memory = if (sense.visibleEnemy) Tuning.recoilIdle else maxOf(0, actors[index].memory - 1)
        val decision = BotBrain.decide(sense, tier, rng)
        val dx = decision.aimX - actors[index].x
        val dy = decision.aimY - actors[index].y
        var yaw = Trig.atan2(dy, dx)
        if (decision.state == BotState.ENGAGE || (tier.preaim && sense.corner)) {
            yaw = Angle(yaw + BotBrain.aimError(tier, rng)).raw
        }
        val gap = Angle(actors[index].yaw).delta(Angle(yaw))
        actors[index].yaw = Angle(actors[index].yaw + clampInt(gap, -Tuning.botTurn, Tuning.botTurn)).raw
        if (decision.move) {
            val wish = Motion.wish(actors[index].yaw, 0, Tuning.stickFull, Tuning.sprintPerTick)
            slide(index, wish.first, wish.second)
        }
        if (decision.reload) beginReload(index)
        if (decision.fire) {
            if (actors[index].reaction > 0) {
                actors[index].reaction -= 1
            } else if (actors[index].pause > 0) {
                actors[index].pause -= 1
            } else {
                fire(index, 0)
                actors[index].burst += 1
                if (actors[index].burst >= tier.burst) {
                    actors[index].burst = 0
                    actors[index].pause = tier.burst * Tuning.burstPauseFactor
                }
            }
        }
        if (decision.use) use(index)
        val goal = if (sense.visibleEnemy) nearestWaypoint(sense.enemyX, sense.enemyY) else map.center
        refreshPath(index, goal)
    }

    private fun buildSense(index: Int, tier: Tier): Sense {
        val sense = Sense()
        sense.health = actors[index].health
        sense.ammo = actors[index].mag[actors[index].slot]
        sense.mag = maxOf(weaponStats(index).mag, 1)
        sense.recent = actors[index].memory > 0
        sense.attacker = attackersNord == (actors[index].team == Team.NORDLICHT)
        sense.bombDown = bombPlanted
        val home = map.spawnsNord.firstOrNull() ?: 0
        sense.homeX = map.waypoints[home].x
        sense.homeY = map.waypoints[home].y
        val enemy = nearestHostile(index)
        if (enemy != null) {
            sense.enemyX = actors[enemy].x
            sense.enemyY = actors[enemy].y
            sense.enemyZ = actors[enemy].feet + Tuning.standEye / 2
            val dx = sense.enemyX - actors[index].x
            val dy = sense.enemyY - actors[index].y
            sense.enemyDist = isqrt(dx.toLong() * dx + dy.toLong() * dy)
            sense.enemyClose = sense.enemyDist < Tuning.closeEnemy
            val yaw = Trig.atan2(dy, dx)
            val gap = abs(Angle(actors[index].yaw).delta(Angle(yaw)))
            val seen = actors[index].flash == 0 && gap <= Tuning.visionHalf && lineOpen(index, enemy)
            sense.visibleEnemy = seen
        }
        sense.lastSeen(actors[index].lastX, actors[index].lastY)
        if (!sense.visibleEnemy) {
            for (noise in noises) {
                val dx = noise.x - actors[index].x
                val dy = noise.y - actors[index].y
                val dist = isqrt(dx.toLong() * dx + dy.toLong() * dy)
                if (dist <= tier.hearing) {
                    sense.heard = true
                    sense.goalX = noise.x
                    sense.goalY = noise.y
                }
            }
        }
        sense.atSite = atSite(index)
        val next = actors[index].path.firstOrNull()
        if (next != null && next in map.waypoints.indices) {
            sense.goalX = map.waypoints[next].x
            sense.goalY = map.waypoints[next].y
            sense.nextX = sense.goalX
            sense.nextY = sense.goalY
            sense.corner = map.waypoints[next].neighbors.size != 2
        } else if (map.center in map.waypoints.indices) {
            sense.goalX = map.waypoints[map.center].x
            sense.goalY = map.waypoints[map.center].y
        }
        val flank = flankPoint(index)
        if (flank != null) {
            sense.flankReady = true
            sense.flankX = flank.first
            sense.flankY = flank.second
        }
        return sense
    }

    fun nearestHostile(index: Int): Int? {
        var best: Int? = null
        var bestD = Long.MAX_VALUE
        for (other in actors.indices) {
            if (!hostile(index, other)) continue
            val dx = (actors[index].x - actors[other].x).toLong()
            val dy = (actors[index].y - actors[other].y).toLong()
            val dist = dx * dx + dy * dy
            if (dist < bestD) {
                bestD = dist
                best = other
            }
        }
        return best
    }

    private fun lineOpen(from: Int, to: Int): Boolean {
        val yaw = Trig.atan2(actors[to].y - actors[from].y, actors[to].x - actors[from].x)
        val hit = Hitscan.trace(map, actors, from, yaw, 0, 80000, openDoors) { it == to }
        return hit?.actor == to
    }

    fun atSite(index: Int): Boolean {
        for (site in map.sites) {
            if (site !in map.waypoints.indices) continue
            val point = map.waypoints[site]
            val dx = actors[index].x - point.x
            val dy = actors[index].y - point.y
            if (isqrt(dx.toLong() * dx + dy.toLong() * dy) <= Tuning.siteRadius) return true
        }
        if (bombPlanted) {
            val dx = actors[index].x - bombX
            val dy = actors[index].y - bombY
            if (isqrt(dx.toLong() * dx + dy.toLong() * dy) <= Tuning.siteRadius) return true
        }
        return false
    }

    private fun refreshPath(index: Int, goal: Int) {
        actors[index].pathAge += 1
        if (actors[index].path.isNotEmpty() && actors[index].pathAge <= 15) return
        val start = nearestWaypoint(index)
        actors[index].path = AStar.path(map.waypoints, start, goal) { true }.toMutableList()
        actors[index].pathAge = 0
    }

    fun nearestWaypoint(index: Int): Int = nearestWaypoint(actors[index].x, actors[index].y)

    fun nearestWaypoint(x: Int, y: Int): Int {
        var best = 0
        var bestD = Long.MAX_VALUE
        for (wp in map.waypoints.indices) {
            val dx = (x - map.waypoints[wp].x).toLong()
            val dy = (y - map.waypoints[wp].y).toLong()
            val dist = dx * dx + dy * dy
            if (dist < bestD) {
                bestD = dist
                best = wp
            }
        }
        return best
    }

    private fun flankPoint(index: Int): Pair<Int, Int>? {
        val here = nearestWaypoint(index)
        if (here !in map.waypoints.indices) return null
        val skip = actors[index].path.firstOrNull()
        for (next in map.waypoints[here].neighbors) {
            if (next != skip) return map.waypoints[next].x to map.waypoints[next].y
        }
        return null
    }

    private fun stepHorde(index: Int) {
        val kind = actors[index].horde ?: return
        val target = nearestHostile(index) ?: return
        val goal = nearestWaypoint(target)
        refreshPath(index, goal)
        val next = actors[index].path.firstOrNull()
        if (next != null) {
            val bar = barricades.indexOfFirst { it.waypoint == next && it.hp > 0 }
            if (bar >= 0) {
                barricades[bar].hp -= Tuning.hordeMelee
                return
            }
        }
        val dx = actors[target].x - actors[index].x
        val dy = actors[target].y - actors[index].y
        val dist = isqrt(dx.toLong() * dx + dy.toLong() * dy)
        if (dist <= Tuning.hordeReach) {
            actors[target].health -= Tuning.hordeMelee
            actors[target].hurt = true
            if (actors[target].health <= 0) kill(index, target)
            return
        }
        val yaw = Trig.atan2(dy, dx)
        actors[index].yaw = yaw
        val wish = Motion.wish(yaw, 0, Tuning.stickFull, HordeTable.speed(kind))
        slide(index, wish.first, wish.second)
    }

    private fun pumpHorde() {
        val alive = actors.count { it.alive && it.horde != null }
        if (alive >= Tuning.hordeCap || queue.isEmpty()) return
        val kind = queue.removeAt(0)
        val defenders = actors.indices.filter { actors[it].alive && actors[it].horde == null }.map { nearestWaypoint(it) }
        val occupied = actors.filter { it.alive }.mapNotNull { map.cell(it.x, it.y) }.toSet()
        val spots = HordeSpawn.choose(map, defenders, occupied, 1, rng)
        val spot = spots.firstOrNull() ?: return
        val point = map.waypoints[spot]
        val actor = blank(Team.SUEDWALL, false, point.x, point.y, point.z)
        actor.horde = kind
        actor.health = HordeTable.scaledHp(kind, wave)
        actor.armor = 0
        actors.add(actor)
    }

    private fun connectorBarricades(): List<Barricade> {
        val list = ArrayList<Barricade>()
        for (line in map.connectors) {
            val mid = line.drop(1).firstOrNull() ?: line.firstOrNull() ?: continue
            val cell = mid.row * map.width + mid.col
            if (cell !in map.cellWaypoint.indices) continue
            val wp = map.cellWaypoint[cell]
            if (wp < 0) continue
            list.add(Barricade(cell, wp, Tuning.barricadeHp))
        }
        return list
    }

    fun nearestBarricade(index: Int): Int? {
        var best: Int? = null
        var bestD = Long.MAX_VALUE
        for ((offset, bar) in barricades.withIndex()) {
            if (bar.waypoint !in map.waypoints.indices) continue
            val point = map.waypoints[bar.waypoint]
            val dx = (actors[index].x - point.x).toLong()
            val dy = (actors[index].y - point.y).toLong()
            val dist = dx * dx + dy * dy
            if (dist < bestD && dist < 2000L * 2000L) {
                bestD = dist
                best = offset
            }
        }
        return best
    }

    private fun resolveObjective() {
        if (config.mode == Mode.OBJEKT) tickBomb()
        if (config.mode == Mode.SCHWARM) tickSchwarm()
    }

    fun tickBomb() {
        for (index in actors.indices) {
            val attacking = attackersNord == (actors[index].team == Team.NORDLICHT)
            val on = atSite(index) && actors[index].alive && !actors[index].hurt
            if (actors[index].using && on) {
                actors[index].plant += 1
            } else {
                actors[index].plant = 0
            }
            if (!bombPlanted && attacking && actors[index].plant >= Tuning.plantTicks) {
                bombPlanted = true
                bombFuse = Tuning.fuseTicks
                bombX = actors[index].x
                bombY = actors[index].y
                actors[index].plant = 0
                events.add(SimEvent.CalloutEv(index, Callout.PLANTED))
            }
            if (bombPlanted && !attacking && actors[index].plant >= Tuning.defuseTicks) {
                bombPlanted = false
                bombFuse = 0
                events.add(SimEvent.CalloutEv(index, Callout.DEFUSING))
                finishRound(actors[index].team)
            }
        }
        if (bombPlanted) {
            bombFuse -= 1
            if (bombFuse <= 0) {
                finishRound(if (attackersNord) Team.NORDLICHT else Team.SUEDWALL)
            }
        }
        val nordAlive = actors.any { it.alive && it.team == Team.NORDLICHT && it.horde == null }
        val sudAlive = actors.any { it.alive && it.team == Team.SUEDWALL && it.horde == null }
        if (!nordAlive) finishRound(Team.SUEDWALL)
        if (!sudAlive) finishRound(Team.NORDLICHT)
    }

    private fun tickSchwarm() {
        val defenders = actors.any { it.alive && it.horde == null }
        if (!defenders) {
            hordeWin = true
            events.add(SimEvent.HordeWon)
            phase = Phase.RESOLVE
            phaseTick = 0
            ended = true
            return
        }
        val hordeAlive = actors.any { it.alive && it.horde != null }
        if (queue.isEmpty() && !hordeAlive) {
            events.add(SimEvent.WaveCleared(wave))
            if (wave >= Tuning.schwarmWaves) {
                defendersWin = true
                phase = Phase.RESOLVE
                phaseTick = 0
                ended = true
            } else {
                phase = Phase.INTERMISSION
                phaseTick = 0
            }
        }
    }

    private fun beginWave(number: Int) {
        wave = number
        queue.clear()
        queue.addAll(HordeTable.kinds(number))
        phase = Phase.LIVE
        phaseTick = 0
        for (index in barricades.indices) barricades[index].hp = Tuning.barricadeHp
    }

    private fun sustainChannels() {
        for (index in actors.indices) {
            if (actors[index].hurt) {
                actors[index].bandage = 0
                actors[index].plant = 0
            }
            if (actors[index].bandage > 0) {
                actors[index].bandage -= 1
                if (actors[index].bandage == 0 && !actors[index].bandageUsed) {
                    actors[index].health = minOf(Tuning.healthStart, actors[index].health + Tuning.bandageHeal)
                    actors[index].bandageUsed = true
                }
            }
            if (actors[index].reload > 0) {
                actors[index].reload -= 1
                if (actors[index].reload == 0) finishReload(index)
            }
            actors[index].recoil.recover(weaponStats(index))
        }
    }

    private fun finishReload(index: Int) {
        val slot = actors[index].slot
        val stats = weaponStats(index)
        val need = stats.mag - actors[index].mag[slot]
        val take = minOf(need, actors[index].reserve[slot])
        actors[index].mag[slot] += take
        actors[index].reserve[slot] -= take
        events.add(SimEvent.ReloadDone(index))
    }

    private fun beginReload(index: Int) {
        val slot = actors[index].slot
        val stats = weaponStats(index)
        if (stats.mag <= 0 || actors[index].reload != 0) return
        if (actors[index].mag[slot] >= stats.mag || actors[index].reserve[slot] <= 0) return
        actors[index].reload = if (stats.shell > 0) stats.shell else stats.reload
    }

    fun fire(index: Int, botError: Int) {
        if (actors[index].cooldown != 0 || actors[index].reload != 0 || !actors[index].alive) return
        val slot = actors[index].slot
        val stats = weaponStats(index)
        if (stats.projectile) {
            throwGrenade(index, stats)
            return
        }
        if (stats.mag > 0 && actors[index].mag[slot] <= 0) {
            beginReload(index)
            return
        }
        val pellets = maxOf(stats.pellets, 1)
        repeat(pellets) {
            var yaw = actors[index].yaw + actors[index].recoil.yaw + botError
            val pitch = actors[index].pitch + actors[index].recoil.pitch
            val cone = if (actors[index].ads > stats.adsTicks / 2) stats.adsSpread else stats.hipSpread
            if (cone > 0) {
                yaw += rng.below(cone + 1) - cone / 2
            }
            val hit = Hitscan.trace(
                map, actors, index, yaw, pitch,
                maxOf(stats.range, Tuning.knifeRange), openDoors
            ) { hostile(index, it) } ?: return@repeat
            val victim = hit.actor ?: return@repeat
            val armor = DamageModel.ArmorBox(actors[victim].armor)
            val raw = DamageModel.falloff(stats.damage, hit.distance, stats)
            val front = DamageModel.front(
                actors[victim].yaw,
                actors[victim].x - actors[index].x,
                actors[victim].y - actors[index].y
            )
            val amount = DamageModel.dealt(raw, hit.zone, front, armor)
            actors[victim].armor = armor.value
            actors[victim].health -= amount
            actors[victim].hurt = true
            events.add(SimEvent.Hit(index, victim, amount, hit.zone == digital.lumvero.strike.core.weapons.Zone.HEAD))
            if (actors[index].human) {
                tutorial.note(0, false, true, actors[index].lean)
            }
            if (actors[victim].health <= 0) kill(index, victim)
        }
        actors[index].recoil.fired(stats)
        actors[index].cooldown = stats.interval
        if (stats.mag > 0) actors[index].mag[slot] -= 1
        nextNoises.add(Noise(actors[index].x, actors[index].y, stats.noise))
        events.add(SimEvent.Fired(index))
    }

    fun kill(killer: Int, victim: Int) {
        if (!actors[victim].alive) return
        actors[victim].alive = false
        actors[victim].health = 0
        actors[killer].kills += 1
        if (actors[killer].team == Team.NORDLICHT) roundNord += 1 else roundSud += 1
        events.add(SimEvent.Killed(killer, victim))
        val respawn = config.mode == Mode.GEFECHT || config.mode == Mode.DEATHMATCH || actors[victim].dummy
        if (respawn) actors[victim].respawn = Tuning.respawnTicks
        if (config.mode == Mode.GEFECHT && (roundNord >= Tuning.tdmEarlyKills || roundSud >= Tuning.tdmEarlyKills)) {
            finishRound(roundWinner())
        }
    }

    fun use(index: Int) {
        actors[index].using = true
        val door = adjacentDoor(index)
        if (door != null) {
            openDoors.add(door)
            doorLeft[door] = Tuning.doorTicks
            return
        }
        if (config.mode == Mode.SCHWARM) {
            val bar = nearestBarricade(index)
            if (bar != null) {
                barricades[bar].hp = minOf(Tuning.barricadeHp, barricades[bar].hp + Tuning.barricadeRepair)
                return
            }
        }
        if (actors[index].bandageUsed || actors[index].health >= Tuning.healthStart) return
        actors[index].bandage = Tuning.bandageTicks
    }

    private fun adjacentDoor(index: Int): Int? {
        val cell = map.cell(actors[index].x, actors[index].y) ?: return null
        val col = cell % map.width
        val row = cell / map.width
        for ((dx, dy) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 0 to 0)) {
            val nx = col + dx
            val ny = row + dy
            if (nx < 0 || ny < 0 || nx >= map.width || ny >= map.height) continue
            val next = ny * map.width + nx
            if (map.cells[next].door && !openDoors.contains(next)) return next
        }
        return null
    }

    private fun weaponStats(index: Int): digital.lumvero.strike.core.weapons.WeaponStats {
        val id = actors[index].weapons[actors[index].slot]
        return WeaponTable.with(WeaponTable.stats(id), actors[index].attachments)
    }

    private fun throwGrenade(index: Int, stats: digital.lumvero.strike.core.weapons.WeaponStats) {
        val slot = actors[index].slot
        if (actors[index].mag[slot] <= 0) return
        actors[index].mag[slot] -= 1
        val yaw = actors[index].yaw
        val speed = Tuning.mmPerTick(Tuning.throwMmPerSec)
        grenades.add(
            Flying(
                x = actors[index].x,
                y = actors[index].y,
                z = actors[index].feet + Tuning.standEye,
                vx = Trig.cos(yaw) * speed / Trig.SCALE,
                vy = Trig.sin(yaw) * speed / Trig.SCALE,
                vz = Tuning.mmPerTick(Tuning.throwUp),
                fuse = stats.fuse,
                kind = stats.klass,
                owner = index,
                grav = 0
            )
        )
        events.add(SimEvent.Threw(index))
    }

    private fun flyGrenades() {
        val kept = ArrayList<Flying>()
        for (grenade in grenades) {
            grenade.grav += Tuning.gravity
            grenade.vz -= grenade.grav / (Tuning.tickHz * Tuning.tickHz)
            grenade.x += grenade.vx
            grenade.y += grenade.vy
            grenade.z += grenade.vz
            grenade.fuse -= 1
            if (grenade.fuse <= 0) explode(grenade) else kept.add(grenade)
        }
        grenades.clear()
        grenades.addAll(kept)
    }

    private fun explode(grenade: Flying) {
        val stats = WeaponTable.all.firstOrNull { it.klass == grenade.kind } ?: WeaponTable.stats(WeaponId.WURFKERN)
        for (index in actors.indices) {
            if (!actors[index].alive || !hostile(grenade.owner, index)) continue
            val dx = actors[index].x - grenade.x
            val dy = actors[index].y - grenade.y
            val dist = isqrt(dx.toLong() * dx + dy.toLong() * dy)
            if (dist > stats.blast) continue
            if (grenade.kind == WeaponClass.FRAG) {
                val span = maxOf(stats.blast, 1)
                val drop = stats.damage - stats.edge
                val amount = stats.damage - drop * dist / span
                actors[index].health -= amount
                actors[index].hurt = true
                if (actors[index].health <= 0) kill(grenade.owner, index)
            } else if (grenade.kind == WeaponClass.FLASH) {
                actors[index].flash = Tuning.flashMax * (stats.blast - dist) / maxOf(stats.blast, 1)
            }
        }
    }
}
