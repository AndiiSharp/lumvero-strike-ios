import Foundation
import LumveroCore

/// Spec 14.4. Pulls an in-progress look delta. It does not move the crosshair by itself.
enum LookAssist {
    static func pull(sim: MatchSim, look: Int32, tier: Int) -> Int32 {
        guard look != 0, sim.actors.indices.contains(0) else { return look }
        guard tier > 0, tier < Tuning.assistCones.count, tier < Tuning.assistPull.count else { return look }
        let gain = Tuning.assistPull[tier]
        let cone = Tuning.assistCones[tier]
        guard gain > 0, cone > 0 else { return look }
        guard let gap = nearestGap(sim, cone: cone) else { return look }
        return look + gap * Int32(gain) / 100
    }

    private static func nearestGap(_ sim: MatchSim, cone: Int32) -> Int32? {
        let me = sim.actors[0]
        var bestGap: Int32?
        var bestDistance = Tuning.assistRange + 1
        for index in sim.actors.indices where sim.hostile(0, index) {
            let other = sim.actors[index]
            let dx = Int64(other.x - me.x)
            let dy = Int64(other.y - me.y)
            let distance = isqrt(dx * dx + dy * dy)
            if distance == 0 || distance > Tuning.assistRange || distance >= bestDistance { continue }
            let aim = Trig.atan2(y: other.y - me.y, x: other.x - me.x)
            let gap = Angle(wrapping: me.yaw).delta(toward: Angle(wrapping: aim))
            if abs(gap) > cone { continue }
            bestDistance = distance
            bestGap = gap
        }
        return bestGap
    }
}
