import SwiftUI
import LumveroCore

enum Palette {
    static let ink = Color(red: 16 / 255, green: 17 / 255, blue: 20 / 255)
    static let bone = Color(red: 232 / 255, green: 228 / 255, blue: 218 / 255)
    static let hazard = Color(red: 226 / 255, green: 87 / 255, blue: 30 / 255)
    static let cold = Color(red: 76 / 255, green: 127 / 255, blue: 168 / 255)
}

func phrase(_ key: String) -> String {
    String(localized: String.LocalizationValue(key))
}

enum AppScreen: Equatable {
    case home
    case match(Mode, MapId)
    case loadout
    case profile
    case settings
    case about
    case tutorial
}
