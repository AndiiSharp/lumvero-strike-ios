package digital.lumvero.strike.core

import digital.lumvero.strike.core.ai.BotBrain
import digital.lumvero.strike.core.ai.HordeSpawn
import digital.lumvero.strike.core.ai.HordeTable
import digital.lumvero.strike.core.ai.Sense
import digital.lumvero.strike.core.gen.MapCompile
import digital.lumvero.strike.core.gen.MapLibrary
import digital.lumvero.strike.core.gen.MapRules
import digital.lumvero.strike.core.math.Angle
import digital.lumvero.strike.core.math.PCG32
import digital.lumvero.strike.core.math.Trig
import digital.lumvero.strike.core.nav.AStar
import digital.lumvero.strike.core.nav.Waypoint
import digital.lumvero.strike.core.save.ProfileSnapshot
import digital.lumvero.strike.core.save.SaveException
import digital.lumvero.strike.core.save.SaveMigration
import digital.lumvero.strike.core.sim.DamageModel
import digital.lumvero.strike.core.sim.Hitscan
import digital.lumvero.strike.core.sim.MatchConfig
import digital.lumvero.strike.core.sim.MatchSim
import digital.lumvero.strike.core.sim.Motion
import digital.lumvero.strike.core.sim.PlayerInput
import digital.lumvero.strike.core.sim.Recoil
import digital.lumvero.strike.core.sim.TutorialState
import digital.lumvero.strike.core.weapons.BotState
import digital.lumvero.strike.core.weapons.DifficultyTable
import digital.lumvero.strike.core.weapons.MapId
import digital.lumvero.strike.core.weapons.Mode
import digital.lumvero.strike.core.weapons.Phase
import digital.lumvero.strike.core.weapons.RankTable
import digital.lumvero.strike.core.weapons.Team
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.WeaponClass
import digital.lumvero.strike.core.weapons.WeaponId
import digital.lumvero.strike.core.weapons.WeaponTable
import digital.lumvero.strike.core.weapons.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs

class MathTests {
    @Test
    fun testPCGRepeats() {
        val a = PCG32(42uL)
        val b = PCG32(42uL)
        repeat(20) { assertEquals(a.next(), b.next()) }
    }

    @Test
    fun testQuadrants() {
        assertEquals(0, Trig.sin(0))
        assertEquals(Trig.SCALE, Trig.sin(Angle.RIGHT))
        assertEquals(Trig.SCALE, Trig.cos(0))
        assertEquals(0, Trig.atan2(0, 1))
        assertEquals(Angle.RIGHT, Trig.atan2(1, 0))
        assertEquals(Angle.TURN / 2, Trig.atan2(0, -1))
        assertEquals(Angle.TURN * 3 / 4, Trig.atan2(-1, 0))
        val diagonal = Trig.atan2(100, 100)
        assertTrue(abs(diagonal - Angle.RIGHT / 2) < 200)
    }
}

class CombatTests {
    @Test
    fun testZonesAndArmor() {
        val height = Tuning.standHeight
        assertEquals(Zone.HEAD, DamageModel.zone(0, height, height - 10))
        assertEquals(Zone.TORSO, DamageModel.zone(0, height, height / 2))
        assertEquals(Zone.LIMB, DamageModel.zone(0, height, 40))
        val armor = DamageModel.ArmorBox(40)
        val head = DamageModel.dealt(41, Zone.HEAD, true, armor)
        assertEquals(41 * Tuning.headBps / 10000, head)
        assertEquals(40, armor.value)
        val frontArmor = DamageModel.ArmorBox(40)
        val torso = DamageModel.dealt(20, Zone.TORSO, true, frontArmor)
        assertTrue(torso < 20)
        assertTrue(frontArmor.value < 40)
        val back = DamageModel.ArmorBox(40)
        val open = DamageModel.dealt(20, Zone.TORSO, false, back)
        assertEquals(20, open)
        assertEquals(40, back.value)
    }

