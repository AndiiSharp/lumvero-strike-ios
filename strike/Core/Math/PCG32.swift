import Foundation

/// Spec 1.5. Public-domain PCG32 (O'Neill). The only random stream in the sim.
public struct PCG32: Sendable, Codable, Equatable {
    public private(set) var state: UInt64
    public private(set) var increment: UInt64

    public init(seed: UInt64, sequence: UInt64 = 1) {
        state = 0
        increment = (sequence << 1) | 1
        _ = next()
        state = state &+ seed
        _ = next()
    }

    public mutating func next() -> UInt32 {
        let old = state
        state = old &* 6_364_136_223_846_793_005 &+ increment
        let mixed = UInt32(truncatingIfNeeded: ((old >> 18) ^ old) >> 27)
        let rotation = UInt32(truncatingIfNeeded: old >> 59)
        return (mixed >> rotation) | (mixed << ((~rotation &+ 1) & 31))
    }

    public mutating func below(_ bound: Int) -> Int {
        if bound <= 1 {
            return 0
        }
        return Int(next() % UInt32(bound))
    }

    public mutating func sign() -> Int32 {
        (next() & 1) == 0 ? 1 : -1
    }
}
