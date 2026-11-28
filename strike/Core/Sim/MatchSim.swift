import Foundation

/// Spec 2. Fixed 60 Hz match. Rendering never calls this from a draw frame.
public struct MatchSim: Sendable {
    public var config: MatchConfig
    public var map: CompiledMap
    public var actors: [Actor]
    public var phase: Phase
    public var phaseTick: Int
    public var tick: Int
    public var round: Int
    public var scoreNord: Int
    public var scoreSud: Int
    public var roundNord: Int
    public var roundSud: Int
    public var rng: PCG32
    public var openDoors: Set<Int>
    public var doorLeft: [Int: Int]
    public var bombPlanted: Bool
    public var bombFuse: Int
    public var bombX: Int32
    public var bombY: Int32
    public var attackersNord: Bool
    public var noises: [Noise]
    public var nextNoises: [Noise]
    public var events: [SimEvent]
    public var grenades: [Flying]
    public var wave: Int
    public var queue: [HordeKind]
    public var barricades: [Barricade]
    public var defendersWin: Bool
    public var hordeWin: Bool
    public var ended: Bool
    public var trace: UInt64
    public var tutorial: TutorialState

    public init(_ config: MatchConfig) {
        self.config = config
        map = MapCompile.build(MapLibrary.source(config.map))
        actors = []
        phase = config.mode == .schwarm ? .live : .freeze
        phaseTick = 0
        tick = 0
        round = 0
        scoreNord = 0
        scoreSud = 0
        roundNord = 0
        roundSud = 0
        rng = PCG32(seed: config.seed, sequence: UInt64(config.map.rawValue.count) + 1)
        openDoors = []
        doorLeft = [:]
        bombPlanted = false
        bombFuse = 0
        bombX = 0
        bombY = 0
        attackersNord = true
        noises = []
        nextNoises = []
        events = []
        grenades = []
        wave = config.mode == .schwarm ? 1 : 0
        queue = []
        barricades = []
        defendersWin = false
        hordeWin = false
        ended = false
        trace = 14_695_981_039_346_656_037
        tutorial = TutorialState()
        spawnRoster()
        if config.mode == .schwarm {
            queue = HordeTable.kinds(wave: 1)
            barricades = connectorBarricades()
            pumpHorde()
        }
    }

    public mutating func step(_ input: PlayerInput) {
        events.removeAll(keepingCapacity: true)
        sustainChannels()
        for index in actors.indices { actors[index].hurt = false }
        noises = nextNoises
        nextNoises.removeAll(keepingCapacity: true)
        ageTimers()
        if config.mode == .schwarm && phase == .live { pumpHorde() }
        let fighting = phase == .live
        for index in actors.indices {
            guard actors[index].alive else { continue }
            if actors[index].dummy { continue }
            if actors[index].horde != nil {
                if fighting { stepHorde(index) }
            } else if actors[index].human {
                applyHuman(index, input, fighting: fighting)
            } else if fighting {
                applyBot(index)
            }
        }
        if fighting {
            flyGrenades()
            resolveObjective()
        }
        closePhase()
        mixTrace()
    }

    public mutating func selectPrimary(_ id: WeaponId) -> Bool {
        guard phase == .intermission else { return false }
        guard UnlockTable.primaries(xp: config.xp).contains(id) else { return false }
        config.primary = id
        for index in actors.indices where actors[index].horde == nil && !actors[index].dummy {
            actors[index].weapons[0] = id
            let stats = WeaponTable.stats(id)
            actors[index].mag[0] = max(stats.mag, 1)
            actors[index].reserve[0] = stats.reserve
        }
        return true
    }

    public func reticleHot(_ index: Int) -> Bool {
        guard actors.indices.contains(index) else { return false }
        return Hitscan.coneHasTarget(
            map: map, actors: actors, from: index, openDoors: openDoors,
            hostile: { hostile(index, $0) }
        )
    }

    mutating func closePhase() {
        phaseTick += 1
        tick += 1
        switch phase {
        case .freeze where phaseTick >= Tuning.freezeTicks:
            phase = .live
            phaseTick = 0
        case .live where phaseTick >= Tuning.liveTicks && config.mode != .schwarm:
            finishRound(winner: roundWinner())
        case .resolve where phaseTick >= Tuning.resolveTicks:
            advanceRound()
        case .intermission where phaseTick >= Tuning.intermissionTicks:
            beginWave(wave + 1)
        default:
            break
        }
    }

    mutating func finishRound(winner: Team?) {
        phase = .resolve
        phaseTick = 0
        events.append(.roundWon(winner))
        if winner == .nordlicht { scoreNord += 1 }
        if winner == .suedwall { scoreSud += 1 }
        if scoreNord >= Tuning.roundsToWin || scoreSud >= Tuning.roundsToWin || round + 1 >= Tuning.maxRounds {
            ended = true
        }
    }

    func roundWinner() -> Team? {
        if config.mode == .deathmatch { return nil }
        if roundNord > roundSud { return .nordlicht }
        if roundSud > roundNord { return .suedwall }
        return nil
    }

    mutating func advanceRound() {
        guard !ended else { return }
        round += 1
        attackersNord.toggle()
        roundNord = 0
        roundSud = 0
        bombPlanted = false
        bombFuse = 0
        phase = .freeze
        phaseTick = 0
        for index in actors.indices where actors[index].horde == nil {
            revive(index)
        }
    }

    mutating func mixTrace() {
        func mix(_ value: Int32) {
            trace ^= UInt64(UInt32(bitPattern: value))
            trace &*= 1_099_511_628_211
        }
        mix(Int32(tick))
        mix(Int32(phaseTick))
        mix(phase == .live ? 1 : 0)
        mix(Int32(scoreNord))
        mix(Int32(roundNord))
        for actor in actors {
            mix(actor.x)
            mix(actor.y)
            mix(actor.feet)
            mix(actor.yaw)
            mix(Int32(actor.health))
            mix(actor.alive ? 1 : 0)
        }
    }
}