    @Test
    fun testRecoilAlternatesAndResets() {
        val recoil = Recoil()
        val stats = WeaponTable.stats(WeaponId.LEISTE)
        recoil.fired(stats)
        val first = recoil.yaw
        recoil.fired(stats)
        assertTrue(first > 0)
        assertTrue(recoil.yaw < first)
        repeat(Tuning.recoilIdle) { recoil.recover(stats) }
        assertEquals(0, recoil.index)
    }

    @Test
    fun testWeaponsAreTwelve() {
        assertEquals(12, WeaponTable.all.size)
        assertEquals(12, WeaponTable.all.map { it.id }.toSet().size)
        val classes = WeaponTable.all.map { it.klass }.toSet()
        assertTrue(classes.contains(WeaponClass.SMG))
        assertTrue(classes.contains(WeaponClass.RIFLE))
        assertTrue(classes.contains(WeaponClass.DMR))
        assertTrue(classes.contains(WeaponClass.SHOTGUN))
        for (stats in WeaponTable.all) {
            val other = WeaponTable.all.filter { it.id != stats.id }
            val distinct = other.any { peer ->
                peer.interval != stats.interval || peer.recoilV != stats.recoilV ||
                    peer.recoilL != stats.recoilL || peer.adsTicks != stats.adsTicks
            }
            assertTrue(distinct)
        }
    }

    @Test
    fun testNamesAreOriginal() {
        val banned = listOf("counter", "strike", "dust", "mirage", "nuke", "ak47", "glock", "awp", "deagle", "cod")
        val names = WeaponId.entries.map { it.raw } + MapId.entries.map { it.raw } + RankTable.names
        for (name in names) {
            for (token in banned) {
                assertFalse(name.lowercase().contains(token))
            }
        }
    }
}

class WorldTests {
    @Test
    fun testMaps() {
        for (id in MapId.entries) {
            val problems = MapRules.problems(MapLibrary.source(id))
            assertEquals(id.raw, emptyList<String>(), problems)
        }
    }

    @Test
    fun testWerkhofWindowMatchesHitscan() {
        val source = MapLibrary.source(MapId.WERKHOF)
        val map = MapCompile.build(source)
        assertTrue(source.rows.any { it.contains('H') })
        assertTrue(map.props.none { it.role == digital.lumvero.strike.core.weapons.PropRole.PILASTER })
        var windows = 0
        for (row in source.rows.indices) {
            val line = source.rows[row]
            for (col in line.indices) {
                if (line[col] != 'H') continue
                windows += 1
                val x = col * Tuning.cell + Tuning.cell / 2
                val y = row * Tuning.cell + Tuning.cell / 2
                fun blocked(z: Int): Boolean = map.props.any { prop ->
                    prop.blocks && x >= prop.minX && x <= prop.maxX &&
                        y >= prop.minY && y <= prop.maxY && z >= prop.minZ && z <= prop.maxZ
                }
                assertTrue(blocked(Tuning.crouchEye))
                assertFalse(blocked(Tuning.standEye))
                assertTrue(blocked(Tuning.windowHeader + 40))
            }
        }
        assertTrue(windows >= 4)
        val balcony = source.rows.indices.firstNotNullOf { row ->
            val col = source.rows[row].indexOf('K')
            if (col >= 0) map.cellWaypoint[row * map.width + col] else null
        }
        val path = AStar.path(map.waypoints, map.spawnsNord[0], balcony) { true }
        assertTrue(path.isNotEmpty())
        assertTrue(map.waypoints[balcony].z == Tuning.catwalk)
    }

    @Test
    fun testPathAroundWall() {
        val map = MapCompile.build(MapLibrary.source(MapId.LANGHOF))
        val start = map.spawnsNord[0]
        val goal = map.center
        val path = AStar.path(map.waypoints, start, goal) { true }
        assertTrue(path.isNotEmpty())
        assertEquals(start, path.first())
        assertEquals(goal, path.last())
    }

