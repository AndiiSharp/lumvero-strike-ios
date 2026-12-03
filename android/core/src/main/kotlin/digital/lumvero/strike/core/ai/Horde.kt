package digital.lumvero.strike.core.ai

import digital.lumvero.strike.core.gen.CompiledMap
import digital.lumvero.strike.core.math.PCG32
import digital.lumvero.strike.core.weapons.HordeKind
import digital.lumvero.strike.core.weapons.Tuning

/** Spec 19. Wave plan and farthest-border spawns. No currency. */
object HordeTable {
    fun count(wave: Int): Int {
        val n = maxOf(1, wave)
        return Tuning.hordeBase + (n - 1) * Tuning.hordePerWave
    }

    fun hpBps(wave: Int): Int {
        val n = maxOf(1, wave)
        return 10000 + (n - 1) * Tuning.hordeHpStep
    }

    fun kind(index: Int): HordeKind {
        if (index % 5 == 4) return HordeKind.WAELZER
        if (index % 3 == 2) return HordeKind.KLOPFER
        return HordeKind.HUSCHER
    }

    fun kinds(wave: Int): List<HordeKind> = (0 until count(wave)).map { kind(it) }

    fun baseHp(kind: HordeKind): Int = when (kind) {
        HordeKind.HUSCHER -> Tuning.huscherHp
        HordeKind.KLOPFER -> Tuning.klopferHp
        HordeKind.WAELZER -> Tuning.waelzerHp
    }

    fun speed(kind: HordeKind): Int = when (kind) {
        HordeKind.HUSCHER -> Tuning.huscherSpeed
        HordeKind.KLOPFER -> Tuning.klopferSpeed
        HordeKind.WAELZER -> Tuning.waelzerSpeed
    }

    fun scaledHp(kind: HordeKind, wave: Int): Int = baseHp(kind) * hpBps(wave) / 10000
}

data class Barricade(val cell: Int, val waypoint: Int, var hp: Int)

private data class Ranked(val distance: Long, val tie: Int, val index: Int)

object HordeSpawn {
    fun choose(
        map: CompiledMap,
        defenderWaypoints: List<Int>,
        occupied: Set<Int>,
        count: Int,
        rng: PCG32
    ): List<Int> {
        val borders = map.waypoints.indices.filter { isBorder(map, it) && !occupied.contains(map.waypoints[it].cell) }
        val ranked = borders.map { index ->
            val point = map.waypoints[index]
            var best = Long.MAX_VALUE
            for (defender in defenderWaypoints) {
                if (defender !in map.waypoints.indices) continue
                val other = map.waypoints[defender]
                val dx = (point.x - other.x).toLong()
                val dy = (point.y - other.y).toLong()
                best = minOf(best, dx * dx + dy * dy)
            }
            Ranked(best, rng.below(1000), index)
        }
        val sorted = ranked.sortedWith(compareByDescending<Ranked> { it.distance }.thenBy { it.tie })
        return sorted.take(count).map { it.index }
    }

    private fun isBorder(map: CompiledMap, waypoint: Int): Boolean {
        val cell = map.waypoints[waypoint].cell
        val col = cell % map.width
        val row = cell / map.width
        for ((dx, dy) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
            val nx = col + dx
            val ny = row + dy
            if (nx < 0 || ny < 0 || nx >= map.width || ny >= map.height) return true
            if (!map.cells[ny * map.width + nx].walkable) return true
        }
        return false
    }
}
