package digital.lumvero.strike.core.gen

import digital.lumvero.strike.core.nav.Waypoint
import digital.lumvero.strike.core.weapons.MapId
import digital.lumvero.strike.core.weapons.PropRole
import digital.lumvero.strike.core.weapons.SurfaceKind
import digital.lumvero.strike.core.weapons.Team
import digital.lumvero.strike.core.weapons.Tuning

data class PropBox(
    val minX: Int,
    val minY: Int,
    val minZ: Int,
    val maxX: Int,
    val maxY: Int,
    val maxZ: Int,
    val blocks: Boolean,
    val cover: Boolean,
    val role: PropRole,
    val palette: Int,
    val doorCell: Int
)

data class MapCell(
    val floor: Int,
    val walkable: Boolean,
    val door: Boolean,
    val surface: SurfaceKind,
    val opening: Boolean = false
)

class CompiledMap(
    val id: MapId,
    val width: Int,
    val height: Int,
    val cells: List<MapCell>,
    val props: List<PropBox>,
    val waypoints: List<Waypoint>,
    val cellWaypoint: IntArray,
    val spawnsNord: List<Int>,
    val spawnsSud: List<Int>,
    val center: Int,
    val sites: List<Int>,
    val pads: List<Int>,
    val dummies: List<Int>,
    val lanes: List<List<GridPoint>>,
    val connectors: List<List<GridPoint>>,
    val vertical: List<GridPoint>
) {
    fun index(col: Int, row: Int): Int = row * width + col

    fun cell(atX: Int, y: Int): Int? {
        val col = atX / Tuning.cell
        val row = y / Tuning.cell
        if (col < 0 || row < 0 || col >= width || row >= height) return null
        return index(col, row)
    }
}

/** Spec 9.2. Turns a text grid into boxes and a waypoint graph. */
object MapCompile {
    fun build(source: MapSource): CompiledMap {
        val width = source.rows[0].length
        val height = source.rows.size
        val cells = ArrayList<MapCell>(width * height)
        val props = ArrayList<PropBox>()
        val nord = ArrayList<Int>()
        val sud = ArrayList<Int>()
        val sites = ArrayList<Int>()
        val pads = ArrayList<Int>()
        val dummies = ArrayList<Int>()
        var centerCell = 0
        for (row in 0 until height) {
            val chars = source.rows[row]
            for (col in 0 until width) {
                val parsed = parse(chars[col])
                cells.add(parsed.cell)
                val originX = col * Tuning.cell
                val originY = row * Tuning.cell
                props.addAll(boxes(parsed, originX, originY, row * width + col))
                if (parsed.spawn == Team.NORDLICHT) nord.add(row * width + col)
                if (parsed.spawn == Team.SUEDWALL) sud.add(row * width + col)
                if (parsed.site != null) sites.add(row * width + col)
                if (parsed.pad) pads.add(row * width + col)
                if (parsed.dummy) dummies.add(row * width + col)
                if (parsed.center) centerCell = row * width + col
            }
        }
        if (source.id != MapId.WERKHOF) props.addAll(pilasters(cells, width, height))
        val waypoints = ArrayList<Waypoint>()
        val cellWaypoint = IntArray(cells.size) { -1 }
        for (index in cells.indices) {
            if (!cells[index].walkable) continue
            val col = index % width
            val row = index / width
            cellWaypoint[index] = waypoints.size
            waypoints.add(
                Waypoint(
                    x = col * Tuning.cell + Tuning.cell / 2,
                    y = row * Tuning.cell + Tuning.cell / 2,
                    z = cells[index].floor,
                    cell = index,
                    neighbors = ArrayList(),
                    door = cells[index].door
                )
            )
        }
        val dirs = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        for (index in waypoints.indices) {
            val cell = waypoints[index].cell
            val col = cell % width
            val row = cell / width
            for ((dx, dy) in dirs) {
                val nx = col + dx
                val ny = row + dy
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue
                val next = ny * width + nx
                val link = cellWaypoint[next]
                if (link < 0) continue
                if (kotlin.math.abs(cells[cell].floor - cells[next].floor) <= Tuning.stepHeight) {
                    waypoints[index].neighbors.add(link)
                }
            }
        }
        fun wps(list: List<Int>): List<Int> = list.mapNotNull { cell ->
            val wp = cellWaypoint[cell]
            if (wp >= 0) wp else null
        }
        return CompiledMap(
            id = source.id,
            width = width,
            height = height,
            cells = cells,
            props = props,
            waypoints = waypoints,
            cellWaypoint = cellWaypoint,
            spawnsNord = wps(nord),
            spawnsSud = wps(sud),
            center = cellWaypoint[centerCell],
            sites = wps(sites),
            pads = wps(pads),
            dummies = wps(dummies),
            lanes = source.lanes,
            connectors = source.connectors,
            vertical = source.vertical
        )
    }

