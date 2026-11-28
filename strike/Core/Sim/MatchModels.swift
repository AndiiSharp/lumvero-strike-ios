import Foundation

/// Spec 1 and 2. Match state shared by the tick.
public struct PlayerInput: Sendable, Equatable {
    public var moveX: Int32
    public var moveY: Int32
    public var lookYaw: Int32
    public var lookPitch: Int32
    public var fire: Bool
    public var ads: Bool
    public var crouch: Bool
    public var reload: Bool
    public var use: Bool
    public var lean: Int32
    public var slot: Int

    public init(
        moveX: Int32, moveY: Int32, lookYaw: Int32, lookPitch: Int32,
        fire: Bool, ads: Bool, crouch: Bool, reload: Bool, use: Bool, lean: Int32, slot: Int
    ) {
        self.moveX = moveX
        self.moveY = moveY
        self.lookYaw = lookYaw
        self.lookPitch = lookPitch
        self.fire = fire
        self.ads = ads
        self.crouch = crouch
        self.reload = reload
        self.use = use
        self.lean = lean
        self.slot = slot
    }
}

public enum Phase: String, Sendable, Equatable {
    case freeze
    case live
    case resolve
    case intermission
}

public enum SimEvent: Sendable, Equatable {
    case hit(Int, Int, Int, Bool)
    case killed(Int, Int)
    case fired(Int)
    case reloadDone(Int)
    case threw(Int)
    case roundWon(Team?)
    case callout(Int, Callout)
    case waveCleared(Int)
    case hordeWon
}

public struct Noise: Sendable, Equatable {
    public var x: Int32
    public var y: Int32
    public var radius: Int32
}

public struct Actor: Sendable {
    public var team: Team
    public var human: Bool
    public var dummy: Bool
    public var horde: HordeKind?
    public var alive: Bool
    public var x: Int32
    public var y: Int32
    public var feet: Int32
    public var yaw: Int32
    public var pitch: Int32
    public var velX: Int32
    public var velY: Int32
    public var lean: Int32
    public var crouch: Bool
    public var health: Int
    public var armor: Int
    public var slot: Int
    public var mag: [Int]
    public var reserve: [Int]
    public var cooldown: Int
    public var reload: Int
    public var ads: Int
    public var recoil: Recoil
    public var bandage: Int
    public var bandageUsed: Bool
    public var flash: Int
    public var respawn: Int
    public var plant: Int
    public var reaction: Int
    public var burst: Int
    public var pause: Int
    public var memory: Int
    public var lastX: Int32
    public var lastY: Int32
    public var kills: Int
    public var path: [Int]
    public var pathAge: Int
    public var hurt: Bool
    public var using: Bool
    public var weapons: [WeaponId]
}

public struct Flying: Sendable {
    public var x: Int32
    public var y: Int32
    public var z: Int32
    public var vx: Int32
    public var vy: Int32
    public var vz: Int32
    public var fuse: Int
    public var kind: WeaponClass
    public var owner: Int
    public var grav: Int32
}

public struct MatchConfig: Sendable, Equatable {
    public var mode: Mode
    public var map: MapId
    public var tier: Int
    public var seed: UInt64
    public var human: Bool
    public var xp: Int
    public var primary: WeaponId

    public init(
        mode: Mode, map: MapId, tier: Int = 2, seed: UInt64 = 1,
        human: Bool = true, xp: Int = 0, primary: WeaponId = .leiste
    ) {
        self.mode = mode
        self.map = map
        self.tier = tier
        self.seed = seed
        self.human = human
        self.xp = xp
        self.primary = primary
    }
}

public struct TutorialState: Sendable, Equatable {
    public var yawTravel: Int32 = 0
    public var moved = false
    public var hits = 0
    public var peeked = false
    public var skipped = false

    public var done: Bool {
        skipped || (yawTravel >= Tuning.lookGate && moved && hits >= Tuning.tutorialHits && peeked)
    }

    public mutating func note(yawDelta: Int32, onPad: Bool, hit: Bool, lean: Int32) {
        yawTravel += abs(yawDelta)
        if onPad { moved = true }
        if hit { hits += 1 }
        if hit && abs(lean) >= Tuning.peekLean { peeked = true }
    }
}