    @Test
    fun testNoPathWhenBlocked() {
        val points = arrayListOf(
            Waypoint(0, 0, 0, 0, mutableListOf(), false),
            Waypoint(10, 0, 0, 1, mutableListOf(), false)
        )
        points[0].neighbors = mutableListOf(1)
        points[1].neighbors = mutableListOf(0)
        val path = AStar.path(points, 0, 1) { false }
        assertTrue(path.isEmpty())
    }

    @Test
    fun testWallStopsAndRampClimbs() {
        val map = MapCompile.build(MapLibrary.source(MapId.BRUCHHALLE))
        val x = intArrayOf(map.waypoints[map.spawnsNord[0]].x)
        val y = intArrayOf(map.waypoints[map.spawnsNord[0]].y)
        val feet = intArrayOf(map.waypoints[map.spawnsNord[0]].z)
        val vx = intArrayOf(0)
        val vy = intArrayOf(0)
        val before = x[0]
        repeat(10) {
            Motion.move(map, x, y, feet, vx, vy, -Tuning.sprintPerTick, 0, emptySet())
        }
        assertTrue(x[0] >= before - Tuning.cell)
        val ramp = map.vertical[0]
        val cell = ramp.row * map.width + ramp.col
        val wp = map.cellWaypoint[cell]
        assertTrue(wp >= 0)
        val rx = intArrayOf(map.waypoints[wp].x)
        val ry = intArrayOf(map.waypoints[wp].y)
        val rf = intArrayOf(map.waypoints[wp].z)
        val rvx = intArrayOf(0)
        val rvy = intArrayOf(0)
        val startFeet = rf[0]
        Motion.move(map, rx, ry, rf, rvx, rvy, 0, Tuning.walkPerTick, emptySet())
        assertTrue(rf[0] >= startFeet)
    }

    @Test
    fun testHitscanWallAndBody() {
        val map = MapCompile.build(MapLibrary.source(MapId.FIRSTGRAT))
        val sim = MatchSim(MatchConfig(mode = Mode.SCHARF, map = MapId.FIRSTGRAT, human = true, primary = WeaponId.KANTE))
        assertTrue(sim.actors.size >= 2)
        sim.actors[0].x = sim.actors[1].x - 1000
        sim.actors[0].y = sim.actors[1].y
        sim.actors[0].feet = sim.actors[1].feet
        sim.actors[0].yaw = 0
        val hit = Hitscan.trace(map, sim.actors, 0, 0, 0, 4000, emptySet()) { it == 1 }
        assertEquals(1, hit?.actor)
        sim.actors[0].x = 1000
        sim.actors[0].y = 1000
        sim.actors[0].feet = 0
        val blocked = Hitscan.trace(map, sim.actors, 0, 0, 0, 6000, emptySet()) { it == 1 }
        assertNull(blocked?.actor)
    }
}

class MatchTests {
    @Test
    fun testFreezeThenLive() {
        val sim = MatchSim(MatchConfig(mode = Mode.GEFECHT, map = MapId.LANGHOF, seed = 3uL, human = true))
        val health = sim.actors[4].health
        val firing = PlayerInput(0, 1000, 0, 0, true, false, false, false, false, 0, 0)
        sim.step(firing)
        assertEquals(Phase.FREEZE, sim.phase)
        assertEquals(health, sim.actors[4].health)
        repeat(Tuning.freezeTicks) { sim.step(PlayerInput.idle) }
        assertEquals(Phase.LIVE, sim.phase)
    }

