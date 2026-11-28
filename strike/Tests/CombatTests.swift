import XCTest
@testable import LumveroCore

final class CombatTests: XCTestCase {
    func testZonesAndArmor() {
        let height = Tuning.standHeight
        XCTAssertEqual(DamageModel.zone(feet: 0, height: height, impactZ: height - 10), .head)
        XCTAssertEqual(DamageModel.zone(feet: 0, height: height, impactZ: height / 2), .torso)
        XCTAssertEqual(DamageModel.zone(feet: 0, height: height, impactZ: 40), .limb)
        var armor = 40
        let head = DamageModel.dealt(raw: 41, zone: .head, front: true, armor: &armor)
        XCTAssertEqual(head, 41 * Tuning.headBps / 10000)
        XCTAssertEqual(armor, 40)
        var frontArmor = 40
        let torso = DamageModel.dealt(raw: 20, zone: .torso, front: true, armor: &frontArmor)
        XCTAssertLessThan(torso, 20)
        XCTAssertLessThan(frontArmor, 40)
        var back = 40
        let open = DamageModel.dealt(raw: 20, zone: .torso, front: false, armor: &back)
        XCTAssertEqual(open, 20)
        XCTAssertEqual(back, 40)
    }

    func testRecoilAlternatesAndResets() {
        var recoil = Recoil()
        let stats = WeaponTable.stats(.leiste)
        recoil.fired(stats)
        let first = recoil.yaw
        recoil.fired(stats)
        XCTAssertGreaterThan(first, 0)
        XCTAssertLessThan(recoil.yaw, first)
        for _ in 0..<Tuning.recoilIdle { recoil.recover(stats) }
        XCTAssertEqual(recoil.index, 0)
    }

    func testWeaponsAreTwelve() {
        XCTAssertEqual(WeaponTable.all.count, 12)
        XCTAssertEqual(Set(WeaponTable.all.map(\.id)).count, 12)
        let classes = Set(WeaponTable.all.map(\.klass))
        XCTAssertTrue(classes.contains(.smg))
        XCTAssertTrue(classes.contains(.rifle))
        XCTAssertTrue(classes.contains(.dmr))
        XCTAssertTrue(classes.contains(.shotgun))
        for stats in WeaponTable.all {
            let other = WeaponTable.all.filter { $0.id != stats.id }
            let distinct = other.contains { peer in
                peer.interval != stats.interval || peer.recoilV != stats.recoilV
                    || peer.recoilL != stats.recoilL || peer.adsTicks != stats.adsTicks
            }
            XCTAssertTrue(distinct)
        }
    }

    func testNamesAreOriginal() {
        let banned = ["counter", "strike", "dust", "mirage", "nuke", "ak47", "glock", "awp", "deagle", "cod"]
        let names = WeaponId.allCases.map(\.rawValue) + MapId.allCases.map(\.rawValue) + RankTable.names
        for name in names {
            for token in banned {
                XCTAssertFalse(name.lowercased().contains(token), name)
            }
        }
    }
}
