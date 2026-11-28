package digital.lumvero.strike.core.sim

import digital.lumvero.strike.core.gen.CompiledMap
import digital.lumvero.strike.core.math.Angle
import digital.lumvero.strike.core.math.Trig
import digital.lumvero.strike.core.math.isqrt
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.Zone
import kotlin.math.abs

/** Spec 8. Nearest capsule or blocking box along the aim. */
object Hitscan {
    fun trace(
        map: CompiledMap,
        actors: List<Actor>,
        from: Int,
        yaw: Int,
        pitch: Int,
        range: Int,
        openDoors: Set<Int>,
        hostile: (Int) -> Boolean
    ): HitResult? {
        val eye = actors[from].feet + if (actors[from].crouch) Tuning.crouchEye else Tuning.standEye
        var x = actors[from].x
        var y = actors[from].y
        var z = eye
        val dx = Trig.cos(yaw) * Trig.cos(pitch) / Trig.SCALE
        val dy = Trig.sin(yaw) * Trig.cos(pitch) / Trig.SCALE
        val dz = Trig.sin(pitch)
        val step = 100
        var traveled = 0
        while (traveled < range) {
            traveled += step
            x += dx * step / Trig.SCALE
            y += dy * step / Trig.SCALE
            z += dz * step / Trig.SCALE
            if (blockingProp(map, x, y, z, openDoors)) {
                return HitResult(null, traveled, Zone.TORSO, x, y, z)
            }
            for (other in actors.indices) {
                if (!hostile(other)) continue
                if (capsule(actors[other], x, y, z)) {
                    val height = if (actors[other].crouch) Tuning.crouchHeight else Tuning.standHeight
                    val zone = DamageModel.zone(actors[other].feet, height, z)
                    return HitResult(other, traveled, zone, x, y, z)
                }
            }
        }
        return null
    }

    fun coneHasTarget(
        map: CompiledMap,
        actors: List<Actor>,
        from: Int,
        openDoors: Set<Int>,
        hostile: (Int) -> Boolean
    ): Boolean {
        val origin = actors[from]
        for (other in actors.indices) {
            if (!hostile(other)) continue
            val dx = actors[other].x - origin.x
            val dy = actors[other].y - origin.y
            val dist = isqrt(dx.toLong() * dx + dy.toLong() * dy)
            if (dist > Tuning.coneRange || dist == 0) continue
            val aim = Trig.atan2(dy, dx)
            var gap = aim - origin.yaw
            if (gap > Angle.TURN / 2) gap -= Angle.TURN
            if (gap < -Angle.TURN / 2) gap += Angle.TURN
            if (abs(gap) > Tuning.coneHalf) continue
            val hit = trace(
                map, actors, from, aim, 0, dist + Tuning.radius, openDoors
            ) { it == other }
            if (hit?.actor == other) return true
        }
        return false
    }

    private fun blockingProp(map: CompiledMap, x: Int, y: Int, z: Int, openDoors: Set<Int>): Boolean {
        for (prop in map.props) {
            if (!prop.blocks) continue
            if (prop.doorCell >= 0 && openDoors.contains(prop.doorCell)) continue
            if (x >= prop.minX && x <= prop.maxX && y >= prop.minY && y <= prop.maxY && z >= prop.minZ && z <= prop.maxZ) {
                return true
            }
        }
        return false
    }

    private fun capsule(actor: Actor, x: Int, y: Int, z: Int): Boolean {
        val dx = (x - actor.x).toLong()
        val dy = (y - actor.y).toLong()
        if (dx * dx + dy * dy > Tuning.radius.toLong() * Tuning.radius) return false
        val top = actor.feet + if (actor.crouch) Tuning.crouchHeight else Tuning.standHeight
        return z >= actor.feet && z <= top
    }
}
