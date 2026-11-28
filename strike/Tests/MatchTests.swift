import XCTest
@testable import LumveroCore

final class MatchTests: XCTestCase {
    func testFreezeThenLive() {
        var sim = MatchSim(MatchConfig(mode: .gefecht, map: .langhof, seed: 3, human: true))
        let health = sim.actors[4].health
        let firing = PlayerInput(
            moveX: 0, moveY: 1000, lookYaw: 0, lookPitch: 0, fire: true,
            ads: false, crouch: false, reload: false, use: false, lean: 0, slot: 0
        )
        sim.step(firing)
        XCTAssertEqual(sim.phase, .freeze)
        XCTAssertEqual(sim.actors[4].health, health)
        for _ in 0..<Tuning.freezeTicks { sim.step(.idle) }
        XCTAssertEqual(sim.phase, .live)
    }

    func testBotStates() {
        let tier = DifficultyTable.tier(3)
        var rng = PCG32(seed: 1)
        var sense = Sense()
        XCTAssertEqual(BotBrain.decide(sense, tier: tier, rng: &rng).state, .patrol)
        sense.heard = true
        XCTAssertEqual(BotBrain.decide(sense, tier: tier, rng: &rng).state, .investigate)
        sense.heard = false
        sense.visibleEnemy = true
        sense.flankReady = false
        XCTAssertEqual(BotBrain.decide(sense, tier: tier, rng: &rng).state, .engage)
        sense.flankReady = true
        var flanked = false
        for _ in 0..<40 {
            var roll = PCG32(seed: UInt64(flanked ? 2 : 9))
            if BotBrain.decide(sense, tier: tier, rng: &roll).state == .flank { flanked = true }
        }
        XCTAssertTrue(flanked)
        sense.visibleEnemy = false
        sense.health = 20
        sense.recent = true
        XCTAssertEqual(BotBrain.decide(sense, tier: DifficultyTable.tier(3), rng: &rng).state, .retreat)
        sense.health = 100
        sense.recent = false
        sense.ammo = 0
        XCTAssertEqual(BotBrain.decide(sense, tier: tier, rng: &rng).state, .reload)
        sense.ammo = 30
        sense.attacker = true
        sense.atSite = true
        sense.enemyClose = false
        sense.bombDown = false
        XCTAssertEqual(BotBrain.decide(sense, tier: tier, rng: &rng).state, .plant)
    }

    func testTierErrorShrinks() {
        var low = PCG32(seed: 9)
        var high = PCG32(seed: 9)
        var lowSum = 0
        var highSum = 0
        for _ in 0..<80 {
            lowSum += abs(Int(BotBrain.aimError(tier: DifficultyTable.tier(1), rng: &low)))
            highSum += abs(Int(BotBrain.aimError(tier: DifficultyTable.tier(5), rng: &high)))
        }
        XCTAssertGreaterThan(lowSum, highSum)
    }

    func testBombPlantAndDefuse() {
        var sim = MatchSim(MatchConfig(mode: .objekt, map: .langhof, seed: 5, human: true))
        let site = sim.map.waypoints[sim.map.sites[0]]
        sim.actors[0].x = site.x
        sim.actors[0].y = site.y
        sim.actors[0].feet = site.z
        for _ in 0..<Tuning.plantTicks {
            sim.actors[0].using = true
            sim.tickBomb()
        }
        XCTAssertTrue(sim.bombPlanted)
        sim.actors[0].x = 0
        sim.actors[0].using = false
        let defender = sim.actors.firstIndex { $0.team == .suedwall } ?? 4
        sim.actors[defender].x = sim.bombX
        sim.actors[defender].y = sim.bombY
        sim.actors[defender].alive = true
        for _ in 0..<Tuning.defuseTicks {
            sim.actors[defender].using = true
            sim.tickBomb()
        }
        XCTAssertFalse(sim.bombPlanted)
    }

