package digital.lumvero.strike.core.sim

import digital.lumvero.strike.core.gen.CompiledMap
import digital.lumvero.strike.core.gen.PropBox
import digital.lumvero.strike.core.math.Trig
import digital.lumvero.strike.core.math.clampInt
import digital.lumvero.strike.core.math.isqrt
import digital.lumvero.strike.core.weapons.Tuning
import kotlin.math.abs

/** Spec 4. Circle motor, step height, no jump. */
object Motion {
    fun blocked(map: CompiledMap, x: Int, y: Int, openDoors: Set<Int>): Boolean {
        val radius = Tuning.radius
        for (prop in map.props) {
            if (!prop.blocks) continue
            if (prop.doorCell >= 0 && openDoors.contains(prop.doorCell)) continue
            if (circleHits(x, y, radius, prop)) return true
        }
        return false
    }

    fun move(
        map: CompiledMap,
        x: IntArray,
        y: IntArray,
        feet: IntArray,
        velX: IntArray,
        velY: IntArray,
        wishX: Int,
        wishY: Int,
        openDoors: Set<Int>
    ) {
        if (wishX == 0 && wishY == 0) {
            velX[0] = velX[0] * (Tuning.bleedDen - Tuning.bleedNum) / Tuning.bleedDen
            velY[0] = velY[0] * (Tuning.bleedDen - Tuning.bleedNum) / Tuning.bleedDen
        } else {
            velX[0] += (wishX - velX[0]) * Tuning.accelNum / Tuning.accelDen
            velY[0] += (wishY - velY[0]) * Tuning.accelNum / Tuning.accelDen
        }
        tryAxis(map, x, y, feet, velX[0], 0, openDoors)
        tryAxis(map, x, y, feet, 0, velY[0], openDoors)
    }

    fun wish(yaw: Int, stickX: Int, stickY: Int, speed: Int): Pair<Int, Int> {
        val mag = isqrt(stickX.toLong() * stickX + stickY.toLong() * stickY)
        if (mag == 0 || speed == 0) return 0 to 0
        val fx = Trig.cos(yaw)
        val fy = Trig.sin(yaw)
        val rx = -fy
        val ry = fx
        val worldX = (fx.toLong() * stickY + rx.toLong() * stickX) / Trig.SCALE.toLong()
        val worldY = (fy.toLong() * stickY + ry.toLong() * stickX) / Trig.SCALE.toLong()
        val sx = (worldX * speed / mag).toInt()
        val sy = (worldY * speed / mag).toInt()
        return sx to sy
    }

    private fun tryAxis(
        map: CompiledMap,
        x: IntArray,
        y: IntArray,
        feet: IntArray,
        dx: Int,
        dy: Int,
        openDoors: Set<Int>
    ) {
        val nx = x[0] + dx
        val ny = y[0] + dy
        val floor = floorIfLegal(map, nx, ny, feet[0], openDoors) ?: return
        x[0] = nx
        y[0] = ny
        feet[0] = floor
    }

    private fun floorIfLegal(map: CompiledMap, x: Int, y: Int, feet: Int, openDoors: Set<Int>): Int? {
        if (blocked(map, x, y, openDoors)) return null
        val index = map.cell(x, y) ?: return null
        val cell = map.cells[index]
        if (!cell.walkable) return null
        if (cell.door && !openDoors.contains(index)) return null
        if (abs(cell.floor - feet) > Tuning.stepHeight) return null
        return cell.floor
    }

    private fun circleHits(x: Int, y: Int, radius: Int, box: PropBox): Boolean {
        val nearestX = clampInt(x, box.minX, box.maxX)
        val nearestY = clampInt(y, box.minY, box.maxY)
        val dx = (x - nearestX).toLong()
        val dy = (y - nearestY).toLong()
        return dx * dx + dy * dy < radius.toLong() * radius
    }
}
