import Foundation

/// Spec 14.6 and 15. Hex strings are original team tints, not national colors.
public struct RGB: Sendable, Equatable {
    public var r: Int
    public var g: Int
    public var b: Int
    public init(_ r: Int, _ g: Int, _ b: Int) {
        self.r = r
        self.g = g
        self.b = b
    }
}

public enum PaletteId: String, Codable, Sendable, CaseIterable {
    case standard
    case deuteranopia
    case protanopia
    case tritanopia
}

public enum PaletteTable {
    public static let ink = RGB(16, 17, 20)
    public static let bone = RGB(232, 228, 218)
    public static let hazard = RGB(226, 87, 30)
    public static let cold = RGB(76, 127, 168)

    public static func nord(_ id: PaletteId) -> RGB {
        switch id {
        case .standard: return cold
        case .deuteranopia: return RGB(0, 114, 178)
        case .protanopia: return RGB(0, 90, 181)
        case .tritanopia: return RGB(0, 158, 115)
        }
    }

    public static func sued(_ id: PaletteId) -> RGB {
        switch id {
        case .standard: return hazard
        case .deuteranopia: return RGB(230, 159, 0)
        case .protanopia: return RGB(213, 94, 0)
        case .tritanopia: return RGB(204, 121, 167)
        }
    }
}