    @Test
    fun testBotStates() {
        val tier = DifficultyTable.tier(3)
        val rng = PCG32(1uL)
        val sense = Sense()
        assertEquals(BotState.PATROL, BotBrain.decide(sense, tier, rng).state)
        sense.heard = true
        assertEquals(BotState.INVESTIGATE, BotBrain.decide(sense, tier, rng).state)
        sense.heard = false
        sense.visibleEnemy = true
        sense.flankReady = false
        assertEquals(BotState.ENGAGE, BotBrain.decide(sense, tier, rng).state)
        sense.flankReady = true
        var flanked = false
        repeat(40) {
            val roll = PCG32(if (flanked) 2uL else 9uL)
            if (BotBrain.decide(sense, tier, roll).state == BotState.FLANK) flanked = true
        }
        assertTrue(flanked)
        sense.visibleEnemy = false
        sense.health = 20
        sense.recent = true
        assertEquals(BotState.RETREAT, BotBrain.decide(sense, DifficultyTable.tier(3), rng).state)
        sense.health = 100
        sense.recent = false
        sense.ammo = 0
        assertEquals(BotState.RELOAD, BotBrain.decide(sense, tier, rng).state)
        sense.ammo = 30
        sense.attacker = true
        sense.atSite = true
        sense.enemyClose = false
        sense.bombDown = false
        assertEquals(BotState.PLANT, BotBrain.decide(sense, tier, rng).state)
    }

    @Test
    fun testTierErrorShrinks() {
        val low = PCG32(9uL)
        val high = PCG32(9uL)
        var lowSum = 0
        var highSum = 0
        repeat(80) {
            lowSum += abs(BotBrain.aimError(DifficultyTable.tier(1), low))
            highSum += abs(BotBrain.aimError(DifficultyTable.tier(5), high))
        }
        assertTrue(lowSum > highSum)
    }

    @Test
    fun testBombPlantAndDefuse() {
        val sim = MatchSim(MatchConfig(mode = Mode.OBJEKT, map = MapId.LANGHOF, seed = 5uL, human = true))
        val site = sim.map.waypoints[sim.map.sites[0]]
        sim.actors[0].x = site.x
        sim.actors[0].y = site.y
        sim.actors[0].feet = site.z
        repeat(Tuning.plantTicks) {
            sim.actors[0].using = true
            sim.tickBomb()
        }
        assertTrue(sim.bombPlanted)
        sim.actors[0].x = 0
        sim.actors[0].using = false
        val defender = sim.actors.indexOfFirst { it.team == Team.SUEDWALL }.let { if (it < 0) 4 else it }
        sim.actors[defender].x = sim.bombX
        sim.actors[defender].y = sim.bombY
        sim.actors[defender].alive = true
        repeat(Tuning.defuseTicks) {
            sim.actors[defender].using = true
            sim.tickBomb()
        }
        assertFalse(sim.bombPlanted)
    }

    @Test
    fun testDeathmatchIsPersonal() {
        val sim = MatchSim(MatchConfig(mode = Mode.DEATHMATCH, map = MapId.KERNHOF, seed = 8uL, human = true))
        repeat(Tuning.freezeTicks) { sim.step(PlayerInput.idle) }
        sim.actors[1].x = sim.actors[0].x + 900
        sim.actors[1].y = sim.actors[0].y
        sim.actors[1].feet = sim.actors[0].feet
        sim.actors[0].slot = 2
        sim.actors[0].yaw = 0
        val shot = PlayerInput(0, 0, 0, 0, true, false, false, false, false, 0, 2)
        sim.step(shot)
        assertTrue(sim.actors[0].kills + (100 - sim.actors[1].health) > 0)
    }