    private class Parsed(
        val cell: MapCell,
        val spawn: Team?,
        val site: Int?,
        val pad: Boolean,
        val dummy: Boolean,
        val center: Boolean,
        val kind: String
    )

    private fun parse(ch: Char): Parsed {
        var floor = 0
        var walk = true
        var door = false
        var surface = SurfaceKind.STONE
        var spawn: Team? = null
        var site: Int? = null
        var pad = false
        var dummy = false
        var center = false
        var opening = false
        when (ch) {
            '#' -> walk = false
            'c', 'w' -> walk = false
            'M' -> walk = false
            'H' -> {
                walk = false
                opening = true
            }
            'd' -> door = true
            'n' -> spawn = Team.NORDLICHT
            's' -> spawn = Team.SUEDWALL
            'a' -> site = 0
            'b' -> site = 1
            '+' -> center = true
            'p' -> pad = true
            't' -> dummy = true
            'm' -> surface = SurfaceKind.METAL
            'o' -> surface = SurfaceKind.WOOD
            'K' -> floor = Tuning.catwalk
            '1', '2', '3', '4', '5', '6' -> floor = (ch.digitToIntOrNull() ?: 0) * Tuning.rampStep
        }
        return Parsed(
            MapCell(floor, walk, door, surface, opening),
            spawn, site, pad, dummy, center, ch.toString()
        )
    }

    private fun boxes(parsed: Parsed, x: Int, y: Int, cell: Int): List<PropBox> {
        val size = Tuning.cell
        val list = ArrayList<PropBox>()
        if (parsed.cell.walkable) {
            list.add(box(x, y, parsed.cell.floor - Tuning.floorSlab, size, Tuning.floorSlab, false, false, PropRole.FLOOR, 1, -1))
        }
        when (parsed.kind) {
            "#" -> list.add(box(x, y, 0, size, Tuning.ceiling, true, false, PropRole.WALL, 0, -1))
            "M" -> list.add(box(x, y, 0, size, Tuning.mediumWall, true, false, PropRole.WALL, 0, -1))
            "H" -> {
                list.add(box(x, y, 0, size, Tuning.windowSill, true, true, PropRole.WALL, 0, -1))
                list.add(
                    box(
                        x, y, Tuning.windowHeader, size, Tuning.windowTop - Tuning.windowHeader,
                        true, false, PropRole.WALL, 0, -1
                    )
                )
            }
            "c" -> list.add(box(x, y, 0, size, Tuning.crateHeight, true, true, PropRole.CRATE, 2, -1))
            "w" -> list.add(box(x, y, 0, size, Tuning.lowHeight, true, true, PropRole.LOW, 2, -1))
            "d" -> list.add(box(x, y, 0, size, Tuning.ceiling, true, false, PropRole.DOOR, 1, cell))
            "K", "1", "2", "3", "4", "5", "6" ->
                list.add(box(x, y, parsed.cell.floor, size, Tuning.floorSlab, false, false, PropRole.RAMP, 1, -1))
        }
        return list
    }

    private fun pilasters(cells: List<MapCell>, width: Int, height: Int): List<PropBox> {
        val list = ArrayList<PropBox>()
        val dirs = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        for (index in cells.indices) {
            if (cells[index].walkable) continue
            val col = index % width
            val row = index / width
            for ((dx, dy) in dirs) {
                val nx = col + dx
                val ny = row + dy
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue
                val next = ny * width + nx
                if (!cells[next].walkable) continue
                val faceX = if (dx == 0) col * Tuning.cell else if (dx > 0) (col + 1) * Tuning.cell else col * Tuning.cell
                val faceY = if (dy == 0) row * Tuning.cell else if (dy > 0) (row + 1) * Tuning.cell else row * Tuning.cell
                val depth = Tuning.pilasterDepth
                val minX = if (dx == 0) faceX + Tuning.cell / 4 else if (dx > 0) faceX else faceX - depth
                val minY = if (dy == 0) faceY + Tuning.cell / 4 else if (dy > 0) faceY else faceY - depth
                val maxX = if (dx == 0) minX + Tuning.pilasterWidth else if (dx > 0) faceX + depth else faceX
                val maxY = if (dy == 0) minY + Tuning.pilasterWidth else if (dy > 0) faceY + depth else faceY
                list.add(
                    PropBox(
                        minX, minY, 0, maxX, maxY, Tuning.lowHeight,
                        true, true, PropRole.PILASTER, 2, -1
                    )
                )
            }
        }
        return list
    }

    private fun box(
        x: Int, y: Int, z: Int, size: Int, tall: Int,
        blocks: Boolean, cover: Boolean, role: PropRole, palette: Int, door: Int
    ) = PropBox(x, y, z, x + size, y + size, z + tall, blocks, cover, role, palette, door)
}
