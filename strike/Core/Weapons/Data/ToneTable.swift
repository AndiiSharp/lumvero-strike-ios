import Foundation

/// Spec 16. Filter recipes. The audio engine reads these and owns no samples.
public struct ToneRecipe: Sendable, Equatable {
    public var key: String
    public var milliseconds: Int
    public var cutoff: Int
    public var decay: Int
    public var noise: Int
    public var tone: Int
}

public enum ToneTable {
    public static let all: [ToneRecipe] = [
        ToneRecipe(key: "knife", milliseconds: 90, cutoff: 1800, decay: 40, noise: 30, tone: 220),
        ToneRecipe(key: "pistol", milliseconds: 140, cutoff: 2400, decay: 70, noise: 80, tone: 180),
        ToneRecipe(key: "smg", milliseconds: 80, cutoff: 3200, decay: 35, noise: 90, tone: 140),
        ToneRecipe(key: "rifle", milliseconds: 120, cutoff: 2100, decay: 55, noise: 75, tone: 110),
        ToneRecipe(key: "dmr", milliseconds: 200, cutoff: 1400, decay: 90, noise: 60, tone: 90),
        ToneRecipe(key: "shotgun", milliseconds: 220, cutoff: 900, decay: 80, noise: 100, tone: 70),
        ToneRecipe(key: "frag", milliseconds: 400, cutoff: 400, decay: 120, noise: 100, tone: 50),
        ToneRecipe(key: "flash", milliseconds: 160, cutoff: 5000, decay: 30, noise: 40, tone: 880),
        ToneRecipe(key: "smoke", milliseconds: 260, cutoff: 700, decay: 100, noise: 50, tone: 60),
        ToneRecipe(key: "stone", milliseconds: 70, cutoff: 1500, decay: 40, noise: 70, tone: 200),
        ToneRecipe(key: "metal", milliseconds: 90, cutoff: 4000, decay: 50, noise: 40, tone: 640),
        ToneRecipe(key: "wood", milliseconds: 80, cutoff: 1100, decay: 45, noise: 55, tone: 300),
        ToneRecipe(key: "round", milliseconds: 500, cutoff: 600, decay: 140, noise: 20, tone: 440)
    ]

    public static func recipe(_ key: String) -> ToneRecipe {
        all.first { $0.key == key } ?? all[0]
    }

    public static func weapon(_ klass: WeaponClass) -> ToneRecipe {
        recipe(klass.rawValue == "rifle" ? "rifle" : klass.rawValue)
    }
}
