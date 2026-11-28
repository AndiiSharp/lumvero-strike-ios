import Foundation

/// Spec 11. Seven states. The sim applies the decision; this function only chooses.
public enum BotState: String, Sendable, Equatable, CaseIterable {
    case patrol
    case investigate
    case engage
    case flank
    case retreat
    case reload
    case plant
}

public struct Sense: Sendable, Equatable {
    public var visibleEnemy: Bool
    public var heard: Bool
    public var health: Int
    public var ammo: Int
    public var mag: Int
    public var recent: Bool
    public var atSite: Bool
    public var bombDown: Bool
    public var attacker: Bool
    public var enemyClose: Bool
    public var corner: Bool
    public var flankReady: Bool
    public var goalX: Int32
    public var goalY: Int32
    public var enemyX: Int32
    public var enemyY: Int32
    public var enemyZ: Int32
    public var enemyDist: Int32
    public var nextX: Int32
    public var nextY: Int32
    public var flankX: Int32
    public var flankY: Int32
    public var homeX: Int32
    public var homeY: Int32

    public init() {
        visibleEnemy = false
        heard = false
        health = Tuning.healthStart
        ammo = 30
        mag = 30
        recent = false
        atSite = false
        bombDown = false
        attacker = false
        enemyClose = false
        corner = false
        flankReady = false
        goalX = 0
        goalY = 0
        enemyX = 0
        enemyY = 0
        enemyZ = 0
        enemyDist = 0
        nextX = 0
        nextY = 0
        flankX = 0
        flankY = 0
        homeX = 0
        homeY = 0
    }
}

public struct Decision: Sendable, Equatable {
    public var state: BotState
    public var aimX: Int32
    public var aimY: Int32
    public var aimZ: Int32
    public var move: Bool
    public var fire: Bool
    public var ads: Bool
    public var reload: Bool
    public var use: Bool
}

public enum BotBrain {
    public static func decide(_ sense: Sense, tier: Tier, rng: inout PCG32) -> Decision {
        if sense.health <= Tuning.retreatHealth && tier.level >= 2 && sense.recent {
            return aim(.retreat, sense.homeX, sense.homeY, Tuning.standEye, move: true)
        }
        if sense.ammo <= 0 || (sense.ammo * Tuning.magQuarter < sense.mag && !sense.visibleEnemy) {
            return aim(.reload, sense.goalX, sense.goalY, Tuning.standEye, move: false, reload: true)
        }
        if sense.attacker && sense.atSite && !sense.bombDown && !sense.enemyClose {
            return aim(.plant, sense.goalX, sense.goalY, Tuning.standEye, move: false, use: true)
        }
        if !sense.attacker && sense.bombDown && sense.atSite {
            return aim(.plant, sense.goalX, sense.goalY, Tuning.standEye, move: false, use: true)
        }
        if sense.visibleEnemy {
            let roll = rng.below(100)
            if roll < tier.flank && sense.flankReady {
                return aim(.flank, sense.flankX, sense.flankY, sense.enemyZ, move: true, fire: false)
            }
            let ads = sense.enemyDist > Tuning.adsDistance
            return aim(.engage, sense.enemyX, sense.enemyY, sense.enemyZ, move: true, fire: true, ads: ads)
        }
        if sense.heard {
            return aim(.investigate, sense.goalX, sense.goalY, Tuning.standEye, move: true)
        }
        if tier.preaim && sense.corner {
            return aim(.patrol, sense.nextX, sense.nextY, Tuning.standEye, move: true)
        }
        return aim(.patrol, sense.goalX, sense.goalY, Tuning.standEye, move: true)
    }

    public static func aimError(tier: Tier, rng: inout PCG32) -> Int32 {
        if tier.error <= 0 { return 0 }
        let span = Int(tier.error)
        return Int32(rng.below(span * 2) - span)
    }

    private static func aim(
        _ state: BotState, _ x: Int32, _ y: Int32, _ z: Int32,
        move: Bool, fire: Bool = false, ads: Bool = false, reload: Bool = false, use: Bool = false
    ) -> Decision {
        Decision(state: state, aimX: x, aimY: y, aimZ: z, move: move, fire: fire, ads: ads, reload: reload, use: use)
    }
}
