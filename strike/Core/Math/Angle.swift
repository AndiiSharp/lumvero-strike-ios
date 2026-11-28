import Foundation

/// Spec 4.8. A full turn is 65536 units so yaw wraps without floating point.
public struct Angle: Hashable, Sendable, Codable, Equatable {
    public var raw: Int32

    public static let turn: Int32 = 65536
    public static let right: Int32 = 16384

    public init(wrapping raw: Int32) {
        var value = raw % Self.turn
        if value < 0 {
            value += Self.turn
        }
        self.raw = value
    }

    public init(degrees: Int32) {
        self.init(wrapping: Int32((Int64(degrees) * Int64(Self.turn)) / 360))
    }

    public var degrees: Int32 {
        Int32((Int64(raw) * 360) / Int64(Self.turn))
    }

    public func delta(toward other: Angle) -> Int32 {
        var gap = other.raw - raw
        if gap > Self.turn / 2 {
            gap -= Self.turn
        }
        if gap < -Self.turn / 2 {
            gap += Self.turn
        }
        return gap
    }
}
