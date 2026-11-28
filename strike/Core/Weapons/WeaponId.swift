import Foundation

/// Spec 6. Invented weapon identities. The trigger never switches on the name.
public enum WeaponId: String, Codable, Sendable, CaseIterable, Hashable, Equatable {
    case kante
    case zunder
    case raspel
    case taktelle
    case leiste
    case grat
    case saeule
    case lot
    case keil
    case wurfkern
    case blitzkapsel
    case nebelmarke

    public var displayKey: String { "weapon.\(rawValue)" }
}

public enum WeaponClass: String, Codable, Sendable, Equatable {
    case knife
    case pistol
    case smg
    case rifle
    case dmr
    case shotgun
    case frag
    case flash
    case smoke
}

public enum AttachmentId: String, Codable, Sendable, CaseIterable, Equatable {
    case daempfer
    case stuetze
    case glas
    case kasten
}

public enum CamoId: String, Codable, Sendable, CaseIterable, Equatable {
    case frost
    case ember
    case bone
    case hazard
}

public enum Team: String, Codable, Sendable, Equatable {
    case nordlicht
    case suedwall

    public var opponent: Team {
        self == .nordlicht ? .suedwall : .nordlicht
    }
}

public enum Mode: String, Codable, Sendable, Equatable {
    case gefecht
    case objekt
    case scharf
    case deathmatch
    case schwarm
}

public enum MapId: String, Codable, Sendable, CaseIterable, Hashable, Equatable {
    case langhof
    case ringgasse
    case turmwerk
    case kernhof
    case bruchhalle
    case firstgrat
}

/// Spec 19. Original horde creatures. They are not people and not a licensed monster.
public enum HordeKind: String, Codable, Sendable, Equatable, CaseIterable {
    case huscher
    case klopfer
    case waelzer
}

public enum Zone: String, Codable, Sendable, Equatable {
    case head
    case torso
    case limb
}

public enum Callout: String, Codable, Sendable, Equatable, CaseIterable {
    case contact
    case lost
    case reloading
    case planted
    case defusing
    case flashed
    case holding
}

public enum SurfaceKind: String, Codable, Sendable, Equatable {
    case stone
    case metal
    case wood
}
