import Foundation

/// Spec 17. Versioned profile JSON. SwiftData stores the blob; Core migrates it.
public struct SettingsSnapshot: Codable, Equatable, Sendable {
    public var curve: String
    public var fov: Int
    public var gyro: Bool
    public var aimAssist: Int
    public var haptics: Bool
    public var palette: String
    public var reducedMotion: Bool
    public var subtitles: Bool
    public var leftHand: Bool

    public static let standard = SettingsSnapshot(
        curve: "mild", fov: Tuning.fovDefault, gyro: false, aimAssist: 0,
        haptics: true, palette: PaletteId.standard.rawValue, reducedMotion: false,
        subtitles: true, leftHand: false
    )
}

public struct LoadoutPreset: Codable, Equatable, Sendable {
    public var primary: String
    public var camo: String
    public var left: String
    public var right: String

    public static let standard = LoadoutPreset(
        primary: WeaponId.leiste.rawValue, camo: CamoId.bone.rawValue,
        left: AttachmentId.daempfer.rawValue, right: AttachmentId.stuetze.rawValue
    )
}

public struct ProfileSnapshot: Codable, Equatable, Sendable {
    public var schemaVersion: Int
    public var seed: UInt64
    public var xp: Int
    public var kills: Int
    public var deaths: Int
    public var plants: Int
    public var defuses: Int
    public var wins: Int
    public var weaponXp: [String: Int]
    public var presets: [LoadoutPreset]
    public var settings: SettingsSnapshot
    public var tutorialDone: Bool

    public static func fresh(seed: UInt64) -> ProfileSnapshot {
        ProfileSnapshot(
            schemaVersion: SaveMigration.current, seed: seed, xp: 0, kills: 0, deaths: 0,
            plants: 0, defuses: 0, wins: 0, weaponXp: [:],
            presets: [.standard, .standard, .standard], settings: .standard, tutorialDone: false
        )
    }
}

public enum SaveError: Error, Equatable {
    case unknownVersion(Int)
    case corrupt
}

public enum SaveMigration {
    public static let current = 1

    public static func migrate(_ data: Data, injectedSeed: UInt64) throws -> ProfileSnapshot {
        let raw = try JSONSerialization.jsonObject(with: data)
        guard let object = raw as? [String: Any] else { throw SaveError.corrupt }
        let version = object["schemaVersion"] as? Int ?? 0
        if version > current { throw SaveError.unknownVersion(version) }
        if version == current {
            return try JSONDecoder().decode(ProfileSnapshot.self, from: data)
        }
        var fresh = ProfileSnapshot.fresh(seed: injectedSeed)
        if let xp = object["xp"] as? Int { fresh.xp = xp }
        if let seed = object["seed"] as? UInt64 { fresh.seed = seed }
        if let seed = object["seed"] as? Int { fresh.seed = UInt64(seed) }
        fresh.schemaVersion = current
        return fresh
    }
}
