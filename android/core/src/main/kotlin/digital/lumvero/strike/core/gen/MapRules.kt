package digital.lumvero.strike.core.gen

import digital.lumvero.strike.core.weapons.MapId
import kotlin.math.abs

/** Spec 9. Grid checks for sight, cover, travel, spawns, and the six themes. */
object MapRules {
    fun problems(source: MapSource): List<String> {
        val found = ArrayList<String>()
        val rows = source.rows
        val width = rows.firstOrNull()?.length
        if (width == null || rows.any { it.length != width }) {
            return listOf("${source.id.raw} ragged rows")
        }
        val height = rows.size
        fun at(point: GridPoint): Char? {
            if (point.row < 0 || point.row >= height || point.col < 0 || point.col >= width) return null
            return rows[point.row][point.col]
        }
        fun walkable(ch: Char): Boolean = ch !in " #cwMH"
        fun solid(ch: Char): Boolean = ch == '#' || ch == 'c' || ch == 'w' || ch == 'M'
        fun heightOf(ch: Char): Int {
            val digit = ch.digitToIntOrNull()
            if (digit != null) return digit * 400
            if (ch == 'K') return 2400
            return 0
        }
        if (source.lanes.size != 3) found.add("lanes")
        if (source.connectors.size != 2) found.add("connectors")
        if (source.vertical.isEmpty()) found.add("vertical")
        val lines = source.lanes + source.connectors + listOf(source.vertical)
        for (line in lines) {
            for (i in 0 until line.size - 1) {
                val a = line[i]
                val b = line[i + 1]
                val step = abs(a.col - b.col) + abs(a.row - b.row)
                if (step != 1) found.add("diagonal")
            }
            for (point in line) {
                val ch = at(point)
                if (ch == null || !walkable(ch)) {
                    found.add("blocked-line")
                    break
                }
            }
        }
        val cells = ArrayList<GridPoint>()
        val nord = ArrayList<GridPoint>()
        val sued = ArrayList<GridPoint>()
        var center: GridPoint? = null
        var walkCount = 0
        var coverPieces = 0
        for (row in 0 until height) {
            val chars = rows[row]
            for (col in 0 until width) {
                val ch = chars[col]
                if (walkable(ch)) {
                    walkCount += 1
                    cells.add(GridPoint(col, row))
                }
                if (ch == 'c' || ch == 'w') coverPieces += 1
                if (ch == 'n') nord.add(GridPoint(col, row))
                if (ch == 's') sued.add(GridPoint(col, row))
                if (ch == '+') center = GridPoint(col, row)
                if (ch == '#' || ch == 'M' || ch == 'H') {
                    for ((dx, dy) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                        val nx = col + dx
                        val ny = row + dy
                        if (nx >= 0 && ny >= 0 && nx < width && ny < height && walkable(rows[ny][nx])) {
                            coverPieces += 1
                        }
                    }
                }
            }
        }
        if (nord.size != 4 || sued.size != 4) found.add("spawns")
        val goal = center
        if (goal == null) {
            found.add("center")
            return found
        }
        if (coverPieces * 2 < walkCount) found.add("cover")
        fun los(a: GridPoint, b: GridPoint): Boolean {
            var x = a.col
            var y = a.row
            val dx = abs(b.col - a.col)
            val dy = abs(b.row - a.row)
            val sx = if (a.col < b.col) 1 else -1
            val sy = if (a.row < b.row) 1 else -1
            var err = dx - dy
            while (x != b.col || y != b.row) {
                if (!(x == a.col && y == a.row) && solid(rows[y][x])) return false
                val doubled = 2 * err
                if (doubled > -dy) {
                    err -= dy
                    x += sx
                }
                if (doubled < dx) {
                    err += dx
                    y += sy
                }
            }
            return true
        }
        for (i in cells.indices) {
            for (j in (i + 1) until cells.size) {
                val a = cells[i]
                val b = cells[j]
                val ddx = a.col - b.col
                val ddy = a.row - b.row
                val dist2 = ddx * ddx + ddy * ddy
                if (dist2.toLong() * 4_000_000L > 28000L * 28000L && los(a, b)) {
                    found.add("sight")
                    break
                }
            }
            if ("sight" in found) break
        }
        for (a in nord) {
            if (sued.any { los(a, it) }) {
                found.add("spawn-sight")
                break
            }
        }
        fun travel(start: GridPoint): Int? {
            val queue = ArrayList<GridPoint>()
            queue.add(start)
            val dist = HashMap<GridPoint, Int>()
            dist[start] = 0
            var cursor = 0
            while (cursor < queue.size) {
                val current = queue[cursor]
                cursor += 1
                if (current == goal) return dist[current]
                for ((dx, dy) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val next = GridPoint(current.col + dx, current.row + dy)
                    val ch = at(next) ?: continue
                    if (!walkable(ch) || dist.containsKey(next)) continue
                    val here = at(current) ?: '.'
                    if (abs(heightOf(here) - heightOf(ch)) > 450) continue
                    dist[next] = (dist[current] ?: 0) + 1
                    queue.add(next)
                }
            }
            return null
        }
        for (spawn in nord + sued) {
            val steps = travel(spawn)
            if (steps == null || steps * 2000 > 50400) {
                found.add("travel")
                break
            }
        }
        found.addAll(theme(source, rows, ::los))
        return found
    }

