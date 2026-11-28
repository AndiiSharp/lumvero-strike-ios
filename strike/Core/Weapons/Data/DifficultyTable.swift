import Foundation

/// Spec 11.4. Five tiers. Tier 1 is a gallery. Tier 5 pre-aims.
public struct Tier: Sendable, Equatable {
    public var level: Int
    public var reaction: Int
    public var error: Int32
    public var hearing: Int32
    public var flank: Int
    public var burst: Int

    public var preaim: Bool { level >= 4 }
}

public enum DifficultyTable {
    public static let all: [Tier] = [
        Tier(level: 1, reaction: 28, error: 1800, hearing: 6000, flank: 5, burst: 12),
        Tier(level: 2, reaction: 20, error: 1100, hearing: 10000, flank: 15, burst: 8),
        Tier(level: 3, reaction: 14, error: 640, hearing: 14000, flank: 30, burst: 6),
        Tier(level: 4, reaction: 9, error: 320, hearing: 18000, flank: 45, burst: 4),
        Tier(level: 5, reaction: 5, error: 120, hearing: 24000, flank: 65, burst: 3)
    ]

    public static func tier(_ level: Int) -> Tier {
        let index = min(max(level, 1), 5) - 1
        return all[index]
    }
}
