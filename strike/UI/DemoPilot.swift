import Foundation
import LumveroCore

/// Scripted thumbs for the CI video and map shots. A person still drives when this is off.
enum DemoPilot {
    struct Point {
        var x: Int32
        var y: Int32
    }

    static func face(_ sim: inout MatchSim) {
        guard !sim.actors.isEmpty else { return }
        let me = sim.actors[0]
        let aim = focus(sim, me)
        sim.actors[0].yaw = Trig.atan2(y: aim.y - me.y, x: aim.x - me.x)
        sim.actors[0].pitch = -1600
    }

    static func steer(_ sim: MatchSim, stuck: Int) -> PlayerInput {
        var input = InputBlank.idle
        guard let me = sim.actors.first, me.alive else { return input }
        if sim.phase != .live && sim.phase != .intermission {
            input.lookYaw = 180
            return input
        }
        let aim = focus(sim, me)
        let desired = Trig.atan2(y: aim.y - me.y, x: aim.x - me.x)
        var gap = Angle(wrapping: me.yaw).delta(toward: Angle(wrapping: desired))
        if stuck > 25 { gap += 2500 }
        input.lookYaw = clampInt(gap, -900, 900)
        input.moveY = stuck > 25 ? 400 : 1000
        input.fire = sim.reticleHot(0)
        input.slot = 0
        return input
    }

    private static func focus(_ sim: MatchSim, _ me: Actor) -> Point {
        var best: Point?
        var bestDistance = Int64.max
        for index in sim.actors.indices where sim.hostile(0, index) {
            let other = sim.actors[index]
            let dx = Int64(other.x - me.x)
            let dy = Int64(other.y - me.y)
            let distance = dx * dx + dy * dy
            if distance < bestDistance {
                bestDistance = distance
                best = Point(x: other.x, y: other.y)
            }
        }
        if let best { return best }
        if sim.map.waypoints.indices.contains(sim.map.center) {
            let point = sim.map.waypoints[sim.map.center]
            return Point(x: point.x, y: point.y)
        }
        return Point(x: me.x + 2000, y: me.y)
    }
}