    @Test
    fun testHordePlanScalesAndSpawnsStable() {
        assertEquals(4, HordeTable.count(1))
        assertEquals(8, HordeTable.count(3))
        assertEquals(10800, HordeTable.hpBps(2))
        assertEquals(digital.lumvero.strike.core.weapons.HordeKind.WAELZER, HordeTable.kind(4))
        assertEquals(digital.lumvero.strike.core.weapons.HordeKind.KLOPFER, HordeTable.kind(2))
        assertEquals(digital.lumvero.strike.core.weapons.HordeKind.HUSCHER, HordeTable.kind(0))
        val map = MapCompile.build(MapLibrary.source(MapId.RINGGASSE))
        val rngA = PCG32(11uL)
        val rngB = PCG32(11uL)
        val occupied = setOf(map.waypoints[map.center].cell)
        val a = HordeSpawn.choose(map, listOf(map.center), occupied, 3, rngA)
        val b = HordeSpawn.choose(map, listOf(map.center), occupied, 3, rngB)
        assertEquals(a, b)
        assertFalse(a.contains(map.center))
        val simA = MatchSim(MatchConfig(mode = Mode.SCHWARM, map = MapId.RINGGASSE, seed = 11uL, human = false))
        val simB = MatchSim(MatchConfig(mode = Mode.SCHWARM, map = MapId.RINGGASSE, seed = 11uL, human = false))
        repeat(40) {
            simA.step(PlayerInput.idle)
            simB.step(PlayerInput.idle)
        }
        assertEquals(simA.trace, simB.trace)
        assertTrue(simA.actors.count { it.horde != null } > 0)
    }

    @Test
    fun testSaveMigration() {
        val versionOne = ProfileSnapshot.fresh(99uL)
        val data = SaveMigration.encode(versionOne)
        val back = SaveMigration.migrate(data, 1uL)
        assertEquals(versionOne, back)
        val old = """{"schemaVersion":0,"xp":12}""".toByteArray()
        val migrated = SaveMigration.migrate(old, 5uL)
        assertEquals(1, migrated.schemaVersion)
        assertEquals(12, migrated.xp)
        assertEquals(5uL, migrated.seed)
        val future = """{"schemaVersion":9}""".toByteArray()
        try {
            SaveMigration.migrate(future, 1uL)
            fail("future schema must be refused")
        } catch (error: SaveException) {
            assertNotNull(error)
        }
    }

    @Test
    fun testTutorialSkip() {
        val tutorial = TutorialState()
        tutorial.note(Tuning.lookGate, true, true, 0)
        tutorial.note(0, false, true, 0)
        tutorial.note(0, false, true, Tuning.peekLean)
        assertTrue(tutorial.done)
        val skipped = TutorialState()
        skipped.skipped = true
        assertTrue(skipped.done)
    }

    @Test
    fun testGoldenTrace() {
        fun run(): ULong {
            val sim = MatchSim(
                MatchConfig(
                    mode = Mode.GEFECHT,
                    map = MapId.LANGHOF,
                    tier = 3,
                    seed = Tuning.goldenSeed,
                    human = false
                )
            )
            repeat(Tuning.goldenTicks) { sim.step(PlayerInput.idle) }
            return sim.trace
        }
        val first = run()
        assertEquals(first, run())
        assertEquals(first.toString(16), Golden.trace, first)
    }

    /**
     * Werkhof, seed 42, tier 3, human false, Bot-Gefecht, 360 ticks.
     * Raw "werkhof" is 7 characters, so the PCG stream is sequence 8, the same
     * index Langhof uses. The grid is different, so this hash is not Langhof's.
     * An iOS port reproduces it by compiling the same grid and stepping the same sim.
     */
    @Test
    fun testWerkhofTrace() {
        fun run(): ULong {
            val sim = MatchSim(
                MatchConfig(
                    mode = Mode.GEFECHT,
                    map = MapId.WERKHOF,
                    tier = 3,
                    seed = Tuning.goldenSeed,
                    human = false
                )
            )
            repeat(Tuning.goldenTicks) { sim.step(PlayerInput.idle) }
            return sim.trace
        }
        val first = run()
        assertEquals(first, run())
        assertEquals(first.toString(16), Golden.werkhof, first)
    }
}

object Golden {
    const val trace: ULong = 2_138_762_608_738_136_477uL
    const val werkhof: ULong = 15_149_541_577_533_134_095uL
}
