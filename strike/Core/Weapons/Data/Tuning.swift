import Foundation

/// Spec 1–9. Every shared integer. Weapon rows live in WeaponTable.
public enum Tuning {
    public static let tickHz: Int32 = 60
    public static let freezeTicks = 240
    public static let liveTicks = 5400
    public static let resolveTicks = 180
    public static let roundsToWin = 5
    public static let maxRounds = 9
    public static let tdmEarlyKills = 8
    public static let respawnTicks = 120
    public static let plantTicks = 180
    public static let defuseTicks = 300
    public static let fuseTicks = 2100
    public static let siteRadius: Int32 = 1400
    public static let healthStart = 100
    public static let armorStart = 40
    public static let armorCap = 50
    public static let headBps = 24000
    public static let torsoBps = 10000
    public static let limbBps = 7500
    public static let headTopPercent = 22
    public static let torsoPercent = 48
    public static let armorAbsorbBps = 4000
    public static let bandageHeal = 40
    public static let bandageTicks = 48
    public static let retreatHealth = 35
    public static let radius: Int32 = 320
    public static let standHeight: Int32 = 1720
    public static let standEye: Int32 = 1560
    public static let crouchHeight: Int32 = 1100
    public static let crouchEye: Int32 = 980
    public static let walkPerTick: Int32 = 70
    public static let sprintPerTick: Int32 = 93
    public static let crouchPerTick: Int32 = 40
    public static let accelNum: Int32 = 40
    public static let accelDen: Int32 = 100
    public static let bleedNum: Int32 = 55
    public static let bleedDen: Int32 = 100
    public static let sprintStick: Int32 = 700
    public static let stickFull: Int32 = 1000
    public static let leanMaxMmPerSec: Int32 = 200
    public static let leanMaxMm: Int32 = 280
    public static let leanBlendTicks: Int32 = 6
    public static let stepHeight: Int32 = 450
    public static let pitchLimit: Int32 = 15481
    public static let cell: Int32 = 2000
    public static let ceiling: Int32 = 3200
    public static let crateHeight: Int32 = 1400
    public static let lowHeight: Int32 = 1000
    public static let catwalk: Int32 = 2400
    public static let rampStep: Int32 = 400
    public static let floorSlab: Int32 = 200
    public static let sightCap: Int32 = 28000
    public static let travelCap: Int32 = 50400
    public static let doorTicks = 480
    public static let recoilIdle = 21
    public static let coneHalf: Int32 = 1092
    public static let coneRange: Int32 = 40000
    public static let gravity: Int32 = 11000
    public static let throwMmPerSec: Int32 = 14000
    public static let throwUp: Int32 = 4000
    public static let fovDefault = 78
    public static let fovMin = 68
    public static let fovMax = 100
    public static let swayHundredths = 120
    public static let visionHalf: Int32 = 10010
    public static let botTurn: Int32 = 900
    public static let arrive: Int32 = 700
    public static let burstPauseFactor = 3
    public static let assistRange: Int32 = 25000
    public static let assistCones: [Int32] = [0, 546, 910, 1274]
    public static let assistPull: [Int32] = [0, 8, 14, 20]
    public static let killXp = 120
    public static let winXp = 300
    public static let plantXp = 150
    public static let defuseXp = 180
    public static let weaponXpDiv = 10
    public static let weaponLevelXp = 200
    public static let weaponLevelCap = 8
    public static let rankXp = [0, 400, 1000, 2000, 3500, 5500, 8000, 11000, 15000, 20000]
    public static let pilasterDepth: Int32 = 420
    public static let pilasterWidth: Int32 = 700
    public static let dirScale: Int32 = 1000
    public static let goldenTicks = 360
    public static let goldenSeed: UInt64 = 42
    public static let hordeBase = 4
    public static let hordePerWave = 2
    public static let hordeHpStep = 800
    public static let hordeCap = 8
    public static let hordeMelee = 18
    public static let hordeReach: Int32 = 900
    public static let huscherHp = 30
    public static let klopferHp = 60
    public static let waelzerHp = 140
    public static let huscherSpeed: Int32 = 78
    public static let klopferSpeed: Int32 = 52
    public static let waelzerSpeed: Int32 = 34
    public static let barricadeHp = 90
    public static let barricadeRepair = 18
    public static let intermissionTicks = 180
    public static let schwarmWaves = 5
    public static let dmActors = 8
    public static let closeEnemy: Int32 = 6000
    public static let adsDistance: Int32 = 8000
    public static let magQuarter = 4
    public static let peekLean: Int32 = 500
    public static let lookGate: Int32 = 16384
    public static let tutorialHits = 3
    public static let fragSlots = 1
    public static let smokeLife = 720
    public static let flashMax = 150
    public static let knifeRange: Int32 = 1700

    public static func mmPerTick(_ mmPerSec: Int32) -> Int32 {
        mmPerSec / tickHz
    }

    public static var leanSpeedTick: Int32 {
        max(1, leanMaxMmPerSec / tickHz)
    }
}
