import Foundation

/// Spec 13. XP in, rank and unlocks out. No currency.
public enum Progress {
    public static func awardKill() -> Int { Tuning.killXp }
    public static func awardWin() -> Int { Tuning.winXp }
    public static func awardPlant() -> Int { Tuning.plantXp }
    public static func awardDefuse() -> Int { Tuning.defuseXp }

    public static func weaponXp(damage: Int) -> Int {
        damage / Tuning.weaponXpDiv
    }
}
