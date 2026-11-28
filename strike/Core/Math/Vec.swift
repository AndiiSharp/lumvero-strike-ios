import Foundation

/// Spec 4. Positions are millimetres.
public struct Vec3: Hashable, Sendable, Codable, Equatable {
    public var x: Int32
    public var y: Int32
    public var z: Int32

    public init(x: Int32, y: Int32, z: Int32) {
        self.x = x
        self.y = y
        self.z = z
    }

    public func length() -> Int32 {
        let sum = Int64(x) * Int64(x) + Int64(y) * Int64(y) + Int64(z) * Int64(z)
        return isqrt(sum)
    }

    public static func + (lhs: Vec3, rhs: Vec3) -> Vec3 {
        Vec3(x: lhs.x + rhs.x, y: lhs.y + rhs.y, z: lhs.z + rhs.z)
    }
}

public struct Vec2: Hashable, Sendable, Codable, Equatable {
    public var x: Int32
    public var y: Int32

    public init(x: Int32, y: Int32) {
        self.x = x
        self.y = y
    }

    public func length() -> Int32 {
        isqrt(Int64(x) * Int64(x) + Int64(y) * Int64(y))
    }
}
