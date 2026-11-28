import Foundation

/// Spec 13. Ranks, unlock gates, and the three preset slots.
public enum RankTable {
    public static let names = [
        "Anwaerter", "Laeufer", "Spaeher", "Schuetze", "Kanten",
        "Markeur", "Riegel", "Lotse", "First", "Nordmark"
    ]

    public static func index(xp: Int) -> Int {
        var found = 0
        for (offset, gate) in Tuning.rankXp.enumerated() where xp >= gate {
            found = offset
        }
        return found
    }

    public static func key(xp: Int) -> String {
        "rank.\(names[index(xp: xp)])"
    }
}

public enum UnlockTable {
    public static let primaryGates: [(WeaponId, Int)] = [
        (.leiste, 0),
        (.raspel, 200),
        (.taktelle, 600),
        (.keil, 800),
        (.grat, 1000),
        (.saeule, 1600),
        (.lot, 2400)
    ]

    public static func primaries(xp: Int) -> [WeaponId] {
        primaryGates.filter { xp >= $0.1 }.map(\.0)
    }

    public static func attachments(level: Int) -> [AttachmentId] {
        var list: [AttachmentId] = []
        if level >= 2 { list.append(.daempfer) }
        if level >= 4 { list.append(.stuetze) }
        if level >= 6 { list.append(.glas) }
        if level >= 6 { list.append(.kasten) }
        return list
    }

    public static func camos(level: Int) -> [CamoId] {
        var list: [CamoId] = [.bone]
        if level >= 3 { list.append(.frost) }
        if level >= 7 { list.append(.ember) }
        if level >= 7 { list.append(.hazard) }
        return list
    }

    public static func level(weaponXp: Int) -> Int {
        min(Tuning.weaponLevelCap, weaponXp / Tuning.weaponLevelXp)
    }
}
