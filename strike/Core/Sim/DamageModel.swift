import Foundation

/// Spec 3. Zone multipliers and front-only armor.
public enum DamageModel {
    public static func zone(feet: Int32, height: Int32, impactZ: Int32) -> Zone {
        let rel = impactZ - feet
        let headLine = height * Int32(100 - Tuning.headTopPercent) / 100
        let limbLine = height * Int32(100 - Tuning.headTopPercent - Tuning.torsoPercent) / 100
        if rel >= headLine { return .head }
        if rel >= limbLine { return .torso }
        return .limb
    }

    public static func dealt(raw: Int, zone: Zone, front: Bool, armor: inout Int) -> Int {
        let mult: Int
        switch zone {
        case .head: mult = Tuning.headBps
        case .torso: mult = Tuning.torsoBps
        case .limb: mult = Tuning.limbBps
        }
        var amount = raw * mult / 10000
        if raw > 0 && amount < 1 { amount = 1 }
        if zone != .head && front && armor > 0 {
            let want = amount * Tuning.armorAbsorbBps / 10000
            let used = min(armor, want)
            armor -= used
            amount -= used
        }
        return max(0, amount)
    }

    public static func falloff(_ damage: Int, distance: Int32, weapon: WeaponStats) -> Int {
        if weapon.fallEnd <= weapon.fallStart { return damage }
        if distance <= weapon.fallStart { return damage }
        if distance >= weapon.fallEnd { return damage * weapon.fallMinBps / 10000 }
        let span = Int(weapon.fallEnd - weapon.fallStart)
        let along = Int(distance - weapon.fallStart)
        let drop = 10000 - weapon.fallMinBps
        let bps = 10000 - drop * along / span
        return damage * bps / 10000
    }

    public static func front(yaw: Int32, shotX: Int32, shotY: Int32) -> Bool {
        let facingX = Trig.cos(yaw)
        let facingY = Trig.sin(yaw)
        let dot = Int64(facingX) * Int64(shotX) + Int64(facingY) * Int64(shotY)
        return dot < 0
    }
}
