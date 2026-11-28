import SwiftUI
import LumveroCore

enum Palette {
    static let ink = Color(red: 16.0 / 255.0, green: 17.0 / 255.0, blue: 20.0 / 255.0)
    static let bone = Color(red: 232.0 / 255.0, green: 228.0 / 255.0, blue: 218.0 / 255.0)
    static let hazard = Color(red: 226.0 / 255.0, green: 87.0 / 255.0, blue: 30.0 / 255.0)
    static let cold = Color(red: 76.0 / 255.0, green: 127.0 / 255.0, blue: 168.0 / 255.0)
}

func phrase(_ key: String) -> String {
    String(localized: String.LocalizationValue(key), bundle: .main)
}

enum AppScreen: Equatable {
    case home
    case match(Mode, MapId, Bool)
    case loadout
    case profile
    case settings
    case about
    case tutorial
}
