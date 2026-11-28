import Foundation

/// Spec 8. Nearest capsule or blocking box along the aim.
public struct HitResult: Sendable, Equatable {
    public var actor: Int?
    public var distance: Int32
    public var zone: Zone
    public var x: Int32
    public var y: Int32
    public var z: Int32
}

public enum Hitscan {
    // swiftlint:disable:next function_parameter_count
    public static func trace(
        map: CompiledMap,
        actors: [Actor],
        from index: Int,
        yaw: Int32,
        pitch: Int32,
        range: Int32,
        openDoors: Set<Int>,
        hostile: (Int) -> Bool
    ) -> HitResult? {
        let eye = actors[index].feet + (actors[index].crouch ? Tuning.crouchEye : Tuning.standEye)
        var x = actors[index].x
        var y = actors[index].y
        var z = eye
        let dx = Trig.cos(yaw) * Trig.cos(pitch) / Trig.scale
        let dy = Trig.sin(yaw) * Trig.cos(pitch) / Trig.scale
        let dz = Trig.sin(pitch)
        let step: Int32 = 100
        var traveled: Int32 = 0
        while traveled < range {
            traveled += step
            x += dx * step / Trig.scale
            y += dy * step / Trig.scale
            z += dz * step / Trig.scale
            if blockingProp(map: map, x: x, y: y, z: z, openDoors: openDoors) {
                return HitResult(actor: nil, distance: traveled, zone: .torso, x: x, y: y, z: z)
            }
            for other in actors.indices where hostile(other) {
                if capsule(actors[other], x: x, y: y, z: z) {
                    let height = actors[other].crouch ? Tuning.crouchHeight : Tuning.standHeight
                    let zone = DamageModel.zone(feet: actors[other].feet, height: height, impactZ: z)
                    return HitResult(actor: other, distance: traveled, zone: zone, x: x, y: y, z: z)
                }
            }
        }
        return nil
    }

    public static func coneHasTarget(
        map: CompiledMap,
        actors: [Actor],
        from index: Int,
        openDoors: Set<Int>,
        hostile: (Int) -> Bool
    ) -> Bool {
        let origin = actors[index]
        for other in actors.indices where hostile(other) {
            let dx = actors[other].x - origin.x
            let dy = actors[other].y - origin.y
            let dist = isqrt(Int64(dx) * Int64(dx) + Int64(dy) * Int64(dy))
            if dist > Tuning.coneRange || dist == 0 { continue }
            let aim = Trig.atan2(y: dy, x: dx)
            var gap = aim - origin.yaw
            if gap > Angle.turn / 2 { gap -= Angle.turn }
            if gap < -Angle.turn / 2 { gap += Angle.turn }
            if abs(gap) > Tuning.coneHalf { continue }
            if trace(
                map: map, actors: actors, from: index, yaw: aim, pitch: 0,
                range: dist + Tuning.radius, openDoors: openDoors, hostile: { $0 == other }
            )?.actor == other {
                return true
            }
        }
        return false
    }

    private static func blockingProp(
        map: CompiledMap, x: Int32, y: Int32, z: Int32, openDoors: Set<Int>
    ) -> Bool {
        for prop in map.props where prop.blocks {
            if prop.doorCell >= 0 && openDoors.contains(prop.doorCell) { continue }
            if x >= prop.minX && x <= prop.maxX && y >= prop.minY && y <= prop.maxY && z >= prop.minZ && z <= prop.maxZ {
                return true
            }
        }
        return false
    }

    private static func capsule(_ actor: Actor, x: Int32, y: Int32, z: Int32) -> Bool {
        let dx = Int64(x - actor.x)
        let dy = Int64(y - actor.y)
        if dx * dx + dy * dy > Int64(Tuning.radius) * Int64(Tuning.radius) { return false }
        let top = actor.feet + (actor.crouch ? Tuning.crouchHeight : Tuning.standHeight)
        return z >= actor.feet && z <= top
    }
}
