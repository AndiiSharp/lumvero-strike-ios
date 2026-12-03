package digital.lumvero.strike.core.nav

import digital.lumvero.strike.core.weapons.Tuning
import kotlin.math.abs

data class Waypoint(
    var x: Int,
    var y: Int,
    var z: Int,
    var cell: Int,
    var neighbors: MutableList<Int>,
    var door: Boolean
)

/** Spec 10. Cardinal A* on the waypoint graph. No diagonal cuts. */
object AStar {
    fun path(waypoints: List<Waypoint>, start: Int, goal: Int, allows: (Int) -> Boolean): List<Int> {
        if (start !in waypoints.indices || goal !in waypoints.indices) return emptyList()
        if (start == goal) return listOf(start)
        val open = ArrayList<Int>()
        open.add(start)
        val came = HashMap<Int, Int>()
        val score = HashMap<Int, Int>()
        val estimate = HashMap<Int, Int>()
        score[start] = 0
        estimate[start] = heuristic(waypoints, start, goal)
        while (open.isNotEmpty()) {
            var bestAt = 0
            var bestEst = estimate[open[0]] ?: 0
            for (i in 1 until open.size) {
                val est = estimate[open[i]] ?: 0
                if (est < bestEst) {
                    bestEst = est
                    bestAt = i
                }
            }
            val current = open.removeAt(bestAt)
            if (current == goal) return rebuild(came, current)
            for (next in waypoints[current].neighbors) {
                if (!allows(next)) continue
                val step = (score[current] ?: 0) + Tuning.cell
                if (step < (score[next] ?: Int.MAX_VALUE)) {
                    came[next] = current
                    score[next] = step
                    estimate[next] = step + heuristic(waypoints, next, goal)
                    if (next !in open) open.add(next)
                }
            }
        }
        return emptyList()
    }

    private fun heuristic(waypoints: List<Waypoint>, a: Int, b: Int): Int {
        val dx = abs(waypoints[a].x - waypoints[b].x)
        val dy = abs(waypoints[a].y - waypoints[b].y)
        return dx + dy
    }

    private fun rebuild(came: Map<Int, Int>, goal: Int): List<Int> {
        val path = ArrayList<Int>()
        path.add(goal)
        var cursor = goal
        while (came[cursor] != null) {
            val previous = came[cursor]!!
            path.add(previous)
            cursor = previous
        }
        path.reverse()
        return path
    }
}