    func testDeathmatchIsPersonal() {
        var sim = MatchSim(MatchConfig(mode: .deathmatch, map: .kernhof, seed: 8, human: true))
        for _ in 0..<Tuning.freezeTicks { sim.step(.idle) }
        sim.actors[1].x = sim.actors[0].x + 900
        sim.actors[1].y = sim.actors[0].y
        sim.actors[1].feet = sim.actors[0].feet
        sim.actors[0].slot = 2
        sim.actors[0].yaw = 0
        let shot = PlayerInput(
            moveX: 0, moveY: 0, lookYaw: 0, lookPitch: 0, fire: true,
            ads: false, crouch: false, reload: false, use: false, lean: 0, slot: 2
        )
        sim.step(shot)
        XCTAssertGreaterThan(sim.actors[0].kills + (100 - sim.actors[1].health), 0)
    }

    func testHordePlanScalesAndSpawnsStable() {
        XCTAssertEqual(HordeTable.count(wave: 1), 4)
        XCTAssertEqual(HordeTable.count(wave: 3), 8)
        XCTAssertEqual(HordeTable.hpBps(wave: 2), 10800)
        XCTAssertEqual(HordeTable.kind(index: 4), .waelzer)
        XCTAssertEqual(HordeTable.kind(index: 2), .klopfer)
        XCTAssertEqual(HordeTable.kind(index: 0), .huscher)
        let map = MapCompile.build(MapLibrary.source(.ringgasse))
        var rngA = PCG32(seed: 11)
        var rngB = PCG32(seed: 11)
        let occupied = Set([map.waypoints[map.center].cell])
        let a = HordeSpawn.choose(
            map: map, defenderWaypoints: [map.center], occupied: occupied, count: 3, rng: &rngA
        )
        let b = HordeSpawn.choose(
            map: map, defenderWaypoints: [map.center], occupied: occupied, count: 3, rng: &rngB
        )
        XCTAssertEqual(a, b)
        XCTAssertFalse(a.contains(map.center))
        var simA = MatchSim(MatchConfig(mode: .schwarm, map: .ringgasse, seed: 11, human: false))
        var simB = MatchSim(MatchConfig(mode: .schwarm, map: .ringgasse, seed: 11, human: false))
        for _ in 0..<40 {
            simA.step(.idle)
            simB.step(.idle)
        }
        XCTAssertEqual(simA.trace, simB.trace)
        XCTAssertGreaterThan(simA.actors.filter { $0.horde != nil }.count, 0)
    }

    func testSaveMigration() throws {
        let versionOne = ProfileSnapshot.fresh(seed: 99)
        let data = try JSONEncoder().encode(versionOne)
        let back = try SaveMigration.migrate(data, injectedSeed: 1)
        XCTAssertEqual(back, versionOne)
        let old = Data(#"{"schemaVersion":0,"xp":12}"#.utf8)
        let migrated = try SaveMigration.migrate(old, injectedSeed: 5)
        XCTAssertEqual(migrated.schemaVersion, 1)
        XCTAssertEqual(migrated.xp, 12)
        XCTAssertEqual(migrated.seed, 5)
        let future = Data(#"{"schemaVersion":9}"#.utf8)
        XCTAssertThrowsError(try SaveMigration.migrate(future, injectedSeed: 1))
    }

    func testTutorialSkip() {
        var tutorial = TutorialState()
        tutorial.note(yawDelta: Tuning.lookGate, onPad: true, hit: true, lean: 0)
        tutorial.note(yawDelta: 0, onPad: false, hit: true, lean: 0)
        tutorial.note(yawDelta: 0, onPad: false, hit: true, lean: Tuning.peekLean)
        XCTAssertTrue(tutorial.done)
        var skipped = TutorialState()
        skipped.skipped = true
        XCTAssertTrue(skipped.done)
    }

    func testGoldenTrace() {
        func run() -> UInt64 {
            var sim = MatchSim(MatchConfig(mode: .gefecht, map: .langhof, tier: 3, seed: Tuning.goldenSeed, human: false))
            for _ in 0..<Tuning.goldenTicks { sim.step(.idle) }
            return sim.trace
        }
        let first = run()
        XCTAssertEqual(first, run())
        XCTAssertEqual(first, Golden.trace, String(first, radix: 16))
    }
}

enum Golden {
    static let trace: UInt64 = 2_138_762_608_738_136_477
}

extension PlayerInput {
    static let idle = PlayerInput(
        moveX: 0, moveY: 0, lookYaw: 0, lookPitch: 0, fire: false, ads: false,
        crouch: false, reload: false, use: false, lean: 0, slot: 0
    )
}