    private fun theme(
        source: MapSource,
        rows: List<String>,
        los: (GridPoint, GridPoint) -> Boolean
    ): List<String> {
        return when (source.id) {
            MapId.WERKHOF -> {
                val text = rows.joinToString("")
                val windows = text.count { it == 'H' }
                val balcony = text.count { it == 'K' }
                if (windows >= 4 && text.contains('d') && balcony >= 3) emptyList() else listOf("yard")
            }
            MapId.LANGHOF -> {
                if (source.lanes[0].size <= source.lanes[1].size) listOf("long-short")
                else if (leaks(source.lanes[2], source) == 0) emptyList() else listOf("tunnel")
            }
            MapId.RINGGASSE -> if (los(GridPoint(2, 7), GridPoint(14, 7))) listOf("diameter") else emptyList()
            MapId.TURMWERK -> {
                val top = source.vertical.lastOrNull() ?: return listOf("tower")
                val near = abs(top.col - 11)
                val far = abs(top.col - 3)
                if (near < far) emptyList() else listOf("tower")
            }
            MapId.KERNHOF -> {
                val center = find('+', rows) ?: return listOf("room")
                val count = cells(rows).count {
                    maxOf(abs(it.col - center.col), abs(it.row - center.row)) <= 1
                }
                if (count in 4..9) emptyList() else listOf("room")
            }
            MapId.BRUCHHALLE -> {
                val raised = source.lanes.any { lane ->
                    lane.any { point -> rows[point.row][point.col] == 'K' }
                }
                val ground = source.lanes.count { lane ->
                    lane.all { "K123456".indexOf(rows[it.row][it.col]) < 0 }
                }
                if (raised && ground >= 2) emptyList() else listOf("split")
            }
            MapId.FIRSTGRAT -> {
                val text = rows.joinToString("")
                val short = source.lanes.all { it.size <= 8 }
                if (text.contains('p') && text.contains('t') && short) emptyList() else listOf("bays")
            }
        }
    }

    private fun leaks(lane: List<GridPoint>, source: MapSource): Int {
        val laneSet = lane.toHashSet()
        val connectors = source.connectors.flatten().toHashSet()
        var count = 0
        val rows = source.rows
        for (point in lane) {
            if (point in connectors) continue
            for ((dx, dy) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val next = GridPoint(point.col + dx, point.row + dy)
                if (next in laneSet) continue
                if (next.row < 0 || next.row >= rows.size) continue
                val chars = rows[next.row]
                if (next.col < 0 || next.col >= chars.length) continue
                val ch = chars[next.col]
                if (ch != '#' && ch != 'c' && ch != 'w') count += 1
            }
        }
        return count
    }

    private fun find(mark: Char, rows: List<String>): GridPoint? {
        for ((row, line) in rows.withIndex()) {
            val col = line.indexOf(mark)
            if (col >= 0) return GridPoint(col, row)
        }
        return null
    }

    private fun cells(rows: List<String>): List<GridPoint> {
        val list = ArrayList<GridPoint>()
        for ((row, line) in rows.withIndex()) {
            for ((col, ch) in line.withIndex()) {
                if (ch != '#' && ch != 'c' && ch != 'w') list.add(GridPoint(col, row))
            }
        }
        return list
    }
}
